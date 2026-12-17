package io.github.wikipop.wikiros.project

import com.intellij.execution.ExecutionListener
import com.intellij.execution.ExecutionManager
import com.intellij.execution.Executor
import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.impl.ExecutionManagerImpl
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.testframework.sm.runner.SMTRunnerEventsAdapter
import com.intellij.execution.testframework.sm.runner.SMTRunnerEventsListener
import com.intellij.execution.testframework.sm.runner.SMTestProxy
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.application.runWriteActionAndWait
import com.intellij.openapi.module.ModuleManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import com.jetbrains.cidr.lang.workspace.OCResolveConfigurations
import com.jetbrains.cidr.lang.workspace.OCWorkspace
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.core.Target
import io.github.wikipop.wikiros.ros1.NewWorkspace
import io.github.wikipop.wikiros.run.Node
import io.github.wikipop.wikiros.run.NodeConfigurations
import io.github.wikipop.wikiros.run.nodes
import io.github.wikipop.wikiros.run.TestBinder
import io.github.wikipop.wikiros.run.TestConfiguration
import io.github.wikipop.wikiros.run.TestProgram
import kotlinx.coroutines.Job
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText

/**
 * Opens a plain clone of a catkin repository, sets up a workspace and loads it with real catkin.
 * Runs only with ROS at hand, see dev/test-in-container.sh.
 */
class RealRepositoryTest : HeavyPlatformTestCase() {
    private val repository = System.getenv("WIKIROS_TEST_REPOSITORY")?.let(Path::of)

    override fun shouldRunTest() = repository != null && super.shouldRunTest()

    fun `test sets up a workspace outside of a clone and loads it`() {
        val project = PlatformTestUtil.loadAndOpenProject(repository!!, testRootDisposable)
        // CLion gives every opened directory a module; projects opened by tests have none
        assertEmpty(ModuleManager.getInstance(project).modules)
        runWriteActionAndWait { ModuleManager.getInstance(project).newNonPersistentModule(repository.name, "EMPTY_MODULE") }
        val rosProject = RosProject.of(project)
        await(rosProject.reload())
        assertNull("the clone has no workspace yet", rosProject.workspace)

        val suggestion = NewWorkspace.suggestFor(repository)
        assertFalse(suggestion.root.startsWith(repository))
        await(rosProject.setUpWorkspace(suggestion.root, suggestion.source))

        val model = rosProject.model!!
        assertEquals(emptyList<String>(), model.failedPackages)
        val sources = model.packages.flatMap { it.targets }.flatMap { it.sources }.filter { it.file.startsWith(repository) }
        assertTrue(sources.isNotEmpty())
        for (source in sources) {
            val file = LocalFileSystem.getInstance().findFileByNioFile(source.file)!!
            val configurations = runReadActionBlocking { OCWorkspace.getInstance(project).getConfigurationsForFile(file) }
            assertFalse("CLion has no settings for $file", configurations.isEmpty())
        }
        println("Loaded ${model.packages.size} packages, ${sources.size} sources in the repository")

        val executable = model.packages.flatMap { it.executables }.minBy { it.sources.size }
        val owner = model.packages.single { executable in it.executables }
        assertTrue(await("build of ${owner.name}", rosProject.build(listOf(owner.name))))
        assertTrue(executable.artifact!!.toFile().canExecute())
        println("Built ${owner.name}: ${executable.artifact}")

        val node = owner.nodes.first()
        fun event(directory: Path) = AnActionEvent.createEvent(
            SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project)
                .add(CommonDataKeys.VIRTUAL_FILE, LocalFileSystem.getInstance().refreshAndFindFileByNioFile(directory)!!).build(),
            null, ActionPlaces.PROJECT_VIEW_POPUP, ActionUiKind.POPUP, null,
        )
        fun presentation(action: String, directory: Path) = event(directory).also {
            ActionManager.getInstance().getAction(action).update(it)
        }.presentation
        fun invoke(action: String, directory: Path) = ActionManager.getInstance().getAction(action).actionPerformed(event(directory))
        RunManager.getInstance(project).selectedConfiguration = NodeConfigurations.of(project).get(node)
        assertEquals("Build '${node.targetName}'", presentation("Build", repository).text)
        for (action in listOf("Build", "BuildProject", "wikiros.BuildPackage", "wikiros.RunNode", "wikiros.DebugNode")) {
            assertTrue(action, presentation(action, owner.sourceDir).isEnabledAndVisible)
        }
        for (action in listOf("wikiros.RunNode", "wikiros.DebugNode")) assertFalse(action, presentation(action, repository).isVisible)
        assertBuilds(executable.artifact!!) { invoke("Build", repository) }
        assertBuilds(executable.artifact!!) { invoke("BuildProject", repository) }

        // Tests skip the steps before launch by default; here they build the program and ask it for its tests
        (ExecutionManager.getInstance(project) as ExecutionManagerImpl).forceCompilationInTests = true
        for (executor in EXECUTORS) assertStarts(project, NodeConfigurations.of(project).get(node), executor)

        val tested = model.packages.filter { it.hasTests }
        println("Packages with tests: ${tested.map { it.name }}")
        for (rosPackage in tested) {
            assertTrue(presentation("wikiros.TestPackage", rosPackage.sourceDir).isEnabledAndVisible)
            for (program in rosPackage.executables.filter { it.isTest }) {
                assertTrue(await("build of tests", rosProject.buildTests(rosPackage.name)))
                assertTrue(program.artifact!!.exists())
                assertRunsTests(project, rosPackage, program)
            }
            println("Tests of ${rosPackage.name}: ${if (await("tests", rosProject.test(listOf(rosPackage.name)))) "passed" else "failed"}")
        }
        assertFalse(presentation("wikiros.TestPackage", owner.sourceDir).isVisible)

        // The next session has to find the workspace on its own
        assertEquals(suggestion.root, WorkspaceLocation.of(project).root)
    }

    /** Runs the program as *Google Test* does: all of it, then one test, then that test under the debugger. */
    private fun assertRunsTests(project: Project, rosPackage: RosPackage, program: Target) {
        val settings = NodeConfigurations.of(project).get(Node(rosPackage.name, program.name))
        program.artifact!!.deleteExisting()
        val all = run(project, settings, DefaultRunExecutor.getRunExecutorInstance())
        assertTrue("no results of ${program.name}", all.size > 1)
        println("Tests in the tree of ${program.name}: ${all.size}, failed: ${all.count { !it.value }}")

        val source = program.sources.first { "TEST(" in it.file.readText() }.file
        val (suite, test) = Regex("""TEST\(\s*(\w+)\s*,\s*(\w+)""").find(source.readText())!!.destructured
        val single = RunManager.getInstance(project).createConfiguration("single", settings.factory)
        (single.configuration as TestConfiguration).apply {
            node = Node(rosPackage.name, program.name)
            testData.testSuite = suite
            testData.testName = test
        }
        for (executor in EXECUTORS) {
            assertEquals(listOf(test), run(project, single, executor).keys.map { it.substringAfterLast('.') })
            println("Tests chosen with ${executor.id}: $suite.$test")
        }

        // Icons next to tests come from the C++ engine, which tests run without. This is how it looks up what they start
        val targets = runReadActionBlocking {
            val file = LocalFileSystem.getInstance().findFileByNioFile(source)!!
            OCResolveConfigurations.getAllBuildConfigurationsOfTargetsOfFile(file, project).mapNotNull(TestBinder::getTargetFromResolveConfiguration)
        }
        assertEquals(listOf(TestProgram(Node(rosPackage.name, program.name))), targets)
    }

    /** @return names of the tests that were run, with true for those that passed */
    private fun run(project: Project, settings: RunnerAndConfigurationSettings, executor: Executor): Map<String, Boolean> {
        val results = ConcurrentHashMap<String, Boolean>()
        var finished = false
        val connection = project.messageBus.connect(testRootDisposable)
        connection.subscribe(SMTRunnerEventsListener.TEST_STATUS, object : SMTRunnerEventsAdapter() {
            override fun onTestFinished(test: SMTestProxy) {
                results[test.name] = test.isPassed
            }

            override fun onTestingFinished(testsRoot: SMTestProxy.SMRootTestProxy) {
                finished = true
            }
        })
        ProgramRunnerUtil.executeConfiguration(settings, executor)
        PlatformTestUtil.waitWithEventsDispatching("${executor.id} of ${settings.name} did not finish", { finished }, TIMEOUT_S)
        connection.disconnect()
        return results
    }

    /** Starts a node and stops it; without a master it would wait for one forever. */
    private fun assertStarts(project: Project, settings: RunnerAndConfigurationSettings, executor: Executor) {
        var process: ProcessHandler? = null
        val connection = project.messageBus.connect(testRootDisposable)
        connection.subscribe(ExecutionManager.EXECUTION_TOPIC, object : ExecutionListener {
            override fun processStarted(executorId: String, environment: ExecutionEnvironment, handler: ProcessHandler) {
                process = handler
            }
        })
        ProgramRunnerUtil.executeConfiguration(settings, executor)
        PlatformTestUtil.waitWithEventsDispatching("${settings.name} did not start with ${executor.id}", { process != null }, TIMEOUT_S)
        connection.disconnect()
        process!!.destroyProcess()
        PlatformTestUtil.waitWithEventsDispatching("${settings.name} did not stop", process::isProcessTerminated, TIMEOUT_S)
        println("Started with ${executor.id}: ${settings.name}")
    }

    /** Deletes [artifact] and waits until [build] brings it back. */
    private fun assertBuilds(artifact: Path, build: () -> Unit) {
        artifact.deleteExisting()
        build()
        PlatformTestUtil.waitWithEventsDispatching("$artifact was not built", artifact::exists, TIMEOUT_S)
        println("Built by CLion: $artifact")
    }

    private fun <T> await(what: String, future: CompletableFuture<T>): T {
        PlatformTestUtil.waitWithEventsDispatching(what, future::isDone, TIMEOUT_S)
        return future.get()
    }

    private fun await(job: Job) = PlatformTestUtil.waitWithEventsDispatching("loading", job::isCompleted, TIMEOUT_S)

    private companion object {
        const val TIMEOUT_S = 300
        val EXECUTORS get() = listOf(DefaultRunExecutor.getRunExecutorInstance(), DefaultDebugExecutor.getDebugExecutorInstance())
    }
}
