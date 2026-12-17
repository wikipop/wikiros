package io.github.wikipop.wikiros.process

import com.intellij.build.DefaultBuildDescriptor
import com.intellij.build.FilePosition
import com.intellij.build.events.MessageEvent
import com.intellij.build.progress.BuildProgress
import com.intellij.build.progress.BuildProgressDescriptor
import com.intellij.execution.process.ProcessOutputType
import com.intellij.openapi.diagnostic.logger
import io.github.wikipop.wikiros.core.CommandRunner
import io.github.wikipop.wikiros.core.CompilerMessage
import io.github.wikipop.wikiros.core.WorkspaceException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.file.Path

/** Shows the commands of one operation, their output and the compiler messages in the Build window. */
class BuildOutput(
    private val progress: BuildProgress<BuildProgressDescriptor>,
    private val title: String,
    private val directory: Path,
    /** Opens the window right away, not only when the operation fails. */
    private val openWindow: Boolean = false,
) {
    /** @return result of [operation], or null if it failed; the user has been told why */
    suspend fun <T : Any> track(operation: suspend (CommandRunner) -> T): T? {
        val description = DefaultBuildDescriptor(Any(), title, directory.toString(), System.currentTimeMillis())
        description.isActivateToolWindowWhenAdded = openWindow
        description.isActivateToolWindowWhenFailed = true
        progress.start(object : BuildProgressDescriptor {
            override fun getTitle() = this@BuildOutput.title
            override fun getBuildDescriptor() = description
        })
        val context = currentCoroutineContext()
        val processes = ProcessRunner(directory, { progress.output(it + "\n", ProcessOutputType.STDOUT) }) { context.ensureActive() }
        return try {
            operation { command, onLine ->
                processes.run(command) { line ->
                    report(line)
                    onLine(line)
                }
            }.also { progress.finish() }
        } catch (e: CancellationException) {
            progress.cancel()
            throw e
        } catch (e: WorkspaceException) {
            val lines = e.message.orEmpty()
            progress.message(lines.lineSequence().first(), lines, MessageEvent.Kind.ERROR, null)
            progress.fail()
            null
        } catch (e: Exception) {
            progress.fail()
            LOG.error(e)
            null
        }
    }

    private fun report(line: String) {
        val message = CompilerMessage.parse(line, directory) ?: return
        val kind = if (message.isError) MessageEvent.Kind.ERROR else MessageEvent.Kind.WARNING
        progress.fileMessage(message.text, line, kind, FilePosition(message.file, message.line - 1, message.column - 1))
    }

    private companion object {
        val LOG = logger<BuildOutput>()
    }
}
