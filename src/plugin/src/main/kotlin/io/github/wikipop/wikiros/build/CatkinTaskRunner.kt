package io.github.wikipop.wikiros.build

import com.intellij.openapi.project.Project
import com.intellij.task.ModuleBuildTask
import com.intellij.task.ModuleFilesBuildTask
import com.intellij.task.ProjectModelBuildTask
import com.intellij.task.ProjectTask
import com.intellij.task.ProjectTaskContext
import com.intellij.task.ProjectTaskRunner
import com.intellij.task.TaskRunnerResults
import com.jetbrains.cidr.execution.CidrBuildConfiguration
import io.github.wikipop.wikiros.project.RosProject
import org.jetbrains.concurrency.AsyncPromise
import org.jetbrains.concurrency.Promise
import java.util.concurrent.CancellationException

/** What CLion's *Build* builds for a node: its whole package, as catkin has no smaller unit. */
class PackageBuild(val packageName: String) : CidrBuildConfiguration {
    override fun getName() = packageName
}

/** Runs CLion's *Build* and *Build Project* with `catkin build`. */
class CatkinTaskRunner : ProjectTaskRunner() {
    override fun canRun(project: Project, task: ProjectTask, context: ProjectTaskContext?) = when (task) {
        is ProjectModelBuildTask<*> -> task.buildableElement is PackageBuild
        is ModuleFilesBuildTask -> false
        else -> task is ModuleBuildTask && RosProject.of(project).workspace != null
    }

    override fun run(project: Project, context: ProjectTaskContext, vararg tasks: ProjectTask): Promise<Result> {
        val packages = tasks.map { ((it as? ProjectModelBuildTask<*>)?.buildableElement as? PackageBuild)?.packageName }
        // A task without a package is *Build Project*, which covers the others
        val build = RosProject.of(project).build(if (null in packages) emptyList() else packages.filterNotNull().distinct())
        val result = AsyncPromise<Result>()
        build.whenComplete { succeeded, error ->
            result.setResult(
                when {
                    error is CancellationException -> TaskRunnerResults.ABORTED
                    succeeded == true -> TaskRunnerResults.SUCCESS
                    else -> TaskRunnerResults.FAILURE
                },
            )
        }
        return result
    }
}
