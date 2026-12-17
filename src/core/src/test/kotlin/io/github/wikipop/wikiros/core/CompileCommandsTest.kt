package io.github.wikipop.wikiros.core

import com.google.gson.JsonParser
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.div
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.reader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Compares the model with the commands CMake itself would run (N2). Needs the build space of a real workspace configured with
 * `-DCMAKE_EXPORT_COMPILE_COMMANDS=ON` and loaded by the plugin.
 */
@EnabledIfEnvironmentVariable(named = "WIKIROS_BUILD_SPACE", matches = ".+")
class CompileCommandsTest {
    @Test
    fun `switches are the same as in compile commands`() {
        val packages = Path(System.getenv("WIKIROS_BUILD_SPACE")).listDirectoryEntries().filter { (it / "compile_commands.json").exists() }
        assertTrue(packages.isNotEmpty())
        var compared = 0
        for (build in packages) {
            val model = CMakeFileApi(build).read(build.name)!!
            val expected = compileCommands(build / "compile_commands.json")
            val actual = model.targets.flatMap { it.sources }.map { it.file to it.switches.normalized() }
            assertEquals(expected.map(Any::toString).sorted(), actual.map(Any::toString).sorted(), "package ${build.name}")
            compared += actual.size
        }
        println("Compared $compared commands of ${packages.size} packages")
    }

    private fun compileCommands(file: Path) = file.reader().use { JsonParser.parseReader(it).asJsonArray }.map { entry ->
        val json = entry.asJsonObject
        val arguments = splitArguments(json["command"].asString).drop(1)
        // Everything but "-o <object> -c <source>"
        Path(json["file"].asString) to arguments.take(arguments.lastIndexOf("-o")).normalized()
    }

    /** `-I dir` and `-Idir` mean the same. */
    private fun List<String>.normalized() = joinToString(" ").replace("-I ", "-I").replace("-isystem ", "-isystem")
}
