# ADR-0003: The plugin sets the ROS environment

- **Status:** accepted
- **Date:** 2026-12-17
- **Requirements:** A6, A7

## Context

`catkin build` and the nodes need variables from `setup.bash`. The official tutorial says to start CLion from a prepared terminal, which does not work when it is started from Toolbox.

## Options considered

1. **IDE started from a terminal.** No code, but easy to forget and hard to diagnose.
2. **Environment file in the toolchain settings.** Manual configuration on every machine.
3. **The plugin loads `setup.bash` itself and passes the variables on.**

## Decision

Option 3. The plugin runs the right script in a separate shell and captures the resulting variables:

| Purpose | Script |
|---|---|
| configuration and `catkin build` | `setup.bash` of the distribution the workspace extends |
| running and debugging a node | `devel/setup.bash` of the workspace |

The distribution comes from the profile (`catkin config --extend`). When the profile does not give one, the plugin uses the only one installed in `/opt/ros`, and with several it asks for a choice. There is no separate setting in the IDE. Variables entered in the run configuration take precedence.

`devel/setup.bash` comes from catkin_tools, so `ROS_PACKAGE_PATH` is correct without fixes (checked: `rospack find slam` returns a directory in the repository).

**Supported working environment:** the CLion backend runs on the same machine as ROS, that is natively or in a dev container. Docker and SSH toolchains are not part of the first version.

## Consequences

- `setup.bash` is arbitrary code, so it may run only in a trusted project (N9).
- The plugin loads the script for every command and every start of a node, so there is nothing to refresh. This costs a fraction of a second.
- In a dev container the plugin has to be installed on the backend side.
- A host without ROS cannot build the project. The test on a real repository runs in a container (`dev/test-in-container.sh`).
