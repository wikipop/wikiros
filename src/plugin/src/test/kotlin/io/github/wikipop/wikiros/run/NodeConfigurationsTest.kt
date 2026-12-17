package io.github.wikipop.wikiros.run

import com.intellij.execution.RunManager
import com.intellij.testFramework.HeavyPlatformTestCase
import io.github.wikipop.wikiros.core.ProjectModel
import io.github.wikipop.wikiros.core.RosPackage
import io.github.wikipop.wikiros.core.Target
import io.github.wikipop.wikiros.core.TargetKind
import org.jdom.Element
import java.nio.file.Path

class NodeConfigurationsTest : HeavyPlatformTestCase() {
    private val configurations get() = NodeConfigurations.of(project)
    private val runManager get() = RunManager.getInstance(project)
    private val all get() = runManager.getConfigurationSettingsList(NodeConfigurationType::class.java)
    private val tests get() = runManager.getConfigurationSettingsList(CatkinTestSupport.googleTest!!.type)
    private val names get() = all.map { listOfNotNull(it.folderName, it.name).joinToString("/") }.sorted()

    fun `test every node gets a configuration`() {
        configurations.update(model("slam" to listOf("node", "demo"), "control" to listOf("demo"), "messages" to emptyList()))
        assertEquals(listOf("demo (1)", "slam/demo", "slam/node"), names)
        assertNotNull(runManager.selectedConfiguration)
    }

    fun `test the node is built before it runs`() {
        configurations.update(model("slam" to listOf("node")))
        assertEquals(listOf("catkin build"), all.single().configuration.beforeRunTasks.map { BuildBeforeRun().name })
        assertInstanceOf(all.single().configuration.beforeRunTasks.single(), BuildBeforeRun.Task::class.java)
    }

    fun `test folder follows the number of nodes but never replaces one made by the user`() {
        configurations.update(model("slam" to listOf("node", "demo"), "control" to listOf("control")))
        all.single { it.name == "control" }.folderName = "mine"
        configurations.update(model("slam" to listOf("node"), "control" to listOf("control", "extra")))
        assertEquals(listOf("control/extra", "mine/control", "node"), names)
    }

    fun `test deleted configuration does not come back on its own`() {
        val model = model("slam" to listOf("node", "demo"))
        configurations.update(model)
        runManager.removeConfiguration(all.single { it.name == "demo" })
        configurations.update(model)
        assertEquals(listOf("slam/node"), names)

        assertTrue(configurations.get(Node("slam", "demo")).isTemporary)
    }

    fun `test configuration goes away with its node unless the user changed it`() {
        configurations.update(model("slam" to listOf("node", "old", "tuned")))
        (all.single { it.name == "tuned" }.configuration as NodeConfiguration).options.arguments = "_rate:=10"
        configurations.update(model("slam" to listOf("node")))
        assertEquals(listOf("node", "slam/tuned"), names)
    }

    fun `test configurations of a package that failed to load stay`() {
        configurations.update(model("slam" to listOf("node"), "control" to listOf("control")))
        configurations.update(model("slam" to listOf("node")).copy(failedPackages = listOf("control")))
        assertEquals(listOf("control", "node"), names)
    }

    fun `test a test program gets a Google Test configuration`() {
        configurations.update(withTests(model("slam" to listOf("node", "slam-test")), "slam-test"))
        assertEquals("one node and one test need no folder", listOf("node"), names)
        val settings = tests.single()
        assertEquals("slam-test", settings.name)
        assertNull(settings.folderName)
        assertInstanceOf(settings.configuration.beforeRunTasks.first(), BuildBeforeRun.Task::class.java)
        assertSame(settings, configurations.get(Node("slam", "slam-test")))
    }

    fun `test a node that turns out to be a test changes its configuration`() {
        val model = model("slam" to listOf("slam-test"))
        configurations.update(model)
        assertEquals(listOf("slam-test"), names)
        configurations.update(withTests(model, "slam-test"))
        assertEmpty(names)
        assertEquals(listOf("slam-test"), tests.map { it.name })
    }

    fun `test a single test keeps its choice and does not stand for the program`() {
        val model = withTests(model("slam" to listOf("slam-test")), "slam-test")
        configurations.update(model)
        val single = tests.single().configuration.clone() as TestConfiguration
        single.testData.testSuite = "Vec2"
        single.testData.testName = "adds"
        assertFalse(single.isWholeProgram)
        assertTrue("a copy has its own choice", (tests.single().configuration as TestConfiguration).isWholeProgram)

        val saved = Element("configuration").also(single::writeExternal)
        val restored = CatkinTestSupport.googleTest!!.createTemplateConfiguration(project) as TestConfiguration
        restored.readExternal(saved)
        assertEquals(Node("slam", "slam-test"), restored.node)
        assertEquals("Vec2" to "adds", restored.testData.testSuite to restored.testData.testName)
    }

    private fun withTests(model: ProjectModel, test: String) = model.copy(
        packages = model.packages.map { it.copy(targets = it.targets.map { target -> target.copy(isTest = target.name == test) }) },
    )

    private fun model(vararg packages: Pair<String, List<String>>) = ProjectModel(
        packages.map { (name, nodes) ->
            RosPackage(name, Path.of("/ws/src", name), nodes.map { Target(it, TargetKind.EXECUTABLE, Path.of("/ws/devel", it), emptyList()) })
        },
    )
}
