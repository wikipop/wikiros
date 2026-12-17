# ADR-0001: catkin as a native build system in CLion

- **Status:** accepted
- **Date:** 2026-12-17
- **Requirements:** A1, A2, A3

## Context

CLion needs a project model: files, compiler flags, targets and programs to run. For CMake it gets the model itself; for catkin there is nobody to provide it. `catkin build` creates a separate CMake project per package, and CLion loads one per window.

Plugins in CLion solve this in three ways (checked in CLion 2026.3 and in the plugins' code):

| Pattern | Examples | How it works |
|---|---|---|
| Layer over a CMake project | West (Zephyr), the former ROS plugin | CLion still sees an ordinary CMake project, the plugin adds the environment and commands |
| **Own build system** | Meson, Makefile, PlatformIO, Bazel | The plugin asks the tool for the model and passes it to CLion |
| Compilation database only | xmake | The plugin generates `compile_commands.json`, CLion opens it |

An own build system can be connected in two ways. The bundled plugins (Meson, Makefile) use the `ExternalWorkspace` layer. The Bazel plugin, the only large one outside that group, writes the model directly to `OCWorkspace`.

## Options considered

| Option | No changes in the repository | Targets and debugging | Notes |
|---|---|---|---|
| A. Hand-written `CMakeLists.txt` in the repository (today's workaround) | no | yes | has to be duplicated in every project |
| B. Top-level CMake file generated outside the repository | yes | yes | tested and works, but it is an emulation: a second build, a different directory layout, manual fixes of dependencies and `ROS_PACKAGE_PATH` |
| C. Merged `compile_commands.json` | yes | no | navigation works, running has to be set up by hand |
| **D. catkin as a build system of its own** | **yes** | **yes** | the most code on the CLion side |

## Decision

Option D, connected the way the Bazel plugin is. catkin_tools remains the only tool that configures and builds. The plugin:

1. recognises the catkin workspace and the list of packages (`catkin list`);
2. asks for the model: puts an empty CMake File API query file in `build/<package>/.cmake/api/v1/query/`;
3. runs the configuration alone: `catkin build --make-args cmake_check_build_system` (with `--force-cmake` only when some package lacks a model);
4. reads the replies and assembles the model from them: package → targets → files with flags;
5. writes the model to `OCWorkspace`, one configuration per target;
6. builds with `catkin build <package>`.

`ExternalWorkspace` is ruled out, because in CLion 2026.3 it belongs to the `intellij.clion.externalSystem` module, marked `visibility="internal"`. `OCWorkspace` is in a public module.

The model comes from the File API and not from `compile_commands.json`, because it also contains targets and program paths and does not require a change in the user's configuration.

## Evidence

Measured on the reference repository, before the plugin was written:

| | Result |
|---|---|
| Configuration alone, fresh workspace | 7 s, without compiling the project |
| Model | 25 of 25 packages, 33 programs, 7 libraries, 203 compiled files |
| Message headers alone | 3 s; `slam` then sees `interfaces/Cones.h` |
| Configuration of a workspace built earlier in the terminal | 4 s |
| The next `catkin build` after it | 3 s, 4 files recompiled |
| Files changed in the repository | 0 |

## Consequences

- There is no common project, so the problems of option B disappear: colliding target names, missing dependencies on headers and a wrong `ROS_PACKAGE_PATH`.
- An error in one package does not block the others (with `--continue-on-failure`).
- After a change in one `CMakeLists.txt`, it is enough to reconfigure one package.
- Message headers appear only during a build. The plugin generates them after the first load, otherwise every `#include` of them is marked red.
- We do not get for free what CLion does for CMake projects: the list of targets, run configurations, test integration. We do all three ourselves; tests through `testBuildSystemSupport`, which Meson and Makefile also use.
- CMake from the ROS environment is used, not the one from CLion. CMake ≥ 3.14 is required (Noetic has 3.16).
- The query files disappear after `catkin clean`; the plugin adds them again on every load.

## Verified in CLion

CLion 2026.3.1 with the plugin, in a container with ROS Noetic, on the reference repository:

| | Result |
|---|---|
| Loading a fresh workspace | 25 of 25 packages, within 14 s of starting CLion |
| Flags in the model | 295 commands identical to `compile_commands.json`, including the order of include directories |
| *Go to Definition* | from `slam` to `Cones.h` and `SlamReset.h` in `interfaces` |
| Debugging | a breakpoint in the node's source file stops the node |
| Broken `CMakeLists.txt` in one package | the others load, the plugin names the broken one |
| Changes in the repository | none |
