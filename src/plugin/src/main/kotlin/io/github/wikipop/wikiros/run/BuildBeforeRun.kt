package io.github.wikipop.wikiros.run

import com.intellij.execution.BeforeRunTask
import com.intellij.execution.BeforeRunTaskProvider
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.Key
import io.github.wikipop.wikiros.project.RosProject

/** Builds the package of a program before the program starts. */
class BuildBeforeRun : BeforeRunTaskProvider<BuildBeforeRun.Task>(), DumbAware {
    class Task : BeforeRunTask<Task>(ID) {
        init {
            isEnabled = true
        }
    }

    override fun getId() = ID
    override fun getName() = "catkin build"
    override fun getIcon() = AllIcons.Actions.Compile
    override fun isSingleton() = true
    override fun createTask(configuration: RunConfiguration) = if (configuration is ProgramConfiguration) Task() else null

    override fun executeTask(context: DataContext, configuration: RunConfiguration, environment: ExecutionEnvironment, task: Task): Boolean {
        val program = configuration as? ProgramConfiguration ?: return false
        val packageName = program.node?.packageName ?: return false
        val rosProject = RosProject.of(configuration.project)
        val isTest = program.findTarget()?.isTest == true
        return (if (isTest) rosProject.buildTests(packageName) else rosProject.build(listOf(packageName))).get()
    }

    private companion object {
        val ID: Key<Task> = Key.create("wikiros.build")
    }
}
