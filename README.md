<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="src/plugin/src/main/resources/META-INF/pluginIcon_dark.svg">
  <img src="src/plugin/src/main/resources/META-INF/pluginIcon.svg" alt="wikiros" width="96" height="96">
</picture>

# wikiros

Native catkin (ROS 1) workspaces in CLion. Open the repository, and every package loads, builds, runs and debugs
through `catkin build`. No top-level `CMakeLists.txt`, no changes in your repository.

[![JetBrains Marketplace](https://img.shields.io/jetbrains/plugin/v/37451?label=JetBrains%20Marketplace&color=0E3B34)](https://plugins.jetbrains.com/plugin/37451-wikiros)
[![CI](https://github.com/wikipop/wikiros/actions/workflows/ci.yaml/badge.svg)](https://github.com/wikipop/wikiros/actions/workflows/ci.yaml)
[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-0E3B34.svg)](LICENSE)
![CLion 2026.3+](https://img.shields.io/badge/CLion-2026.3%2B-0E3B34.svg)
![Engine: Nova](https://img.shields.io/badge/engine-Nova-0E3B34.svg)
![ROS 1: catkin_tools](https://img.shields.io/badge/ROS%201-catkin__tools-0E3B34.svg)

</div>

## Why it exists

`catkin build` treats every package as a separate CMake project. CLion opens
[one CMake project per window](https://youtrack.jetbrains.com/issue/CPP-1537). So when you open a catkin repository:

- CLion has nothing to load, because the root has no `CMakeLists.txt`.
- If you open a single package instead, `find_package` does not find the other packages of the workspace.

The usual workaround is a hand-written `CMakeLists.txt` in the root. Every project has to copy it, every team has to
accept it, and it is a second build that can drift from the one in the terminal.

Earlier ROS plugins for CLion do not help any more. They stopped working after IDE updates, and CLion now has a new
C++ engine, Nova.

We work on a ROS 1 workspace with 25 packages and wanted to open it like any other project. So we taught CLion catkin.

## What it is

wikiros adds catkin to CLion as a build system of its own, next to CMake. It does not imitate catkin. It asks
`catkin build` for the project model and hands the answer to CLion.

| | Top-level `CMakeLists.txt` | wikiros |
|---|---|---|
| Files added to the repository | Yes, in every project | None, apart from CLion's own `.idea/` |
| Compiler flags | From a merged project | From each package, as `catkin build` configures it |
| Build in the IDE and in the terminal | Two separate builds | One build, shared |
| One broken package | Stops the whole project | The other packages still load |
| ROS environment | Start CLion from a sourced terminal | The plugin sources `setup.bash` |

## Features

- **Loading.** All packages load in one window and message headers are generated. Navigation works between packages.
- **Workspace setup.** If a fresh clone has no workspace, the plugin offers to create one and suggests where.
- **Build.** *Build* builds the package of the selected node and *Build Project* builds the workspace. Errors in the
  Build window are clickable.
- **Run and debug.** Every C++ node gets a *ROS Node* configuration. The plugin builds the package and sets the
  ROS environment before each start.
- **Tests.** Google Test programs get a tree of results and icons next to each `TEST(...)`. Other tests run through
  `catkin test`.
- **Reload.** The plugin offers a reload when a `CMakeLists.txt` or `package.xml` changes.

Details, suggested workspace locations and troubleshooting are in **[docs/usage.md](docs/usage.md)**.

## Requirements

- CLion 2026.3 or newer.
- ROS 1 with [catkin_tools](https://catkin-tools.readthedocs.io/) and CMake 3.14 or newer. ROS Noetic is the tested distribution.
- ROS on the same machine as CLion. With a dev container, install the plugin on the backend, inside the container.

## Getting started

1. In CLion open *Settings | Plugins | Marketplace*, search for **wikiros** and install it. You can also install it from
   [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/37451-wikiros).
2. Open your catkin repository or the whole workspace, and trust the project. You do not have to source anything first.
3. If the plugin says that the packages need a workspace, choose *Set up workspace…* and confirm the directory.
4. Wait for *Load catkin workspace* to finish. Select a node in the list of run configurations and press *Run* or *Debug*.

Without access to Marketplace, download the zip from [Releases](https://github.com/wikipop/wikiros/releases) and choose
*Settings | Plugins | ⚙ | Install Plugin from Disk…*. To build it yourself, see [CONTRIBUTING.md](CONTRIBUTING.md).

## CLion Nova

wikiros works with Nova, the only C++ engine built into CLion since 2026.2. It gives Nova the files, flags and targets
of each package, and Nova does the code analysis. The plugin uses no API of the old Classic engine and no API that
JetBrains marks as internal. The Plugin Verifier checks this.

Nova does not let plugins read C++ symbols. Features that need them, such as completion of topic names, are therefore
out of scope.

## How it works

```mermaid
flowchart LR
    R[Your repository<br>read only] --> C[catkin build<br>configure only]
    C -->|CMake File API| M[Project model<br>packages, targets, flags]
    M --> N[CLion Nova<br>code analysis]
    M --> X[Run, debug, tests]
    X -->|catkin build| B[build / devel / logs<br>shared with the terminal]
```

1. The plugin finds the workspace, lists its packages and puts an empty CMake File API query in each build directory.
2. catkin_tools configures the packages without compiling them. CMake answers with targets, sources and flags.
3. The plugin passes the answers to CLion. It never computes flags on its own and never edits an existing catkin profile.

On our 25-package workspace, all packages were loaded within 14 seconds of starting CLion 2026.3.1 in a container with
ROS Noetic. The flags matched `compile_commands.json` for all 295 compile commands.

## ROS 2

ROS 2 is not supported yet. The architecture is prepared for it, so it should be a small addition and not a rewrite:

| Module | What it holds | ROS 2 |
|---|---|---|
| `core` | Project model, CMake File API reader, workspace interface | Reused |
| `ros1` | catkin_tools and the catkin environment | Untouched |
| `plugin` | CLion integration: model, build, run, debug, tests | Reused, plus detection of ROS 2 workspaces |
| `ros2` | `colcon` and the ament environment | New module |

`colcon` also keeps a separate CMake build for each package, so the same reader should work. We have not tested that yet.

## Limitations

- `roslaunch`, `roscore` and `catkin clean` still belong in the terminal.
- Workspaces built with `catkin_make` are not supported.
- Only C++ programs get run configurations. Python nodes do not.
- Docker and SSH toolchains are not supported. CLion has to run where ROS is.
- The debugger needs debug symbols. The plugin does not warn you yet when the profile builds without them.

## Documentation

- [Usage and troubleshooting](docs/usage.md)
- [Contributing](CONTRIBUTING.md)
- [Changelog](CHANGELOG.md)
- [Marketplace listing](docs/marketplace.md)
- [Requirements](docs/requirements.md) and [architecture decisions](docs/adr)

## License

[Apache License 2.0](LICENSE)

---

<a href="https://zerya.dev">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/zerya-logo-dark.svg">
    <img src="assets/zerya-logo-light.svg" alt="Zerya" height="32">
  </picture>
</a>

Made by wikipop at [Zerya](https://zerya.dev). wikiros is not affiliated with Open Robotics or JetBrains. ROS is a
trademark of Open Robotics. CLion is a trademark of JetBrains.
