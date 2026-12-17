import org.jetbrains.changelog.Changelog
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform")
    id("org.jetbrains.changelog") version "2.5.0"
}

kotlin {
    // Java version of the 2026.3 platform
    jvmToolchain(25)
    compilerOptions {
        // Otherwise every implemented platform interface gets overrides of its deprecated methods
        jvmDefault = JvmDefaultMode.NO_COMPATIBILITY
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":ros1"))
    testImplementation("junit:junit:4.13.2")

    intellijPlatform {
        clion(providers.gradleProperty("clionVersion"))
        bundledPlugins("com.intellij.clion", "com.intellij.nativeDebug")
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
    }
}

changelog {
    path = rootProject.file("CHANGELOG.md").path
}

intellijPlatform {
    // Name of the zip and of the directory the plugin is installed in
    projectName = "wikiros"
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "263"
        }
        changeNotes = provider {
            changelog.renderItem(changelog.get(project.version.toString()).withHeader(false), Changelog.OutputType.HTML)
        }
    }
    // Secrets come from the environment, see docs/marketplace.md
    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
    }
    pluginVerification {
        // Marketplace rejects plugins that use internal API (ADR-0005)
        failureLevel = listOf(
            VerifyPluginTask.FailureLevel.COMPATIBILITY_PROBLEMS,
            VerifyPluginTask.FailureLevel.INVALID_PLUGIN,
            VerifyPluginTask.FailureLevel.INTERNAL_API_USAGES,
        )
        ides {
            current()
        }
    }
}

tasks.composedJar {
    archiveBaseName = "wikiros"
}

tasks.register("idePath") {
    description = "Prints where the IDE used by runIde is, for dev/run-in-container.sh."
    val path = provider { intellijPlatform.platformPath.toString() }
    doLast { println(path.get()) }
}
