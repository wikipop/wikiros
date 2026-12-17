# ADR-0005: CLion 2026.3+, public API only

- **Status:** accepted
- **Date:** 2026-12-17
- **Requirements:** A9

## Context

Earlier ROS plugins for CLion stopped working after IDE updates. Since 2026.2 the only bundled C++ engine is Nova, which [does not give plugins access to symbols or the code tree](https://plugins.jetbrains.com/docs/intellij/clion.html). Marketplace [does not publish plugins that use `@Internal` API](https://www.jetbrains.com/help/inspectopedia/JetBrainsInternalApiUsage.html).

## Decision

1. The minimum version is 2026.3 (`sinceBuild = 263`), without an upper limit. This is the version on which we checked the API.
2. We do not use the API of the Classic engine or anything marked `@Internal`. `verifyPlugin` enforces this.
3. We do not build features that require understanding C++ code, e.g. completion of topic names.
4. Code that depends on CLion stays in one module, behind the interfaces from `core`.
5. All plugin code is written in Kotlin, including tests and Gradle scripts. We do not add Java.

The absence of `@Internal` on a class is not enough. Since 2026.x CLion is split into modules with their own visibility (`visibility` in the descriptor), and `verifyPlugin` does not check it. We use only public modules:

| Need | API | Module |
|---|---|---|
| Model for the C++ engine | `OCWorkspace`, `CompilerInfoCache` | `intellij.cidr.projectModel` |
| Project status in the editor | `WidgetStatusProvider`, `EditorNotificationWarningProvider` | `intellij.clion.projectStatus` |
| Running | `CidrLauncher`, `CidrRunProfile` | `intellij.cidr.runner` |
| Debugging | `CidrLocalDebugProcess`, `CLionGDBDriverConfiguration` | `intellij.cidr.debugger.core`, `intellij.clion.execution` |
| Build window | `BuildProgress` | platform |

Do not use: `ExternalWorkspace`, `ExternalModule` (internal module), `CPPEnvironmentCustomizer` (`@Internal`).

`BuildProgress` and `commitAndContribute` are marked `@Experimental`, so they may change in later releases. They have no stable equivalents.

## Consequences

- Users of older versions will not be able to install the plugin. Going down to 2026.2 is possible but requires a separate check of the API.
- The CLion API has sparse documentation and no stability guarantee. For this reason the Bazel plugin maintains separate compatibility code for 2026.2 and 2026.3. Every new CLion release has to be checked with `verifyPlugin`.
- No upper version limit means that the plugin will also install in a future, unchecked release.

## Open questions

- **Name.** "ROS" is a trademark of Open Robotics, and "wikiros" resembles ROS Wiki. This does not matter for use within the team; it has to be checked before Marketplace.
- **The plugin ID** (`io.github.wikipop.wikiros`) cannot be changed after publication.
