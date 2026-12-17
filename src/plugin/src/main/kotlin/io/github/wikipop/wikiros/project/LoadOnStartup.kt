package io.github.wikipop.wikiros.project

import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.ide.trustedProjects.TrustedProjectsListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/** Loads the workspace when the project opens, or once the user trusts it: loading runs scripts of the project. */
class LoadOnStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        val rosProject = RosProject.of(project)
        if (TrustedProjects.isProjectTrusted(project)) {
            rosProject.load()
        } else {
            TrustedProjectsListener.onceWhenProjectTrusted(rosProject) { if (it == project) rosProject.reload() }
        }
    }
}
