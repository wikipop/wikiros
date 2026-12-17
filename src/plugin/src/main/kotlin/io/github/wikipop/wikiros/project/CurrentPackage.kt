package io.github.wikipop.wikiros.project

import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import io.github.wikipop.wikiros.core.RosPackage

/** The package of the file or directory the action is invoked on. */
internal val AnActionEvent.currentPackage: RosPackage?
    get() {
        val file = getData(CommonDataKeys.VIRTUAL_FILE)?.takeIf { it.isInLocalFileSystem } ?: return null
        return project?.let { RosProject.of(it).packageOf(file.toNioPath()) }
    }
