package io.github.wikipop.wikiros.build

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.project.RosProject
import io.github.wikipop.wikiros.project.currentPackage

/** Something to do with the whole workspace. */
abstract class WorkspaceAction(private val perform: RosProject.() -> Unit) : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabled = event.project?.let { RosProject.of(it).workspace } != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        RosProject.of(event.project ?: return).perform()
    }
}

class BuildWorkspaceAction : WorkspaceAction({ build(emptyList()) })

class TestWorkspaceAction : WorkspaceAction({ test(emptyList()) })

/** Something to do with the package the action is invoked on; context menus show it only where it applies. */
abstract class PackageAction(
    private val verb: String,
    private val applies: (RosPackage) -> Boolean,
    private val perform: RosProject.(String) -> Unit,
) : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val current = event.currentPackage?.takeIf(applies)
        event.presentation.isEnabled = current != null
        event.presentation.isVisible = current != null || !event.isFromContextMenu
        event.presentation.text = if (current != null) "$verb Catkin Package '${current.name}'" else templateText
    }

    override fun actionPerformed(event: AnActionEvent) {
        RosProject.of(event.project ?: return).perform(event.currentPackage?.name ?: return)
    }
}

class BuildPackageAction : PackageAction("Build", { true }, { build(listOf(it)) })

class TestPackageAction : PackageAction("Test", { it.hasTests }, { test(listOf(it)) })
