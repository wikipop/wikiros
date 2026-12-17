package io.github.wikipop.wikiros.project

import com.intellij.clion.projectStatus.convertStatus
import com.intellij.clion.projectStatus.notifications.EditorNotificationWarningProvider
import com.intellij.clion.projectStatus.widget.DefaultWidgetStatus
import com.intellij.clion.projectStatus.widget.Scope
import com.intellij.clion.projectStatus.widget.Status
import com.intellij.clion.projectStatus.widget.WidgetStatus
import com.intellij.clion.projectStatus.widget.WidgetStatusProvider
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/** Tells CLion that the project is configured; otherwise it suggests loading each package as a separate CMake project. */
class ProjectStatus : WidgetStatusProvider, EditorNotificationWarningProvider {
    override suspend fun computeWidgetStatus(project: Project, currentFile: VirtualFile?): WidgetStatus? = status(project)

    override suspend fun computeProjectNotification(project: Project, file: VirtualFile) = status(project)?.let(::convertStatus)

    private fun status(project: Project): WidgetStatus? =
        if (RosProject.of(project).workspace != null) DefaultWidgetStatus(Status.OK, Scope.Project, "Catkin workspace is loaded") else null
}
