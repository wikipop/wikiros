package io.github.wikipop.wikiros.ros1

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.div
import kotlin.test.Test
import kotlin.test.assertEquals

class NewWorkspaceTest {
    @TempDir
    lateinit var home: Path

    private fun packageIn(directory: Path) = (directory.createDirectories() / "package.xml").createFile()
    private fun suggestFor(directory: Path) = NewWorkspace.suggestFor(directory, home)

    @Test
    fun `a plain clone gets a workspace next to it`() {
        packageIn(home / "code/robot/node")
        assertEquals(NewWorkspace(home / "code/robot_ws", home / "code/robot"), suggestFor(home / "code/robot"))
    }

    @Test
    fun `a repository in src belongs to the workspace around it`() {
        packageIn(home / "ws/src/robot/node")
        assertEquals(NewWorkspace(home / "ws", home / "ws/src"), suggestFor(home / "ws/src/robot"))
    }

    @Test
    fun `src in the home directory is not a workspace`() {
        packageIn(home / "src/robot/node")
        assertEquals(NewWorkspace(home / "src/robot_ws", home / "src/robot"), suggestFor(home / "src/robot"))
    }

    @Test
    fun `a repository that keeps packages in src is a workspace itself`() {
        packageIn(home / "robot/src/node")
        assertEquals(NewWorkspace(home / "robot", home / "robot/src"), suggestFor(home / "robot"))
    }

    @Test
    fun `sources of a single package are not packages`() {
        packageIn(home / "node")
        (home / "node/src").createDirectories()
        assertEquals(NewWorkspace(home / "node_ws", home / "node"), suggestFor(home / "node"))
    }
}
