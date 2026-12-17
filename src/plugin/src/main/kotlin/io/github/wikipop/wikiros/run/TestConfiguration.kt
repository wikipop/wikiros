package io.github.wikipop.wikiros.run

import com.intellij.execution.Executor
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.project.Project
import com.jetbrains.cidr.execution.BuildTargetAndConfigurationData
import com.jetbrains.cidr.execution.CidrRunConfiguration
import com.jetbrains.cidr.execution.testing.CidrTestRunConfiguration
import com.jetbrains.cidr.execution.testing.CidrTestRunConfigurationBuildSystem
import com.jetbrains.cidr.execution.testing.CidrTestRunConfigurationData
import com.jetbrains.cidr.execution.testing.CidrTestRunConfigurationTypeBase
import io.github.wikipop.wikiros.build.PackageBuild
import io.github.wikipop.wikiros.project.RosProject
import org.jdom.Element
import java.nio.file.Path

/** CLion's *Google Test* configuration for a program built by catkin. Which tests to run is up to [getTestData]. */
class TestConfiguration(
    project: Project,
    factory: ConfigurationFactory,
    testDataFactory: (CidrTestRunConfiguration) -> CidrTestRunConfigurationData<*>,
) : CidrRunConfiguration<PackageBuild, TestProgram>(project, factory, ""), CidrTestRunConfiguration, ProgramConfiguration {
    private var tests = testDataFactory(this)

    override fun getTestData() = tests
    override fun getHelper() = TestPrograms(project)

    override var node: Node?
        get() = targetAndConfigurationData?.target?.let { Node(it.projectName, it.targetName) }
        set(value) {
            targetAndConfigurationData = value?.let { BuildTargetAndConfigurationData(TestProgram(it), PackageBuild(it.packageName)) }
        }
    override val arguments: String? get() = programParameters
    override val environment: Map<String, String> get() = envs
    override val directory: Path? get() = workingDirectory?.ifBlank { null }?.let(Path::of)

    val isWholeProgram get() = listOf(tests.testSuite, tests.testName, tests.testPattern).all { it.isNullOrEmpty() }
    override val isUntouched get() = isWholeProgram && arguments.isNullOrBlank() && envs.isEmpty() && directory == null

    override fun getConfigurationEditor() = (type as CidrTestRunConfigurationTypeBase).createEditor(this as RunConfiguration)

    override fun suggestedName(): String? = tests.suggestedName(suggestNameForTarget())

    override fun checkConfiguration() {
        CidrTestRunConfigurationBuildSystem.getInstance(project).checkBelongsToActiveBuildSystem(this)
        val node = node ?: throw RuntimeConfigurationError("Choose a test program to run")
        if (RosProject.of(project).model != null && findTarget() == null) {
            throw RuntimeConfigurationError("There is no $node in the workspace")
        }
        tests.checkData()
    }

    override fun getState(executor: Executor, environment: ExecutionEnvironment): CommandLineState? =
        createState(environment, executor, null)

    override fun createLauncher(environment: ExecutionEnvironment) = ProgramLauncher(this)

    override fun getPriority() = TEST_PRIORITY

    override fun readExternal(element: Element) {
        super<CidrRunConfiguration>.readExternal(element)
        tests.readExternal(element)
    }

    override fun writeExternal(element: Element) {
        super<CidrRunConfiguration>.writeExternal(element)
        tests.writeExternal(element)
    }

    override fun clone(): RunConfiguration =
        (super<CidrRunConfiguration>.clone() as TestConfiguration).also { it.tests = tests.cloneForConfiguration(it) }
}
