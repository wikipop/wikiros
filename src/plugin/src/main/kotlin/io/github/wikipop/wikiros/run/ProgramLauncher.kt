package io.github.wikipop.wikiros.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.KillableColoredProcessHandler
import com.intellij.execution.process.KillableProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.ui.ConsoleView
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.util.execution.ParametersListUtil
import com.intellij.util.system.LowLevelLocalMachineAccess
import com.intellij.util.system.OS
import com.intellij.xdebugger.XDebugProcess
import com.intellij.xdebugger.XDebugSession
import com.jetbrains.cidr.cpp.execution.debugger.backend.CLionGDBDriverConfiguration
import com.jetbrains.cidr.cpp.toolchains.CPPToolchains
import com.jetbrains.cidr.execution.CidrConsoleBuilder
import com.jetbrains.cidr.execution.CidrLauncher
import com.jetbrains.cidr.execution.TrivialInstaller
import com.jetbrains.cidr.execution.TrivialRunParameters
import com.jetbrains.cidr.execution.debugger.CidrLocalDebugProcess
import com.jetbrains.cidr.execution.runOnEDT
import com.jetbrains.cidr.execution.runOnIO
import com.jetbrains.cidr.execution.testing.CidrTestCommandLineState
import io.github.wikipop.wikiros.process.ProcessRunner
import io.github.wikipop.wikiros.core.WorkspaceException
import io.github.wikipop.wikiros.project.RosProject
import kotlin.io.path.isExecutable

/** Starts a program as `rosrun` would: in the environment of the workspace it belongs to. */
class ProgramLauncher(private val configuration: ProgramConfiguration) : CidrLauncher() {
    override fun getProject() = configuration.project

    override fun createProcess(state: CommandLineState): ProcessHandler {
        state.consoleBuilder = consoleBuilder(state)
        val commandLine = commandLine(state)
        // Results of tests are read from the output, which has to stay as it is
        val handler = if (state is CidrTestCommandLineState<*>) KillableProcessHandler(commandLine) else KillableColoredProcessHandler(commandLine)
        return handler.also { configProcessHandler(it, false, true, project) }
    }

    // The plugin supports only a CLion that runs where ROS is (ADR-0003)
    @OptIn(LowLevelLocalMachineAccess::class)
    override fun createDebugProcess(state: CommandLineState, session: XDebugSession): XDebugProcess {
        val toolchain = CPPToolchains.getInstance().defaultToolchain ?: CPPToolchains.Toolchain(OS.CURRENT)
        val parameters = TrivialRunParameters(CLionGDBDriverConfiguration(project, toolchain), TrivialInstaller(commandLine(state)))
        state.consoleBuilder = consoleBuilder(state)
        return runOnEDT(ThrowableComputable {
            CidrLocalDebugProcess(parameters, session, state.consoleBuilder).also {
                configProcessHandler(it.processHandler, it.isDetachDefault, true, project)
            }
        })
    }

    /** A test run shows a tree of tests next to the output. */
    private fun consoleBuilder(state: CommandLineState) = object : CidrConsoleBuilder(project, null, null) {
        override fun createConsole(): ConsoleView =
            if (state is CidrTestCommandLineState<*>) state.createConsole(this) else super.createConsole()
    }

    private fun commandLine(state: CommandLineState): GeneralCommandLine {
        val workspace = RosProject.of(project).workspace ?: throw ExecutionException("The catkin workspace is not loaded")
        val program = configuration.findTarget()?.artifact
            ?: throw ExecutionException("There is no ${configuration.node} in the workspace")
        if (!program.isExecutable()) throw ExecutionException("$program has not been built")
        val environment = runOnIO(ThrowableComputable<Map<String, String>, ExecutionException> {
            try {
                workspace.runtimeEnvironment(ProcessRunner(workspace.root))
            } catch (e: WorkspaceException) {
                throw ExecutionException(e.message, e)
            }
        })
        val commandLine = GeneralCommandLine(program.toString())
            .withParameters(ParametersListUtil.parse(configuration.arguments.orEmpty()))
            .withWorkingDirectory(configuration.directory ?: workspace.root)
            .withParentEnvironmentType(GeneralCommandLine.ParentEnvironmentType.NONE)
            .withEnvironment(environment + configuration.environment)
        // Adds the choice of tests
        return if (state is CidrTestCommandLineState<*>) state.prepareCommandLine(commandLine) else commandLine
    }
}
