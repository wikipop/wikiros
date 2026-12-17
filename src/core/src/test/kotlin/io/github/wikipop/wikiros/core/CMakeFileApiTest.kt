package io.github.wikipop.wikiros.core

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.div
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CMakeFileApiTest {
    @TempDir
    lateinit var build: Path
    private val api by lazy { CMakeFileApi(build) }

    @Test
    fun `a request is a set of empty files and may be repeated`() {
        repeat(2) { api.request() }
        assertEquals(listOf("cache-v2", "codemodel-v2"), (build / ".cmake/api/v1/query").listDirectoryEntries().map { it.name }.sorted())
    }

    @Test
    fun `there is no model before CMake runs`() {
        api.request()
        assertNull(api.read("talker"))
    }

    @Test
    fun `reads targets with the switches of their sources`() {
        reply("index-2026-01-01.json", """{"reply": {}}""")
        reply("index-2026-01-02.json", """{"reply": {"codemodel-v2": {"jsonFile": "codemodel.json"}, "cache-v2": {"jsonFile": "cache.json"}}}""")
        reply("cache.json", """{"entries": [{"name": "CMAKE_CXX_COMPILER", "value": "/usr/bin/g++-14"}, {"name": "CMAKE_CXX_COMPILER_AR", "value": "/usr/bin/ar"}]}""")
        reply("codemodel.json", """{"paths": {"source": "/ws/src/talker", "build": "$build"},
            "configurations": [{"targets": [{"jsonFile": "node.json"}, {"jsonFile": "messages.json"}]}]}""")
        reply("messages.json", """{"name": "talker_generate_messages_cpp", "type": "UTILITY", "sources": [{"path": "x.rule"}]}""")
        reply("node.json", """{"name": "node", "type": "EXECUTABLE", "artifacts": [{"path": "/ws/devel/lib/talker/node"}],
            "sources": [{"path": "src/node.cpp", "compileGroupIndex": 0}, {"path": "include/node.h"}],
            "compileGroups": [{"language": "CXX", "defines": [{"define": "NAME=\"talker\""}],
                "includes": [{"path": "/ws/include"}, {"path": "/opt/ros/noetic/include", "isSystem": true}],
                "compileCommandFragments": [{"fragment": "-O2 -g"}, {"fragment": "-std=c++17"}]}]}""")

        val rosPackage = api.read("talker")!!
        assertEquals(Path("/ws/src/talker"), rosPackage.sourceDir)
        assertEquals(listOf("node"), rosPackage.executables.map { it.name })
        val node = rosPackage.executables.single()
        assertEquals(Path("/ws/devel/lib/talker/node"), node.artifact)
        assertEquals(
            CompiledSource(
                Path("/ws/src/talker/src/node.cpp"), Language.CPP, Path("/usr/bin/g++-14"),
                listOf("-DNAME=\"talker\"", "-I", "/ws/include", "-isystem", "/opt/ros/noetic/include", "-O2", "-g", "-std=c++17"),
            ),
            node.sources.single(),
        )
    }

    @Test
    fun `splits arguments like a shell`() {
        assertEquals(listOf("-O2", "-DA=b c", "-DQ=\"x\"", "", "-Wl,a b"), splitArguments(""" -O2  '-DA=b c' -DQ=\"x\" "" -Wl,a\ b """))
    }

    private fun reply(name: String, content: String) =
        (build / ".cmake/api/v1/reply").createDirectories().resolve(name).writeText(content)
}
