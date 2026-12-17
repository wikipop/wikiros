package io.github.wikipop.wikiros.run

import com.intellij.execution.RunManager
import com.intellij.openapi.project.Project
import com.jetbrains.cidr.execution.CidrBuildConfiguration
import com.jetbrains.cidr.execution.build.CidrBuildConfigurationProvider
import io.github.wikipop.wikiros.build.PackageBuild
import io.github.wikipop.wikiros.project.RosProject

/** Tells *Build* what belongs to the selected run configuration. */
class SelectedPackage : CidrBuildConfigurationProvider {
    override fun getBuildableConfigurations(project: Project): List<CidrBuildConfiguration> {
        if (RosProject.of(project).workspace == null) return emptyList()
        val node = (RunManager.getInstance(project).selectedConfiguration?.configuration as? ProgramConfiguration)?.node
        return listOfNotNull(node?.let { PackageBuild(it.packageName) })
    }

    /** `catkin clean` is not supported yet. */
    override fun getCleanableConfigurations(project: Project): List<CidrBuildConfiguration> = emptyList()
}
