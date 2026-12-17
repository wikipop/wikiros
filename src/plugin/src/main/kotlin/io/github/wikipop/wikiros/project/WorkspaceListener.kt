package io.github.wikipop.wikiros.project

import com.intellij.util.messages.Topic
import io.github.wikipop.wikiros.core.ProjectModel

/** Follows the workspace of a project. */
fun interface WorkspaceListener {
    /** The workspace was loaded or reloaded. Called on the UI thread. */
    fun loaded(model: ProjectModel)

    companion object {
        @Topic.ProjectLevel
        val TOPIC = Topic(WorkspaceListener::class.java, Topic.BroadcastDirection.NONE)
    }
}
