package io.github.wikipop.wikiros.project

import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.platform.ide.progress.runWithModalProgressBlocking
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import io.github.wikipop.wikiros.ros1.NewWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.InvalidPathException
import java.nio.file.Path

class SetUpWorkspaceAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val project = event.project
        event.presentation.isEnabledAndVisible =
            project != null && TrustedProjects.isProjectTrusted(project) && RosProject.of(project).workspace == null
    }

    override fun actionPerformed(event: AnActionEvent) {
        SetUpWorkspaceDialog.show(event.project ?: return)
    }
}

/** Asks where to create a workspace for the project. */
class SetUpWorkspaceDialog private constructor(private val project: Project, suggestion: NewWorkspace) : DialogWrapper(project) {
    private val source = suggestion.source
    private var root = suggestion.root.toString()

    init {
        title = "Set Up Catkin Workspace"
        setOKButtonText("Create")
        init()
    }

    public override fun createCenterPanel() = panel {
        row("Packages:") { label(source.toString()) }
        row("Workspace:") {
            textFieldWithBrowseButton(FileChooserDescriptorFactory.createSingleFolderDescriptor(), project)
                .bindText(::root).align(AlignX.FILL).focused()
                .comment("Catkin will create <code>build</code>, <code>devel</code> and <code>logs</code> here")
                .validationOnApply { if (path(it.text)?.isAbsolute == true) null else error("Enter an absolute path") }
        }
    }.apply { preferredSize = preferredSize.apply { width = maxOf(width, 520) } }

    private fun path(text: String): Path? = try {
        Path.of(text.trim()).normalize()
    } catch (_: InvalidPathException) {
        null
    }

    companion object {
        fun show(project: Project) {
            val directory = project.directory ?: return
            val suggestion = runWithModalProgressBlocking(project, "Looking for packages") {
                withContext(Dispatchers.IO) { NewWorkspace.suggestFor(directory) }
            }
            val dialog = SetUpWorkspaceDialog(project, suggestion)
            dialog.show()
            if (dialog.isOK) RosProject.of(project).setUpWorkspace(dialog.path(dialog.root)!!, dialog.source)
        }
    }
}
