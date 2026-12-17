package io.github.wikipop.wikiros.core

import kotlin.io.path.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CompilerMessageTest {
    private fun parse(line: String) = CompilerMessage.parse(line, Path("/ws"))

    @Test
    fun `recognises gcc errors and warnings`() {
        assertEquals(CompilerMessage(Path("/ws/a.cpp"), 3, 9, true, "'y' was not declared"), parse("/ws/a.cpp:3:9: error: 'y' was not declared"))
        assertEquals(CompilerMessage(Path("/ws/a.cpp"), 3, 1, false, "unused"), parse("/ws/a.cpp:3: warning: unused"))
    }

    @Test
    fun `recognises messages in live output of catkin`() {
        assertEquals(CompilerMessage(Path("/ws/a.cpp"), 3, 9, true, "oops"), parse("[slam:make] /ws/a.cpp:3:9: error: oops"))
    }

    @Test
    fun `recognises messages in coloured output of catkin`() {
        val line = "[\u001B[36mslam\u001B[0m:\u001B[34mmake\u001B[0m] \u001B[0m/ws/a.cpp:3:9: error: oops\u001B[0m\u001B[0m"
        assertEquals(CompilerMessage(Path("/ws/a.cpp"), 3, 9, true, "oops"), parse(withoutColors(line)))
    }

    @Test
    fun `recognises cmake errors`() {
        assertEquals(CompilerMessage(Path("/ws/CMakeLists.txt"), 5, 1, true, "CMake: foo failed"), parse("CMake Error at CMakeLists.txt:5 (foo):"))
    }

    @Test
    fun `ignores the rest`() {
        assertNull(parse("/ws/a.cpp:3:9: note: suggested alternative"))
        assertNull(parse("[ 50%] Building CXX object a.cpp.o"))
    }
}
