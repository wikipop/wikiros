package io.github.wikipop.wikiros.process

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.KillableProcessHandler
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessListener
import com.intellij.execution.process.ProcessOutputType
import com.intellij.openapi.util.Key
import com.intellij.util.io.BaseDataReader
import com.intellij.util.io.BaseOutputReader
import io.github.wikipop.wikiros.core.CommandRunner
import io.github.wikipop.wikiros.core.withoutColors
import java.nio.file.Path

/** Runs commands in [directory]. [onOutput] gets every line as it is, with colours. [checkCanceled] is called regularly; the process is killed when it throws. */
class ProcessRunner(
    private val directory: Path,
    private val onOutput: (String) -> Unit = {},
    private val checkCanceled: () -> Unit = {},
) : CommandRunner {
    override fun run(command: List<String>, onLine: (String) -> Unit): Int {
        val commandLine = GeneralCommandLine(command).withWorkingDirectory(directory).withRedirectErrorStream(true)
        val handler = object : KillableProcessHandler(commandLine) {
            override fun readerOptions() = object : BaseOutputReader.Options() {
                override fun policy() = BaseDataReader.SleepingPolicy.BLOCKING
                override fun sendIncompleteLines() = false
            }
        }
        handler.addProcessListener(object : ProcessListener {
            override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
                if (outputType == ProcessOutputType.SYSTEM) return
                val line = visible(event.text)
                onOutput(line)
                onLine(withoutColors(line))
            }
        })
        handler.startNotify()
        try {
            while (!handler.waitFor(CANCEL_CHECK_MS)) checkCanceled()
        } catch (e: Throwable) {
            handler.destroyProcess()
            throw e
        }
        return handler.exitCode ?: -1
    }

    private companion object {
        /** What a terminal would leave on screen: text after a carriage return overwrites the line. */
        fun visible(line: String) = line.trimEnd('\n', '\r').substringAfterLast('\r')

        const val CANCEL_CHECK_MS = 200L
    }
}
