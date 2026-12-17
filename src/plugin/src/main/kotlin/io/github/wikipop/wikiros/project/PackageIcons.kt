package io.github.wikipop.wikiros.project

import com.intellij.icons.AllIcons
import com.intellij.ide.projectView.PresentationData
import com.intellij.ide.projectView.ProjectViewNode
import com.intellij.ide.projectView.ProjectViewNodeDecorator

/** Shows directories with a package.xml as packages in the project tree. */
class PackageIcons : ProjectViewNodeDecorator {
    override fun decorate(node: ProjectViewNode<*>, data: PresentationData) {
        val directory = node.virtualFile?.takeIf { it.isValid && it.isDirectory } ?: return
        if (directory.findChild("package.xml")?.isDirectory == false) data.setIcon(AllIcons.Nodes.Package)
    }
}
