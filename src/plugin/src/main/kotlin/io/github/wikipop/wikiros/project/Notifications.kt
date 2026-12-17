package io.github.wikipop.wikiros.project

import com.intellij.notification.Notification
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project

internal fun notification(title: String, text: String, type: NotificationType): Notification =
    NotificationGroupManager.getInstance().getNotificationGroup("wikiros").createNotification(title, text, type)

internal fun Project.notifyWarning(title: String, text: String) = notification(title, text, NotificationType.WARNING).notify(this)
