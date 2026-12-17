package io.github.wikipop.wikiros.core

import java.nio.file.Path

/** A workspace as its build tool sees it. All methods block and must not be called from the UI thread. */
interface RosWorkspace {
    val root: Path

    /** Files the IDE should not index. */
    val excludedDirs: List<Path>

    /** Configures the packages without compiling them and returns the resulting model. */
    fun load(run: CommandRunner): ProjectModel

    /** Builds the given packages with their dependencies, or the whole workspace if there are none. */
    fun build(packages: List<String>, run: CommandRunner): Boolean

    /** Builds the test programs of one package, along with the rest of it. */
    fun buildTests(packageName: String, run: CommandRunner): Boolean

    /** Builds and tests the given packages, or the whole workspace if there are none. False if anything fails. */
    fun test(packages: List<String>, run: CommandRunner): Boolean

    /** Environment in which the workspace's own programs find their packages and libraries. */
    fun runtimeEnvironment(run: CommandRunner): Map<String, String>
}

/** Runs a command in [RosWorkspace.root], passes its output line by line, without colours, and returns the exit code. */
fun interface CommandRunner {
    fun run(command: List<String>, onLine: (String) -> Unit): Int
}

/** What is left of a line of terminal output without the codes that colour it. */
fun withoutColors(line: String): String = line.replace(TERMINAL_CODE, "")

private val TERMINAL_CODE = Regex("""\u001B\[[\d;]*[A-Za-z]""")

/** The workspace cannot be used; the message tells the user why and what to do. */
class WorkspaceException(message: String) : Exception(message)

/** Runs the command and returns its output; fails with [problem] followed by what the command printed. */
fun CommandRunner.output(command: List<String>, problem: String): List<String> {
    val lines = mutableListOf<String>()
    val exitCode = run(command) { lines += it }
    if (exitCode != 0) throw WorkspaceException("$problem\n${lines.takeLast(10).joinToString("\n")}")
    return lines
}
