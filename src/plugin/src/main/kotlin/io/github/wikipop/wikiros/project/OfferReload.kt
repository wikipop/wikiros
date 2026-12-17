package io.github.wikipop.wikiros.project

import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import java.nio.file.Path

/** Offers a reload when a file that shapes the project model changes. */
class OfferReload(private val project: Project) : BulkFileListener {
    private var offer: Notification? = null

    override fun after(events: List<VFileEvent>) {
        val rosProject = RosProject.of(project)
        val changed = events.map { Path.of(it.path) }.any {
            it.fileName?.toString() in MODEL_FILES && rosProject.packageOf(it) != null
        }
        if (!changed || offer?.isExpired == false) return
        offer = notification("Catkin packages have changed", "", NotificationType.INFORMATION)
            .addAction(NotificationAction.createSimpleExpiring("Reload workspace") { rosProject.reload() })
            .also { it.notify(project) }
    }

    private companion object {
        val MODEL_FILES = setOf("CMakeLists.txt", "package.xml")
    }
}
