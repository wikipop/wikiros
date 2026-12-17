package io.github.wikipop.wikiros.core

import java.nio.file.Path

/** An error or a warning found in build output. Line and column count from 1. */
data class CompilerMessage(val file: Path, val line: Int, val column: Int, val isError: Boolean, val text: String) {
    companion object {
        /** A tool that builds several packages at once puts the package and the stage in front of live output. */
        private val ORIGIN = Regex("""^\[[\w-]+:[\w-]+] """)
        private val GCC = Regex("""(/[^:]+):(\d+):(?:(\d+):)? (fatal error|error|warning): (.+)""")
        private val CMAKE = Regex("""CMake (Error|Warning)(?: \(dev\))? at (/?[^:]+):(\d+) \((.+)\):""")

        /** @param baseDir directory the relative paths of CMake start from */
        fun parse(line: String, baseDir: Path): CompilerMessage? {
            val message = line.replace(ORIGIN, "")
            GCC.matchEntire(message)?.destructured?.let { (file, row, column, kind, text) ->
                return CompilerMessage(Path.of(file), row.toInt(), column.toIntOrNull() ?: 1, kind != "warning", text)
            }
            CMAKE.matchEntire(message)?.destructured?.let { (kind, file, row, command) ->
                return CompilerMessage(baseDir.resolve(file), row.toInt(), 1, kind == "Error", "CMake: $command failed")
            }
            return null
        }
    }
}
