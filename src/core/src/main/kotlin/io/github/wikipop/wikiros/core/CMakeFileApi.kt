package io.github.wikipop.wikiros.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.reader

/**
 * Reads the project model CMake leaves in a build directory.
 * See https://cmake.org/cmake/help/latest/manual/cmake-file-api.7.html
 */
class CMakeFileApi(private val buildDir: Path) {
    private val query = buildDir.resolve(".cmake/api/v1/query")
    private val reply = buildDir.resolve(".cmake/api/v1/reply")

    /** Asks CMake to write the model during its next run. */
    fun request() {
        query.createDirectories()
        for (kind in QUERIES) query.resolve(kind).let { if (!it.exists()) it.createFile() }
    }

    fun hasReply(): Boolean = latestIndex() != null

    fun read(packageName: String): RosPackage? {
        val answers = read(latestIndex() ?: return null).getAsJsonObject("reply")
        fun answer(kind: String) = answers.getAsJsonObject(kind)?.get("jsonFile")?.let { read(reply.resolve(it.asString)) }

        val codemodel = answer(CODEMODEL) ?: return null
        val compilers = answer(CACHE)?.let(::compilers).orEmpty()
        val sourceDir = Path.of(codemodel.getAsJsonObject("paths")["source"].asString)
        val configuration = codemodel.getAsJsonArray("configurations").first().asJsonObject
        val targets = configuration.getAsJsonArray("targets")
            .map { read(reply.resolve(it.asJsonObject["jsonFile"].asString)) }
            .mapNotNull { target(it, sourceDir, compilers) }
        return RosPackage(packageName, sourceDir, targets)
    }

    private fun target(json: JsonObject, sourceDir: Path, compilers: Map<String, Path>): Target? {
        val kind = when (json["type"].asString) {
            "EXECUTABLE" -> TargetKind.EXECUTABLE
            "UTILITY" -> TargetKind.UTILITY
            "INTERFACE_LIBRARY" -> return null
            else -> TargetKind.LIBRARY
        }
        val groups = json.objects("compileGroups").map { compileGroup(it, compilers) }
        val sources = json.objects("sources").mapNotNull { source ->
            val group = source["compileGroupIndex"]?.let { groups[it.asInt] } ?: return@mapNotNull null
            CompiledSource(sourceDir.resolve(source["path"].asString).normalize(), group.language, group.compiler, group.switches)
        }
        val artifact = json.objects("artifacts").firstOrNull()?.let { buildDir.resolve(it["path"].asString).normalize() }
        // An id is the name followed by "::@" and a hash of the directory
        val dependencies = json.objects("dependencies").map { it["id"].asString.substringBefore("::@") }
        return Target(json["name"].asString, kind, artifact, sources, dependencies)
    }

    private class CompileGroup(val language: Language, val compiler: Path, val switches: List<String>)

    private fun compileGroup(json: JsonObject, compilers: Map<String, Path>): CompileGroup? {
        val name = json["language"].asString
        val language = when (name) {
            "C" -> Language.C
            "CXX" -> Language.CPP
            else -> return null
        }
        return CompileGroup(
            language,
            compilers[name] ?: return null,
            buildList {
                json.objects("defines").mapTo(this) { "-D" + it["define"].asString }
                json.objects("includes").flatMapTo(this) {
                    listOf(if (it["isSystem"]?.asBoolean == true) "-isystem" else "-I", it["path"].asString)
                }
                json.objects("compileCommandFragments").flatMapTo(this) { splitArguments(it["fragment"].asString) }
            },
        )
    }

    private fun compilers(cache: JsonObject): Map<String, Path> = cache.objects("entries").mapNotNull {
        val language = COMPILER_ENTRY.matchEntire(it["name"].asString)?.groupValues?.get(1)
        language?.to(Path.of(it["value"].asString))
    }.toMap()

    /** Index names contain a timestamp, so the last one is current. */
    private fun latestIndex(): Path? =
        if (reply.isDirectory()) reply.listDirectoryEntries("index-*.json").maxByOrNull { it.name } else null

    private fun read(file: Path): JsonObject = file.reader().use { JsonParser.parseReader(it).asJsonObject }

    private companion object {
        const val CODEMODEL = "codemodel-v2"
        const val CACHE = "cache-v2"
        val QUERIES = listOf(CODEMODEL, CACHE)
        val COMPILER_ENTRY = Regex("CMAKE_(C|CXX)_COMPILER")
    }
}

private fun JsonObject.objects(name: String): List<JsonObject> = getAsJsonArray(name)?.map { it.asJsonObject }.orEmpty()

/** Splits a fragment of a command line the way a POSIX shell does, without expanding anything. */
internal fun splitArguments(text: String): List<String> {
    val arguments = mutableListOf<String>()
    var current: StringBuilder? = null
    var quote: Char? = null
    var i = 0
    while (i < text.length) {
        val c = text[i++]
        when {
            quote == '\'' && c != '\'' -> current!!.append(c)
            c == quote -> quote = null
            c == '\\' && i < text.length && (quote == null || text[i] in "\"\\$`") ->
                current = (current ?: StringBuilder()).append(text[i++])
            quote == null && (c == '\'' || c == '"') -> {
                quote = c
                current = current ?: StringBuilder()
            }
            quote == null && c.isWhitespace() -> {
                current?.let { arguments += it.toString() }
                current = null
            }
            else -> current = (current ?: StringBuilder()).append(c)
        }
    }
    current?.let { arguments += it.toString() }
    return arguments
}
