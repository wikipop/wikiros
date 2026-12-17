package io.github.wikipop.wikiros.project

import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.impl.DirectoryIndexExcludePolicy
import com.intellij.openapi.vfs.VfsUtilCore

/** Keeps build and log directories out of search and indexing when the whole workspace is opened. */
class ExcludedDirs(private val project: Project) : DirectoryIndexExcludePolicy {
    override fun getExcludeUrlsForProject(): Array<String> =
        RosProject.of(project).workspace?.excludedDirs.orEmpty()
            .map { VfsUtilCore.pathToUrl(it.toString()) }.toTypedArray()
}
