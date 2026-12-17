package io.github.wikipop.wikiros.ros1

import io.github.wikipop.wikiros.core.CMakeFileApi
import io.github.wikipop.wikiros.core.CommandRunner
import io.github.wikipop.wikiros.core.ProjectModel
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.core.RosWorkspace
import io.github.wikipop.wikiros.core.TargetKind
import io.github.wikipop.wikiros.core.WorkspaceException
import io.github.wikipop.wikiros.core.output
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readLines

/** A workspace built with `catkin build` from catkin_tools. Uses its active profile and never changes it. */
class CatkinWorkspace(override val root: Path, private val distributions: Path = Path("/opt/ros")) : RosWorkspace {
    private val profile = Profile.active(root)

    override val excludedDirs: List<Path> get() = listOf(profile.buildSpace, profile.logSpace)

    private val isInitialized: Boolean get() = isInitialized(root)

    /**
     * Turns [root] into a workspace that builds the packages in [source]. A workspace that already does so stays as it is.
     * The build type keeps debug information; without it a debugger is of little use.
     */
    fun initialize(source: Path, run: CommandRunner) {
        if (isInitialized) {
            if (profile.sourceSpace == source) return
            throw WorkspaceException("$root is already a workspace, for the packages in ${profile.sourceSpace}. Choose another directory.")
        }
        val outsideRoot = source != root.resolve("src")
        // The build space would end up among the sources
        if (outsideRoot && root.startsWith(source)) throw WorkspaceException("The workspace has to be outside of $source.")
        root.createDirectories()
        val options = buildList {
            add("--init")
            if (outsideRoot) addAll(listOf("--source-space", source.toString()))
            addAll(listOf("--extend", distribution().toString(), "--cmake-args", "-DCMAKE_BUILD_TYPE=RelWithDebInfo"))
        }
        run.output(catkin("config", *options.toTypedArray()), "catkin cannot create a workspace in $root.")
    }

    override fun load(run: CommandRunner): ProjectModel {
        val packages = run.output(catkin("list", "--unformatted"), "catkin cannot list the packages of $root.")
            .map(String::trim).filter(String::isNotEmpty)
        if (packages.isEmpty()) throw WorkspaceException("There are no catkin packages in ${profile.sourceSpace}.")

        val fileApi = packages.associateWith { CMakeFileApi(profile.buildSpace.resolve(it)) }
        val hadModel = fileApi.values.all(CMakeFileApi::hasReply)
        fileApi.values.forEach(CMakeFileApi::request)

        // `make` reruns CMake on its own when a CMake file changed; a package configured before the request needs a push.
        val force = if (hadModel) emptyList() else listOf("--force-cmake")
        val failed = mutableListOf<String>()
        val exitCode = make(force + "--continue-on-failure", "cmake_check_build_system", run) { line ->
            UNSUCCESSFUL_PACKAGE.find(line)?.let { failed += it.groupValues[1] }
        }

        val models = fileApi.mapNotNull { (name, api) -> api.read(name) }
        if (models.isEmpty()) {
            throw WorkspaceException("catkin build could not configure any package (exit code $exitCode). See its output in the Build window.")
        }
        generateMessages(models, run)
        val missing = packages - models.map(RosPackage::name).toSet()
        return ProjectModel(models.map(::withTests).map(::withoutBundledGtest), (missing + failed).distinct())
    }

    /** catkin gathers test programs in a target of their own, `tests`, and adds `_run_tests_<package>` once there is any test. */
    private fun withTests(rosPackage: RosPackage): RosPackage {
        val tests = rosPackage.targets.find { it.name == "tests" }?.dependencies.orEmpty().toSet()
        return rosPackage.copy(
            targets = rosPackage.targets.map { it.copy(isTest = it.kind == TargetKind.EXECUTABLE && it.name in tests) },
            hasTests = rosPackage.targets.any { it.name == "_run_tests_${rosPackage.name}" },
        )
    }

    /** Message headers appear only during a build, and without them every `#include` of a message is an error. */
    private fun generateMessages(packages: List<RosPackage>, run: CommandRunner) {
        for (rosPackage in packages) {
            val target = "${rosPackage.name}_generate_messages_cpp"
            if (rosPackage.targets.any { it.name == target && it.kind == TargetKind.UTILITY }) {
                make(listOf("--no-deps", rosPackage.name), target, run)
            }
        }
    }

    override fun build(packages: List<String>, run: CommandRunner): Boolean =
        live("build", packages, run)

    override fun buildTests(packageName: String, run: CommandRunner): Boolean =
        // Two steps, because --make-args would also apply to the dependencies, which may have no tests
        build(listOf(packageName), run) && live("build", listOf("--no-deps", packageName, "--make-args", "tests"), run)

    override fun test(packages: List<String>, run: CommandRunner): Boolean =
        // `catkin test` builds the test programs, but not the packages they depend on
        build(packages, run) && live("test", listOf("--continue-on-failure") + packages, run)

    /** Runs a command the user waits for and wants to watch. */
    private fun live(verb: String, arguments: List<String>, run: CommandRunner): Boolean =
        run.run(LIVE + COLORS + catkin(verb, *QUIET, "--verbose", "--interleave-output", *arguments.toTypedArray())) {} == 0

    override fun runtimeEnvironment(run: CommandRunner): Map<String, String> {
        val setup = profile.develSpace.resolve("setup.bash")
        if (!setup.exists()) throw WorkspaceException("$setup does not exist. Build the workspace first.")
        // Values may contain line breaks, so variables are separated with NUL.
        return run.output(inEnvironment(setup, listOf("env", "-0")), "Cannot load $setup.")
            .joinToString("\n").split('\u0000').filter { '=' in it }
            .associate { it.substringBefore('=').trimStart('\n') to it.substringAfter('=') }
    }

    /** Runs one make target in the packages instead of building them. */
    private fun make(options: List<String>, target: String, run: CommandRunner, onLine: (String) -> Unit = {}): Int =
        // --make-args takes everything that follows, so it has to be last
        run.run(listOf("env") + COLORS + catkin("build", *QUIET, *options.toTypedArray(), "--make-args", target), onLine)

    private fun catkin(verb: String, vararg arguments: String): List<String> {
        val command = listOf("catkin", verb, "--workspace", root.toString()) + arguments
        return inEnvironment(distribution().resolve("setup.bash"), command)
    }

    private fun distribution(): Path {
        profile.extendPath?.let { return it }
        val installed = if (distributions.isDirectory()) {
            distributions.listDirectoryEntries().filter { it.resolve("setup.bash").isRegularFile() && it.resolve(".catkin").exists() }
        } else emptyList()
        return installed.singleOrNull() ?: throw WorkspaceException(
            if (installed.isEmpty()) "ROS 1 is not installed in $distributions. CLion has to run where ROS is, e.g. in the dev container."
            else "There are several ROS 1 distributions in $distributions. Choose one with: catkin config --extend $distributions/<name>",
        )
    }

    companion object {
        private val QUIET = arrayOf("--no-status", "--no-notify", "--summarize")
        /** Every line as soon as it is there. Without the empty VERBOSE, --verbose makes make print its commands too. */
        private val LIVE = listOf("env", "PYTHONUNBUFFERED=1", "VERBOSE=")
        /** For catkin and for the progress of make. The option --force-color does not work in front of a verb. */
        private val COLORS = listOf("CATKIN_TOOLS_FORCE_COLOR=1", "CLICOLOR_FORCE=1")
        /** A line of the summary `catkin build` ends with. */
        private val UNSUCCESSFUL_PACKAGE = Regex("""^\s*\[\s*(?:Failed|Abandoned)]\s+(\S+)""")
        private val BUNDLED_GTEST = setOf("gtest", "gtest_main", "gmock", "gmock_main")

        /** Finds the workspace [directory] belongs to: the repository is usually opened, not the workspace around it. */
        fun find(directory: Path): CatkinWorkspace? {
            val ancestors = generateSequence(directory.toAbsolutePath().normalize()) { it.parent }
            val root = ancestors.firstOrNull(::isInitialized) ?: return null
            return CatkinWorkspace(root)
        }

        fun isInitialized(root: Path): Boolean = root.resolve(".catkin_tools").isDirectory()

        /** True if [directory] holds catkin packages, whether or not they are in an initialised workspace. */
        fun hasPackages(directory: Path, depth: Int = 3): Boolean {
            if (directory.resolve("package.xml").isRegularFile()) return true
            if (depth == 0 || !directory.isDirectory()) return false
            return directory.listDirectoryEntries().any { it.isDirectory() && !it.name.startsWith(".") && hasPackages(it, depth - 1) }
        }

        /** Every package configures its own copy of gtest, nobody works on it. */
        private fun withoutBundledGtest(rosPackage: RosPackage) =
            rosPackage.copy(targets = rosPackage.targets.filter { it.name !in BUNDLED_GTEST && it.kind != TargetKind.UTILITY })

        /** Runs [command] in bash after loading [setup]. The function hides the arguments from the script, which would read them. */
        private fun inEnvironment(setup: Path, command: List<String>): List<String> =
            listOf("bash", "-c", "load() { source \"\$setup\"; }; setup=\$0; load >&2 && exec \"\$@\"", setup.toString()) + command
    }
}

/** Settings of a catkin_tools profile. Paths in its file are relative to the workspace. */
internal class Profile(root: Path, settings: Map<String, String>) {
    val sourceSpace: Path = root.resolve(settings["source_space"] ?: "src")
    val buildSpace: Path = root.resolve(settings["build_space"] ?: "build")
    val develSpace: Path = root.resolve(settings["devel_space"] ?: "devel")
    val logSpace: Path = root.resolve(settings["log_space"] ?: "logs")
    val extendPath: Path? = settings["extend_path"]?.let(root::resolve)

    companion object {
        fun active(root: Path): Profile {
            val profiles = root.resolve(".catkin_tools/profiles")
            val name = read(profiles.resolve("profiles.yaml"))["active"] ?: "default"
            return Profile(root, read(profiles.resolve(name).resolve("config.yaml")))
        }

        /** The top-level `key: value` lines are all we need from these files. */
        private fun read(file: Path): Map<String, String> {
            if (!file.isRegularFile()) return emptyMap()
            return file.readLines().mapNotNull { line ->
                SETTING.matchEntire(line)?.destructured?.let { (key, value) -> key to value.trim('\'', '"') }
            }.filter { (_, value) -> value != "null" }.toMap()
        }

        private val SETTING = Regex("""(\w+): +(\S.*)""")
    }
}
