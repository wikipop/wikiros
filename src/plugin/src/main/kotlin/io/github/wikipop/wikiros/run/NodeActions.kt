package io.github.wikipop.wikiros.run

import com.intellij.execution.Executor
import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import io.github.wikipop.wikiros.project.currentPackage

/** Nodes of the package the action is invoked on: one item, or a submenu when there are more. */
abstract class NodeGroup(private val verb: String, private val executor: () -> Executor) : ActionGroup(), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val nodes = event.currentPackage?.nodes.orEmpty()
        event.presentation.isEnabledAndVisible = nodes.isNotEmpty()
        event.presentation.isPopupGroup = nodes.size > 1
    }

    override fun getChildren(event: AnActionEvent?): Array<AnAction> {
        val nodes = event?.currentPackage?.nodes.orEmpty()
        return nodes.map { StartNode(it, if (nodes.size == 1) "$verb '${it.targetName}'" else it.targetName, executor()) }.toTypedArray()
    }

    private class StartNode(private val node: Node, text: String, private val executor: Executor) :
        DumbAwareAction({ text }, executor.icon) {

        override fun actionPerformed(event: AnActionEvent) {
            val project = event.project ?: return
            val settings = NodeConfigurations.of(project).get(node)
            RunManager.getInstance(project).selectedConfiguration = settings
            ProgramRunnerUtil.executeConfiguration(settings, executor)
        }
    }
}

class RunNodeGroup : NodeGroup("Run", DefaultRunExecutor::getRunExecutorInstance)

class DebugNodeGroup : NodeGroup("Debug", DefaultDebugExecutor::getDebugExecutorInstance)
