package io.github.wikipop.wikiros.run

import com.intellij.execution.configuration.EnvironmentVariablesTextFieldWithBrowseButton
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.RawCommandLineEditor
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.util.ui.UIUtil
import io.github.wikipop.wikiros.project.RosProject
import javax.swing.DefaultComboBoxModel
import javax.swing.JComponent

class NodeEditor(project: Project) : SettingsEditor<NodeConfiguration>() {
    private val available = RosProject.of(project).model?.packages.orEmpty()
        .sortedBy { it.name }.flatMap { it.nodes }
    private val node = ComboBox(DefaultComboBoxModel(available.toTypedArray())).apply {
        renderer = textListCellRenderer("Load the workspace first") { "${it.packageName} / ${it.targetName}" }
        isSwingPopup = false
    }
    private val arguments = RawCommandLineEditor()
    private val environment = EnvironmentVariablesTextFieldWithBrowseButton(project)

    override fun createEditor(): JComponent = panel {
        row("Node:") { cell(node).align(AlignX.FILL) }
        row("Arguments:") { cell(arguments).align(AlignX.FILL).comment("For example <code>_rate:=10 chatter:=/talk</code>") }
        row("Environment:") { cell(environment).align(AlignX.FILL).comment("Added to the environment of the workspace") }
    }.also { UIUtil.addInsets(it, UIUtil.PANEL_REGULAR_INSETS) }

    override fun resetEditorFrom(configuration: NodeConfiguration) {
        val options = configuration.options
        configuration.node?.let { saved ->
            // The workspace may not be loaded yet; opening the dialog must not lose the choice
            if (saved !in available) (node.model as DefaultComboBoxModel<Node>).apply { if (getIndexOf(saved) < 0) addElement(saved) }
            node.selectedItem = saved
        }
        arguments.text = options.arguments.orEmpty()
        environment.envs = options.environment
    }

    override fun applyEditorTo(configuration: NodeConfiguration) {
        configuration.node = node.selectedItem as Node?
        configuration.options.arguments = arguments.text.ifBlank { null }
        configuration.options.environment = environment.envs.toMutableMap()
    }
}
