package io.github.wikipop.wikiros.project

import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.util.containers.MultiMap
import com.jetbrains.cidr.lang.CLanguageKind
import com.jetbrains.cidr.lang.toolchains.CidrCompilerSwitches
import com.jetbrains.cidr.lang.toolchains.CidrToolEnvironment
import com.jetbrains.cidr.lang.workspace.OCCompilerSettings
import com.jetbrains.cidr.lang.workspace.OCWorkspace
import com.jetbrains.cidr.lang.workspace.compiler.CompilerInfoCache
import com.jetbrains.cidr.lang.workspace.compiler.GCCCompilerKind
import io.github.wikipop.wikiros.core.CompiledSource
import io.github.wikipop.wikiros.core.Language
import io.github.wikipop.wikiros.core.ProjectModel
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.core.Target
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hands the model over to the C++ engine: one resolve configuration per target, as CLion does for CMake projects. */
class CppModelWriter(private val project: Project) {
    suspend fun write(model: ProjectModel) = withContext(Dispatchers.IO) {
        val workspace = OCWorkspace.getInstance(project).getModifiableModel(CLIENT_KEY, true)
        try {
            val compilers = CompilerInfoCache().createSession<String>(EmptyProgressIndicator())
            try {
                for (rosPackage in model.packages) {
                    for (target in rosPackage.targets) if (target.sources.isNotEmpty()) add(workspace, compilers, rosPackage, target)
                }
                val messages = MultiMap<String, CompilerInfoCache.Message>()
                compilers.waitForAll(messages)
                for ((id, problems) in messages.entrySet()) problems.forEach { LOG.warn("$id: ${it.text}") }
            } finally {
                compilers.dispose()
            }
            workspace.setClientVersion(MODEL_VERSION)
            workspace.preCommit()
            workspace.commitAndContribute()
        } finally {
            Disposer.dispose(workspace)
        }
    }

    private fun add(
        workspace: OCWorkspace.ModifiableModel,
        compilers: CompilerInfoCache.Session<String>,
        rosPackage: RosPackage,
        target: Target,
    ) {
        val id = "${rosPackage.name}/${target.name}"
        val configuration = workspace.addConfiguration(id, "${rosPackage.name}: ${target.name}", null)
        val directory = rosPackage.sourceDir

        fun OCCompilerSettings.ModifiableModel.take(source: CompiledSource) {
            setCompiler(GCCCompilerKind, source.compiler.toFile(), directory.toFile())
            setCompilerSwitches(CidrCompilerSwitches(source.switches))
        }
        // Files CLion meets outside the list, mostly headers, get the settings of the target
        for ((language, sources) in target.sources.groupBy { it.language }) {
            configuration.getLanguageCompilerSettings(language.kind).take(sources.first())
        }
        for (source in target.sources) {
            val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(source.file) ?: continue
            configuration.addSource(file, source.language.kind).take(source)
        }
        compilers.schedule(id, configuration, CidrToolEnvironment(), directory.toString())
    }

    private val Language.kind
        get() = when (this) {
            Language.C -> CLanguageKind.C
            Language.CPP -> CLanguageKind.CPP
        }

    private companion object {
        val LOG = logger<CppModelWriter>()
        const val CLIENT_KEY = "wikiros"
        const val MODEL_VERSION = 1
    }
}
