# ADR-0002: One build, shared by the IDE and the terminal

- **Status:** accepted
- **Date:** 2026-12-17
- **Requirements:** A4, A5

## Context

In ADR-0001 only catkin_tools builds. The IDE can use the same directories as the terminal or its own.

## Options considered

1. **Shared build:** the IDE uses the active catkin_tools profile and its `build/`, `devel/`, `logs/`.
2. **Separate `wikiros` profile** with its own directories: full isolation, but double compilation and two different `devel/setup.bash` files.

## Decision

Option 1. What you build in the IDE is ready in the terminal, and the other way round. Another profile, e.g. a separate one for debugging, is chosen as usual: `catkin profile set`.

The plugin does not change the configuration of an existing profile. The only thing it adds in `build/` is empty CMake File API query files.

### When there is no workspace yet

A fresh clone is not a workspace. The plugin creates one only at the user's request, in a directory chosen by the user:

- `catkin config --init` with the `RelWithDebInfo` type, so that the debugger has symbols;
- `--source-space` points to the real source directory. Rejected: a `src/repo` symlink in the workspace, because paths in the model and in the debug symbols would go through the link and not to the files opened in the IDE;
- the plugin remembers the location of the workspace in `.idea/workspace.xml`, because a directory next to the repository cannot be found just by walking up the directories.

In the terminal it is an ordinary workspace: `catkin build` and `devel/setup.bash` work as always.

## Consequences

- One build also means one configuration. If the profile has no debug symbols (e.g. `Release`), the debugger will show little. The plugin should warn about this and suggest a change, not make it silently.
- A workspace built earlier with `catkin_make` is not usable by catkin_tools. The plugin should recognise this and say so. Support for `catkin_make` can be added later as a second tool (ADR-0004).
- A workspace without catkin_tools is not supported in the first version.

## To be checked

What happens when the IDE and the terminal run `catkin build` at the same time. Until this is checked, the plugin does not start a build on its own, apart from the first load.
