package io.github.wikipop.wikiros.ros1

import io.github.wikipop.wikiros.core.CommandRunner
import io.github.wikipop.wikiros.core.WorkspaceException
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createParentDirectories
import kotlin.io.path.div
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatkinWorkspaceTest {
    @TempDir
    lateinit var root: Path

    /** catkin commands that were run, without the environment wrapper */
    private val commands = mutableListOf<String>()

    private fun initialise(config: String = "extend_path: /opt/ros/noetic\n", profile: String = "default") {
        write(root / ".catkin_tools/profiles/profiles.yaml", "active: $profile\n")
        write(root / ".catkin_tools/profiles/$profile/config.yaml", config)
    }

    @Test
    fun `finds the workspace around an opened repository`() {
        initialise()
        val repository = (root / "src/repo").createDirectories()
        assertEquals(root, CatkinWorkspace.find(repository)?.root)
        assertEquals(root, CatkinWorkspace.find(root)?.root)
        assertNull(CatkinWorkspace.find(root.parent))
    }

    @Test
    fun `uses directories of the active profile`() {
        initialise("build_space: build_debug\nlog_space: logs\nextend_path: null\nwhitelist: []\n", profile = "debug")
        assertEquals(listOf(root / "build_debug", root / "logs"), CatkinWorkspace(root).excludedDirs)
    }

    @Test
    fun `a broken package does not prevent loading the others`() {
        initialise()
        val model = CatkinWorkspace(root).load(catkin(packages = listOf("good", "broken", "dependent")) { configured("good") })
        assertEquals(listOf("good"), model.packages.map { it.name })
        assertEquals(listOf("broken", "dependent"), model.failedPackages)
    }

    @Test
    fun `configures without compiling and then generates only the messages of the workspace`() {
        initialise()
        val runner = catkin(packages = listOf("msgs", "node")) {
            configured("msgs", "msgs_generate_messages_cpp", "std_msgs_generate_messages_cpp")
            configured("node", "std_msgs_generate_messages_cpp")
        }
        CatkinWorkspace(root).load(runner)
        assertEquals(
            listOf(
                "list --unformatted",
                "build --no-status --no-notify --summarize --force-cmake --continue-on-failure --make-args cmake_check_build_system",
                "build --no-status --no-notify --summarize --no-deps msgs --make-args msgs_generate_messages_cpp",
            ),
            commands,
        )
        commands.clear()
        CatkinWorkspace(root).load(runner)
        assertTrue("--force-cmake" !in commands[1], "packages that already have a model are not configured from scratch")
    }

    @Test
    fun `recognises test programs`() {
        initialise()
        val model = CatkinWorkspace(root).load(catkin(packages = listOf("tested", "plain")) {
            configured("tested", "_run_tests_tested")
            val reply = root / "build/tested/.cmake/api/v1/reply"
            write(reply / "codemodel.json", """{"paths": {"source": "/src"}, "configurations": [{"targets": [
                {"jsonFile": "tests.json"}, {"jsonFile": "_run_tests_tested.json"}, {"jsonFile": "node.json"}, {"jsonFile": "node-test.json"}]}]}""")
            write(reply / "tests.json", """{"name": "tests", "type": "UTILITY", "dependencies": [{"id": "node-test::@6890427a1f51a3e7e1df"}]}""")
            for (name in listOf("node", "node-test")) write(reply / "$name.json", """{"name": "$name", "type": "EXECUTABLE"}""")
            configured("plain", "tests", "run_tests")
        })
        assertEquals(mapOf("tested" to true, "plain" to false), model.packages.associate { it.name to it.hasTests })
        assertEquals(mapOf("node" to false, "node-test" to true), model.packages.first().executables.associate { it.name to it.isTest })
    }

    @Test
    fun `builds a package before testing it`() {
        initialise()
        assertTrue(CatkinWorkspace(root).test(listOf("node"), catkin(emptyList()) {}))
        assertEquals(listOf("build", "test"), commands.map { it.substringBefore(' ') })
        assertFalse(CatkinWorkspace(root).test(listOf("node")) { _, _ -> 1 })
    }

    @Test
    fun `a new workspace refers to packages outside of it`() {
        val ros = root / "ros"
        write(ros / "noetic/setup.bash", "")
        write(ros / "noetic/.catkin", "")
        val repository = (root / "repo").createDirectories()
        fun initialize(workspace: Path, source: Path): List<String> {
            var command = emptyList<String>()
            CatkinWorkspace(workspace, ros).initialize(source) { it, _ -> command = it; 0 }
            return command
        }

        val separate = initialize(root / "ws", repository)
        assertEquals(repository.toString(), separate[separate.indexOf("--source-space") + 1])
        assertEquals((ros / "noetic").toString(), separate[separate.indexOf("--extend") + 1])
        assertTrue("--source-space" !in initialize(root / "ws", root / "ws/src"), "src is the default")
        assertFailsWith<WorkspaceException> { initialize(repository / "ws", repository) }
    }

    @Test
    fun `an existing workspace is never reconfigured`() {
        initialise("extend_path: /opt/ros/noetic\nsource_space: /code/repo\n")
        val workspace = CatkinWorkspace(root)
        val fail = CommandRunner { _, _ -> error("nothing should run") }
        workspace.initialize(Path.of("/code/repo"), fail)
        assertFailsWith<WorkspaceException> { workspace.initialize(Path.of("/code/other"), fail) }
    }

    @Test
    fun `explains that ROS is missing`() {
        initialise("extend_path: null\n")
        val error = assertFailsWith<WorkspaceException> { CatkinWorkspace(root, distributions = root / "none").build(emptyList()) { _, _ -> 0 } }
        assertTrue("ROS 1 is not installed" in error.message!!)
    }

    @Test
    fun `reads variables that span lines`() {
        initialise()
        write(root / "devel/setup.bash", "")
        val environment = CatkinWorkspace(root).runtimeEnvironment { _, onLine ->
            listOf("A=1\u0000F=first", "second\u0000B=x=y\u0000").forEach(onLine)
            0
        }
        assertEquals(mapOf("A" to "1", "F" to "first\nsecond", "B" to "x=y"), environment)
    }

    private fun catkin(packages: List<String>, onConfigure: () -> Unit) = CommandRunner { command, onLine ->
        val arguments = command.drop(command.indexOf(root.toString()) + 1)
        val verb = command[command.indexOf("--workspace") - 1]
        commands += (listOf(verb) + arguments).joinToString(" ")
        if (verb == "list") packages.forEach(onLine)
        if (arguments.last() == "cmake_check_build_system") {
            onConfigure()
            listOf(" [Successful] good", " [ Abandoned] dependent", " [    Failed] broken").filter { it.substringAfter("] ") in packages }.forEach(onLine)
        }
        0
    }

    private fun configured(name: String, vararg utilities: String) {
        val reply = root / "build/$name/.cmake/api/v1/reply"
        write(reply / "index-1.json", """{"reply": {"codemodel-v2": {"jsonFile": "codemodel.json"}}}""")
        write(reply / "codemodel.json", """{"paths": {"source": "$root/src/$name"}, "configurations": [{"targets": [${utilities.joinToString { """{"jsonFile": "$it.json"}""" }}]}]}""")
        for (utility in utilities) write(reply / "$utility.json", """{"name": "$utility", "type": "UTILITY"}""")
    }

    private fun write(file: Path, content: String) = file.createParentDirectories().writeText(content)
}
