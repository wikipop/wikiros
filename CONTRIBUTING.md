# Contributing

The IntelliJ IDEA project has *Run Plugin*, *Run Tests* and *Verify Plugin* configurations. The same from a terminal:

```bash
./gradlew runIde         # a separate CLion with the plugin
./gradlew check          # tests
./gradlew buildPlugin    # src/plugin/build/distributions/wikiros-<version>.zip
./gradlew verifyPlugin   # compatibility with the IDE and use of internal API
```

Gradle downloads JDK 25 if it does not find one.

CI runs `buildPlugin`, `check` and `verifyPlugin` for every pull request and push to `main`. The built zip is attached to
the run. The test on a real workspace needs a ROS image, so it runs only locally.

## Trying it on a real workspace

`runIde` is useful only on a machine with ROS. Without it, run CLion in a container. The script works on an export of
the given Git ref and only reads the repository.

```bash
./dev/run-in-container.sh <repository> <ref> <image with ROS Noetic and catkin_tools>
```

The same without a window, as a test. It creates a workspace, loads all packages, builds and starts
a node, and runs and debugs the tests.

```bash
./dev/test-in-container.sh <repository> <ref> <image with ROS Noetic and catkin_tools>
```

## Structure

All code is in `src`, one directory for each Gradle module.

| Where | What | Depends on |
|---|---|---|
| `core` | Project model, CMake File API, the `RosWorkspace` interface | nothing |
| `ros1` | catkin_tools and the catkin environment | `core` |
| `plugin`, package `process` | Running commands, the Build window | `core` |
| `plugin`, package `project` | The workspace of a project, the model for the C++ engine | `process`, `ros1` |
| `plugin`, package `build` | *Build*, *Build Project* and the package actions | `project` |
| `plugin`, package `run` | Nodes and tests: configurations, running, debugging | `build`, `project`, `process` |

Dependencies go only upwards in this table. `project` announces a loaded workspace through `WorkspaceListener`.

## Rules

- `core` and `ros1` do not depend on the IDE, so they are tested without starting it.
- The build tool is the only source of flags and targets. The plugin does not compute them.
- The plugin does not write to the repository and does not change an existing catkin profile.
- Use only public CLion API, and nothing marked `@Internal`. `verifyPlugin` has to pass. It does not check the visibility
  of CLion modules, so see [ADR-0005](docs/adr/0005-platform-and-api.md) for the allowed ones.
- Scripts and processes of a project run only after the user trusts it.

The reasons are in the [requirements](docs/requirements.md) and the [architecture decisions](docs/adr).

## Documentation

User-facing text lives in three places. Change them together:

- `README.md` and `docs/usage.md` for the repository,
- `<description>` in `plugin.xml` for Marketplace,
- `CHANGELOG.md`, from which the build takes the Marketplace change notes.
