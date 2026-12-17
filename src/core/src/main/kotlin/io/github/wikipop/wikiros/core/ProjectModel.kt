package io.github.wikipop.wikiros.core

import java.nio.file.Path

/** What the IDE needs to know about a ROS workspace, whichever build tool it came from. */
data class ProjectModel(
    val packages: List<RosPackage>,
    /** Packages the build tool could not configure. */
    val failedPackages: List<String> = emptyList(),
)

data class RosPackage(
    val name: String,
    val sourceDir: Path,
    val targets: List<Target>,
    /** True if there is something to run with [RosWorkspace.test]. */
    val hasTests: Boolean = false,
) {
    val executables: List<Target> get() = targets.filter { it.kind == TargetKind.EXECUTABLE }
}

data class Target(
    val name: String,
    val kind: TargetKind,
    /** The built file; null for targets that only run commands. */
    val artifact: Path?,
    val sources: List<CompiledSource>,
    /** Names of the targets of the same package that are built before this one. */
    val dependencies: List<String> = emptyList(),
    /** True for a test program, which an ordinary build leaves out. */
    val isTest: Boolean = false,
)

enum class TargetKind { EXECUTABLE, LIBRARY, UTILITY }

data class CompiledSource(val file: Path, val language: Language, val compiler: Path, val switches: List<String>)

enum class Language { C, CPP }
