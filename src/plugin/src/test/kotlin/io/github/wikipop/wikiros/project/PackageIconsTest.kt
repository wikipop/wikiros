package io.github.wikipop.wikiros.project

import com.intellij.icons.AllIcons
import com.intellij.ide.projectView.ViewSettings
import com.intellij.ide.projectView.impl.nodes.PsiDirectoryNode
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class PackageIconsTest : BasePlatformTestCase() {
    fun `test directory with package xml has the package icon`() {
        myFixture.addFileToProject("slam/package.xml", "<package/>")
        assertSame(AllIcons.Nodes.Package, iconOf("slam"))
    }

    fun `test other directories keep their icon`() {
        myFixture.addFileToProject("slam/package.xml", "<package/>")
        myFixture.addFileToProject("slam/src/node.cpp", "")
        assertNotSame(AllIcons.Nodes.Package, iconOf("slam/src"))
    }

    /** Icon of the node the project tree shows for the directory. */
    private fun iconOf(path: String) = PsiDirectoryNode(
        project, psiManager.findDirectory(myFixture.findFileInTempDir(path))!!, ViewSettings.DEFAULT,
    ).apply { update() }.presentation.getIcon(false)
}
