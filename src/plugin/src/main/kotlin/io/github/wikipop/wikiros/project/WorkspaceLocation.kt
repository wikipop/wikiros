package io.github.wikipop.wikiros.project

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import java.nio.file.Path

/** Remembers a workspace that is not around the project, so it cannot be found from there. Kept out of version control. */
@Service(Service.Level.PROJECT)
@State(name = "WikirosWorkspace", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class WorkspaceLocation : SimplePersistentStateComponent<WorkspaceLocation.Location>(Location()) {
    class Location : BaseState() {
        var root by string()
    }

    var root: Path?
        get() = state.root?.let(Path::of)
        set(value) {
            state.root = value?.toString()
        }

    companion object {
        fun of(project: Project): WorkspaceLocation = project.service()
    }
}

/** The opened directory. Not `guessProjectDir`, which knows only directories the IDE has already indexed. */
internal val Project.directory: Path? get() = basePath?.let(Path::of)
