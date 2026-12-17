package io.github.wikipop.wikiros.run

import com.intellij.execution.configurations.RunConfiguration
import com.jetbrains.cidr.execution.CidrRunProfile
import io.github.wikipop.wikiros.core.Target
import io.github.wikipop.wikiros.project.RosProject
import java.nio.file.Path

/** A run configuration that starts a program built in the workspace. [CidrRunProfile] lets CLion run and debug it. */
interface ProgramConfiguration : RunConfiguration, CidrRunProfile {
    val node: Node?
    val arguments: String?

    /** Added to the environment of the workspace. */
    val environment: Map<String, String>

    /** Null means the root of the workspace. */
    val directory: Path? get() = null

    /** True if it runs the whole program and nothing was added to what the plugin filled in. */
    val isUntouched: Boolean
}

fun ProgramConfiguration.findTarget(): Target? = RosProject.of(project).model?.packages
    ?.find { it.name == node?.packageName }?.executables?.find { it.name == node?.targetName }
