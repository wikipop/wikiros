package io.github.wikipop.wikiros.project

import com.intellij.build.BuildViewManager
import com.intellij.build.SyncViewManager
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.platform.ide.progress.withBackgroundProgress
import io.github.wikipop.wikiros.process.BuildOutput
import io.github.wikipop.wikiros.core.CommandRunner
import io.github.wikipop.wikiros.core.ProjectModel
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.core.RosWorkspace
import io.github.wikipop.wikiros.core.WorkspaceException
import io.github.wikipop.wikiros.ros1.CatkinWorkspace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.future.asCompletableFuture
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.Path
import java.util.concurrent.CompletableFuture

/** The ROS workspace the opened project belongs to. */
@Service(Service.Level.PROJECT)
class RosProject(private val project: Project, private val scope: CoroutineScope) : Disposable {
    /** Two `catkin build` processes in one workspace would write the same files. */
    private val buildTool = Mutex()

    @Volatile
    var model: ProjectModel? = null
        private set

    @Volatile
    var workspace: RosWorkspace? = null
        private set

    fun packageOf(file: Path): RosPackage? =
        model?.packages?.filter { file.startsWith(it.sourceDir) }?.maxByOrNull { it.sourceDir.nameCount }

    fun reload(): Job = scope.launch { load() }

    suspend fun load() {
        if (!TrustedProjects.isProjectTrusted(project)) return
        val workspace = withContext(Dispatchers.IO) { findWorkspace() } ?: return
        this.workspace = workspace
        withBackgroundProgress(project, "Loading catkin workspace") {
            buildTool.withLock {
                val output = BuildOutput(SyncViewManager.createBuildProgress(project), "Load catkin workspace", workspace.root)
                val loaded = output.track {
                    val loaded = withContext(Dispatchers.IO) { workspace.load(it) }
                    CppModelWriter(project).write(loaded)
                    loaded
                }
                if (loaded == null) return@withLock
                model = loaded
                withContext(Dispatchers.EDT) { project.messageBus.syncPublisher(WorkspaceListener.TOPIC).loaded(loaded) }
                LOG.info("Loaded ${loaded.packages.size} packages from ${workspace.root}, failed: ${loaded.failedPackages}")
                if (loaded.failedPackages.isNotEmpty()) {
                    project.notifyWarning(
                        "Some packages were not loaded",
                        "${loaded.failedPackages.joinToString()}. The reason is in the Build window, tab Sync.",
                    )
                }
            }
        }
    }

    /** @return true if the build succeeded; building nothing in particular means building everything */
    fun build(packages: List<String>): CompletableFuture<Boolean> =
        execute("Build", packages, "catkin build failed.") { build(packages, it) }

    fun buildTests(packageName: String): CompletableFuture<Boolean> =
        execute("Build tests of", listOf(packageName), "catkin build failed.") { buildTests(packageName, it) }

    fun test(packages: List<String>): CompletableFuture<Boolean> =
        execute("Test", packages, "Some tests failed or could not be built.") { test(packages, it) }

    private fun execute(
        verb: String,
        packages: List<String>,
        failure: String,
        command: RosWorkspace.(CommandRunner) -> Boolean,
    ): CompletableFuture<Boolean> = scope.async {
        val workspace = workspace ?: return@async false
        withContext(Dispatchers.EDT) { FileDocumentManager.getInstance().saveAllDocuments() }
        val title = "$verb ${packages.joinToString().ifEmpty { "workspace" }}"
        withBackgroundProgress(project, title) {
            buildTool.withLock {
                BuildOutput(BuildViewManager.createBuildProgress(project), title, workspace.root, openWindow = true).track {
                    withContext(Dispatchers.IO) { if (!workspace.command(it)) throw WorkspaceException(failure) }
                } != null
            }
        }
    }.asCompletableFuture()

    /** Creates a workspace for the project in [root] and loads it. */
    fun setUpWorkspace(root: Path, source: Path): Job = scope.launch {
        if (!TrustedProjects.isProjectTrusted(project)) return@launch
        val created = buildTool.withLock {
            BuildOutput(SyncViewManager.createBuildProgress(project), "Set up catkin workspace", source).track {
                withContext(Dispatchers.IO) { CatkinWorkspace(root).initialize(source, it) }
            }
        }
        if (created == null) return@launch
        WorkspaceLocation.of(project).root = root
        load()
    }

    private fun findWorkspace(): RosWorkspace? {
        WorkspaceLocation.of(project).root?.takeIf(CatkinWorkspace::isInitialized)?.let { return CatkinWorkspace(it) }
        val directory = project.directory ?: return null
        CatkinWorkspace.find(directory)?.let { return it }
        if (CatkinWorkspace.hasPackages(directory)) {
            notification(
                "Catkin packages need a workspace",
                "It is a directory where catkin keeps its build and settings. The sources stay where they are.",
                NotificationType.WARNING,
            ).addAction(NotificationAction.createSimpleExpiring("Set up workspace…") { SetUpWorkspaceDialog.show(project) }).notify(project)
        }
        return null
    }

    override fun dispose() = Unit

    companion object {
        private val LOG = logger<RosProject>()

        fun of(project: Project): RosProject = project.service()
    }
}
