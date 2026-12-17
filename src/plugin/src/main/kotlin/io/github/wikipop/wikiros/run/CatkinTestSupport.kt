package io.github.wikipop.wikiros.run

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationType
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Pair
import com.jetbrains.cidr.execution.CidrBuildConfiguration
import com.jetbrains.cidr.execution.CidrBuildConfigurationHelper
import com.jetbrains.cidr.execution.CidrBuildTarget
import com.jetbrains.cidr.execution.CidrRunConfiguration
import com.jetbrains.cidr.execution.CidrTargetRunConfigurationBinder
import com.jetbrains.cidr.execution.testing.CidrTestBuildSystemSupport
import com.jetbrains.cidr.execution.testing.CidrTestRunConfiguration
import com.jetbrains.cidr.execution.testing.CidrTestRunConfigurationData
import com.jetbrains.cidr.execution.testing.CidrTestRunConfigurationTypeBase
import com.jetbrains.cidr.lang.workspace.OCResolveConfiguration
import io.github.wikipop.wikiros.build.PackageBuild
import io.github.wikipop.wikiros.project.RosProject
import org.jdom.Element

/** Tells CLion's test frameworks how to run tests built by catkin. They bring the tree of results and the icons next to tests. */
class CatkinTestSupport : CidrTestBuildSystemSupport {
    override val id = "Catkin"
    override fun isAvailable(project: Project) = RosProject.of(project).workspace != null
    override fun ownsObsoleteStoredConfiguration(element: Element) = false

    override fun createRunConfiguration(
        project: Project,
        factory: ConfigurationFactory,
        testDataFactory: (CidrTestRunConfiguration) -> CidrTestRunConfigurationData<*>,
    ) = TestConfiguration(project, factory, testDataFactory)

    override fun createEditor(
        project: Project,
        editorFactory: (CidrBuildConfigurationHelper<out CidrBuildConfiguration, out CidrBuildTarget<*>>) -> SettingsEditor<out CidrRunConfiguration<*, *>>,
    ) = editorFactory(TestPrograms(project))

    override fun getBinder(project: Project) = TestBinder

    override fun hasTestConfiguration(
        target: CidrBuildTarget<*>,
        helper: CidrBuildConfigurationHelper<out CidrBuildConfiguration, out CidrBuildTarget<*>>,
        testLibNames: Set<String>,
    ) = target is TestProgram

    companion object {
        /** Makes *Google Test* configurations for catkin; null if the plugin with Google Test is disabled. */
        val googleTest: ConfigurationFactory?
            get() {
                val type = ConfigurationType.CONFIGURATION_TYPE_EP.extensionList.find { it.id == "CMakeGoogleTestRunConfigurationType" }
                val support = CidrTestBuildSystemSupport.EP_NAME.findExtension(CatkinTestSupport::class.java) ?: return null
                return (type as? CidrTestRunConfigurationTypeBase)?.getFactory(support)
            }
    }
}

/** Finds the program a source file with tests belongs to. */
object TestBinder : CidrTargetRunConfigurationBinder<PackageBuild, TestProgram, TestConfiguration> {
    override fun isSupportedRunConfiguration(configuration: RunConfiguration) = configuration is TestConfiguration

    override fun getTargetAndConfiguration(configuration: TestConfiguration): Pair<TestProgram, PackageBuild> {
        val program = configuration.node?.let(::TestProgram)
        return Pair(program, program?.buildConfigurations?.single())
    }

    override fun getTargetFromResolveConfiguration(configuration: OCResolveConfiguration): TestProgram? =
        TestPrograms(configuration.project).targets.find { it.node.toString() == configuration.uniqueId }
}
