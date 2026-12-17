# ADR-0004: The boundary between ROS 1 and ROS 2

- **Status:** accepted
- **Date:** 2026-12-17
- **Requirements:** A8

## Context

ROS 1 first, ROS 2 later. The ROS version and the build tool do not go in pairs: `colcon` also builds catkin packages, and ROS 1 has at least `catkin build` and `catkin_make`.

## Options considered

1. **Two separate plugins.** Simple, but they duplicate the integration with CLion.
2. **One plugin, `if (ros2)` conditions in the code.** The fastest at the start, the most expensive later.
3. **One plugin, differences behind interfaces.**

## Decision

Option 3. CLion always gets the same model (packages → targets → files with flags), and where it comes from depends on two independent axes:

- **ROS distribution:** the environment and finding programs;
- **build tool:** the list of packages, configuration, build, error format.

The modules are next to each other in `src/`:

| Module | Contents | Depends on |
|---|---|---|
| `core` | project model, reading of the CMake File API, interfaces of both axes | nothing from the IDE |
| `ros1` | `catkin build`, the catkin environment | `core` |
| `plugin` | writing to `OCWorkspace`, build, running, UI | `core`, `ros1` |
| `ros2` (later) | `colcon`, the ament environment | `core` |

`colcon` also keeps a separate CMake build per package, so reading the File API should be shared. **We have not checked this**; a measurement like the one for ADR-0001 is needed before the `ros2` module.

Inside the plugin, packages depend on each other in one direction only:

| Package | Contents | Depends on |
|---|---|---|
| `process` | running commands, the Build window | `core` |
| `project` | the workspace of the project, the model for the C++ engine, loading; the only place that chooses `ros1` | `process` |
| `build` | *Build*, *Build Project*, package actions | `project` |
| `run` | nodes and tests: configurations, running, debugging | `build`, `project`, `process` |

`project` does not know the others: it announces a new model through `WorkspaceListener`.

Modules are created together with the first code that goes into them. We design the interfaces for the needs of ROS 1, without methods "just in case".

## Consequences

- We test `core` and `ros1` without starting the IDE, on recorded File API replies.
- An interface with one implementation is guesswork. It will probably change when `ros2` is added, and that is fine.
- Python packages in ROS 2 (`ament_python`) have no CMake, so they will not be part of the C++ model.
