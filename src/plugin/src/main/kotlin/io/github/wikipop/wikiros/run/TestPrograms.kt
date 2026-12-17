package io.github.wikipop.wikiros.run

import com.intellij.icons.AllIcons
import com.intellij.openapi.project.Project
import com.jetbrains.cidr.execution.CidrBuildConfigurationHelper
import com.jetbrains.cidr.execution.CidrBuildTarget
import io.github.wikipop.wikiros.build.PackageBuild
import io.github.wikipop.wikiros.project.RosProject

/** A test program, in the terms CLion uses for targets. */
data class TestProgram(val node: Node) : CidrBuildTarget<PackageBuild> {
    override fun getName() = node.targetName
    override fun getProjectName() = node.packageName
    override fun getIcon() = AllIcons.RunConfigurations.Junit
    override fun isExecutable() = true
    override fun getBuildConfigurations() = listOf(PackageBuild(node.packageName))
}

/** The test programs of the workspace, for CLion to choose from. */
class TestPrograms(private val project: Project) : CidrBuildConfigurationHelper<PackageBuild, TestProgram>() {
    override fun getTargets(): List<TestProgram> = RosProject.of(project).model?.packages.orEmpty().flatMap { rosPackage ->
        rosPackage.executables.filter { it.isTest }.map { TestProgram(Node(rosPackage.name, it.name)) }
    }

    /** Names of programs may repeat between packages. */
    override fun hasTargetsInSeveralProjects() = true
}
