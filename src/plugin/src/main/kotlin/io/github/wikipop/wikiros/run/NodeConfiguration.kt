package io.github.wikipop.wikiros.run

import com.intellij.execution.Executor
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.LocatableConfigurationBase
import com.intellij.execution.configurations.LocatableRunConfigurationOptions
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.icons.AllIcons
import com.intellij.openapi.components.BaseState
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.NotNullLazyValue
import com.jetbrains.cidr.execution.CidrCommandLineState
import io.github.wikipop.wikiros.project.RosProject

class NodeConfigurationType : ConfigurationTypeBase(
    "wikiros.node", "ROS Node", "Runs a C++ node of the catkin workspace", NotNullLazyValue.createConstantValue(AllIcons.RunConfigurations.Application),
) {
    init {
        addFactory(object : ConfigurationFactory(this) {
            override fun getId() = "wikiros.node"
            override fun createTemplateConfiguration(project: Project) = NodeConfiguration(project, this)
            override fun getOptionsClass(): Class<out BaseState> = NodeOptions::class.java
        })
    }
}

class NodeOptions : LocatableRunConfigurationOptions() {
    var packageName by string()
    var targetName by string()
    var arguments by string()
    var environment by map<String, String>()
}

class NodeConfiguration(project: Project, factory: ConfigurationFactory) :
    LocatableConfigurationBase<NodeOptions>(project, factory, "ROS Node"), ProgramConfiguration {

    public override fun getOptions() = super.getOptions() as NodeOptions

    override var node: Node?
        get() = options.packageName?.let { packageName -> options.targetName?.let { Node(packageName, it) } }
        set(value) {
            options.packageName = value?.packageName
            options.targetName = value?.targetName
        }

    override val arguments get() = options.arguments
    override val environment get() = options.environment
    override val isUntouched get() = options.arguments == null && options.environment.isEmpty()

    override fun getConfigurationEditor() = NodeEditor(project)

    override fun suggestedName() = options.targetName

    override fun checkConfiguration() {
        val node = node ?: throw RuntimeConfigurationError("Choose a node to run")
        if (RosProject.of(project).model != null && findTarget() == null) {
            throw RuntimeConfigurationError("There is no $node in the workspace")
        }
    }

    override fun getState(executor: Executor, environment: ExecutionEnvironment): CommandLineState =
        CidrCommandLineState(environment, ProgramLauncher(this))

    override fun clone(): RunConfiguration = super.clone()
}
