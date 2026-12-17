package io.github.wikipop.wikiros.run

import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.runConfigurationType
import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import io.github.wikipop.wikiros.core.ProjectModel
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.project.WorkspaceListener

/** A program of a package, as `rosrun` would address it. */
data class Node(val packageName: String, val targetName: String) {
    override fun toString() = "$packageName/$targetName"
}

val RosPackage.nodes: List<Node> get() = executables.map { Node(name, it.name) }.sortedBy { it.targetName }

/**
 * Gives every program of the workspace a run configuration: *Google Test* to a test, *ROS Node* to the others.
 * Remembers which programs got one, so that a configuration the user has deleted does not come back.
 */
@Service(Service.Level.PROJECT)
@State(name = "WikirosNodes", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class NodeConfigurations(private val project: Project) : SimplePersistentStateComponent<NodeConfigurations.Known>(Known()) {
    class Known : BaseState() {
        val nodes by list<String>()
    }

    private val runManager get() = RunManager.getInstance(project)
    private val nodeFactory get() = runConfigurationType<NodeConfigurationType>().configurationFactories.single()
    private var tests = emptySet<Node>()

    fun update(model: ProjectModel) {
        val nodes = model.packages.flatMap { it.nodes }
        val known = state.nodes.toSet()
        tests = model.packages.flatMapTo(HashSet()) { owner -> owner.executables.filter { it.isTest }.map { Node(owner.name, it.name) } }
        for (node in nodes) {
            val outdated = configurations().filter { it.program.node == node && it.program.isUntouched && it.factory != factory(node) }
            outdated.forEach(runManager::removeConfiguration)
            val isNew = node.toString() !in known || outdated.isNotEmpty()
            if (isNew && find(node) == null) runManager.addConfiguration(create(node))
        }

        // The nodes of a package that failed to load are unknown, not gone
        val gone = known - nodes.mapTo(HashSet()) { it.toString() }
        val removed = gone.filterTo(HashSet()) { it.substringBefore('/') !in model.failedPackages }
        configurations().filter { it.program.node.toString() in removed && it.program.isUntouched }.forEach(runManager::removeConfiguration)
        model.packages.forEach(::arrange)

        state.nodes.clear()
        state.nodes.addAll((known - removed + nodes.map { it.toString() }).sorted())

        if (runManager.selectedConfiguration == null) runManager.selectedConfiguration = nodes.firstNotNullOfOrNull(::find)
    }

    /** The configuration of [node]; a temporary one if the user has deleted it. */
    fun get(node: Node): RunnerAndConfigurationSettings =
        find(node) ?: create(node).also(runManager::setTemporaryConfiguration)

    /**
     * Configurations of one package share a folder; a single one needs none. Folders made by the user stay.
     * The IDE lists every type on its own, so nodes and tests do not count together.
     */
    private fun arrange(rosPackage: RosPackage) {
        for (nodes in rosPackage.nodes.groupBy(::factory).values) {
            val folder = rosPackage.name.takeIf { nodes.size > 1 }
            for (settings in nodes.mapNotNull(::find)) {
                if (settings.folderName == null || settings.folderName == rosPackage.name) settings.folderName = folder
            }
        }
    }

    /** Google Test comes with a plugin of its own, which may be disabled; a test program then runs like a node. */
    private fun factory(node: Node): ConfigurationFactory = (if (node in tests) CatkinTestSupport.googleTest else null) ?: nodeFactory

    private val RunnerAndConfigurationSettings.program get() = configuration as ProgramConfiguration

    private fun configurations() = runManager.allSettings.filter { it.configuration is ProgramConfiguration }

    /** A configuration of a single test does not count: it does not run the whole program. */
    private fun find(node: Node): RunnerAndConfigurationSettings? = configurations().find {
        it.program.node == node && it.factory == factory(node) && (it.program as? TestConfiguration)?.isWholeProgram != false
    }

    private fun create(node: Node): RunnerAndConfigurationSettings =
        runManager.createConfiguration(node.targetName, factory(node)).also {
            when (val configuration = it.configuration) {
                is NodeConfiguration -> configuration.node = node
                is TestConfiguration -> configuration.node = node
            }
            runManager.setUniqueNameIfNeeded(it)
        }

    class Updater(private val project: Project) : WorkspaceListener {
        override fun loaded(model: ProjectModel) = of(project).update(model)
    }

    companion object {
        fun of(project: Project): NodeConfigurations = project.service()
    }
}
