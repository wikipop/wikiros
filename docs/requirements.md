# Requirements

The numeric thresholds in the NFRs are proposals unless a measurement is given. Reference repository: a real project on ROS Noetic (25 catkin packages, no CMake file in the root directory).

## Problem

`catkin build` treats every package as a separate CMake project, and CLion supports one project per window. In the reference repository:

- the root directory has no `CMakeLists.txt`, so CLion has nothing to load;
- opening a single package ends with a configuration error, e.g. `slam`: `find_package` does not find `interfaces`.

Today's workaround is a hand-written `CMakeLists.txt` and `CMakePresets.json` in the repository. Every project has to copy them, and the team has to accept them.

## Scope of version 1.0

| ID | Requirement |
|---|---|
| F1 | Detect the catkin workspace and its packages when a repository is opened, and if there is no workspace, create one at the user's request |
| F2 | Load all packages in one window, with the targets and flags given by `catkin build` |
| F3 | Set the ROS environment for building and running |
| F4 | Build a package or the whole workspace through `catkin build`, also with CLion's ordinary *Build*, with clickable errors |
| F5 | Run and debug a C++ node without creating a configuration by hand |
| F6 | Refresh the model after a `CMakeLists.txt` or `package.xml` changes |
| F7 | Run and debug gtest tests, also one at a time, and see the results in a tree |

**Out of scope:** `roslaunch` and `roscore`, `catkin_make`, an editor for `.msg` and launch files, topics and parameters, ROS 2, Python nodes, remote SSH and Docker toolchains.

## NFR

| ID | Quality | Requirement | How to check |
|---|---|---|---|
| N1 | Non-invasiveness | 0 files created or changed in the repository (apart from `.idea/`) | `git status` after a full cycle: open, build, run |
| N2 | Fidelity | Files, definitions, include directories and flags come straight from the configuration of `catkin build`; the plugin does not compute them | comparison of the model with `compile_commands.json` |
| N3 | Resilience | An error in one package does not block loading of the others | test with a deliberately broken package |
| N4 | Performance | Full load ≤ 15 s, refresh of one package ≤ 3 s (25 packages, 12 threads) | measured without the plugin: configuration 4–7 s + message headers 3 s |
| N5 | Responsiveness | No file or process operations on the UI thread | code review, Plugin DevKit inspections |
| N6 | Coexistence | The same build in the IDE and the terminal. The plugin does not change an existing catkin_tools profile, and in `build/` it only adds empty CMake query files | `catkin config` and the list of files before and after; `catkin build` in the terminal after loading does not rebuild everything |
| N7 | Compatibility | CLion 2026.3 and newer, Nova engine; 0 uses of `@Internal` API | `./gradlew verifyPlugin` in CI |
| N8 | Diagnostics | Every failure (no ROS, CMake error, bad package) gives a message with the cause and the next step | tests with a broken environment and workspace |
| N9 | Security | In a project not marked as trusted, the plugin runs no scripts or processes | test on a project in *Safe Mode* |
| N10 | Extensibility | Adding ROS 2 does not require changes in the ROS 1 logic | review when the `ros2` module is added |
| N11 | Testability | Building the model and detecting packages can be tested without starting the IDE | unit tests of the `core` and `ros1` modules |

## ASR

The requirements that determine the architecture. Changing any of them means going back to the given ADR.

| ID | Requirement | Source | What it forces | ADR |
|---|---|---|---|---|
| A1 | Works on a repository without changing it | N1, F2 | The project model cannot depend on a CMake file in the repository | [0001](adr/0001-native-catkin.md) |
| A2 | Code analysis consistent with `catkin build` | N2 | The build tool itself provides the model, not an emulation | [0001](adr/0001-native-catkin.md) |
| A3 | Navigation, build and debugging across packages | F2, F4, F5 | A build system of its own in CLion, with targets; a compilation database alone is not enough | [0001](adr/0001-native-catkin.md) |
| A4 | The IDE and the terminal see the same build | N6, F4 | Shared catkin_tools profile and directories | [0002](adr/0002-one-build.md) |
| A5 | The plugin does not break the user's configuration | N6 | An existing catkin_tools profile is read-only | [0002](adr/0002-one-build.md) |
| A6 | A node finds its package without manual configuration | F3, F5 | The plugin loads `setup.bash` itself | [0003](adr/0003-ros-environment.md) |
| A7 | Work in a dev container | F1–F6, host without ROS | The plugin runs where the IDE backend and ROS are | [0003](adr/0003-ros-environment.md) |
| A8 | ROS 2 without reworking ROS 1 | N10 | The ROS version and the build tool are two separate axes | [0004](adr/0004-ros1-ros2-boundary.md) |
| A9 | Survive CLion updates | N7 | No dependency on the C++ code model or on internal API | [0005](adr/0005-platform-and-api.md) |

## Constraints

- CLion supports one CMake project per window ([CPP-1537](https://youtrack.jetbrains.com/issue/CPP-1537)).
- The Nova engine does not give plugins access to symbols or the C++ code tree.
- The model requires catkin_tools and CMake ≥ 3.14 in the ROS environment.
- ROS 1 has been EOL since 2025-05-31, so nobody will fix bugs in catkin on the ROS side.

## Success criterion

A clean clone, a dev container, CLion with the plugin: after the repository is opened, all packages load, *Go to Definition* goes from `slam` to `interfaces`, a breakpoint in a node stops, and `git status` is empty.
