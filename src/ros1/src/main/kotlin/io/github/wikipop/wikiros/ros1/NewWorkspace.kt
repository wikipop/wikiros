package io.github.wikipop.wikiros.ros1

import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** A workspace to create: [root] is where catkin builds, [source] is where it looks for packages. */
data class NewWorkspace(val root: Path, val source: Path) {
    companion object {
        /** The usual place of a workspace for the opened [directory]. */
        fun suggestFor(directory: Path, home: Path = Path(System.getProperty("user.home"))): NewWorkspace {
            val parent = directory.parent ?: return NewWorkspace(directory, directory.resolve("src"))
            val grandparent = parent.parent
            return when {
                isWholeWorkspace(directory) -> NewWorkspace(directory, directory.resolve("src"))
                // ~/src is a common place for repositories of all kinds, not a workspace
                parent.name == "src" && grandparent != null && grandparent != home -> NewWorkspace(grandparent, parent)
                else -> NewWorkspace(parent.resolve("${directory.name}_ws"), directory)
            }
        }

        /** True if all packages are in `src`, as in a repository that is meant to be a workspace. */
        private fun isWholeWorkspace(directory: Path): Boolean {
            val source = directory.resolve("src")
            if (!source.isDirectory() || directory.resolve("package.xml").isRegularFile()) return false
            return CatkinWorkspace.hasPackages(source) &&
                directory.listDirectoryEntries().none { it != source && it.resolve("package.xml").isRegularFile() }
        }
    }
}
