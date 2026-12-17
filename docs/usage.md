# Using wikiros

## Open a project

Open the repository or the whole workspace. The plugin looks for a `.catkin_tools` directory in the opened directory and
above it. When it finds one, it configures all packages and generates their message headers.

Loading runs scripts of the workspace, so it waits until you trust the project.

## Set up a workspace

A fresh clone is not a workspace yet. The plugin then shows *Catkin packages need a workspace* with *Set up workspace…*.
The same command is in *Tools | Catkin | Set Up Catkin Workspace…*. The sources stay where they are.

| What you opened | Suggested workspace |
|---|---|
| `robot_ws/src/repo` | `robot_ws` |
| A repository with packages only in `src/` | The repository itself |
| A plain clone, `repo` | `repo_ws` next to it |

The new workspace uses the `RelWithDebInfo` build type, so the debugger has symbols. In the terminal it is an ordinary
catkin_tools workspace.

If the workspace is the repository itself, `build`, `devel`, `logs` and `.catkin_tools` appear in it. Add them to
`.gitignore`, as with any catkin workspace, or choose another directory.

## Build

| Command | What it builds |
|---|---|
| *Build* (the hammer, Ctrl+F9) | The package of the selected run configuration, with its dependencies |
| *Build Project* | The whole workspace |
| *Build Catkin Package* in the context menu of a file or directory | The package it belongs to |
| *Tools \| Catkin \| Build Catkin Workspace* | The whole workspace |

All of them run `catkin build` with the active profile. The terminal sees the same results. To use another profile, run
`catkin profile set <name>` and then *Reload Catkin Workspace*.

## Run and debug nodes

Every C++ program of the workspace, apart from tests, gets a *ROS Node* configuration. If a package has several, they share a folder with
its name. You can also run a node from the context menu of its package.

- Before each start the plugin builds the package and sources `devel/setup.bash`.
- *Arguments* accepts ROS remappings and parameters, for example `_rate:=10 chatter:=/talk`.
- Variables from *Environment* override those of the workspace.
- A configuration you delete does not come back. A configuration you edit is left alone.

Nodes need a running master. Start `roscore` in a terminal first.

## Test

- Every Google Test program gets a *Google Test* configuration with a tree of results. The icon next to a `TEST(...)`
  runs or debugs that test alone.
- *Test Catkin Package* and *Test Catkin Workspace* run all tests with `catkin test`, including rostest.

## Reload

The plugin offers a reload after a `CMakeLists.txt` or `package.xml` changes. You can also use
*Tools | Catkin | Reload Catkin Workspace*.

## What the plugin writes

- In the repository: nothing, apart from CLion's `.idea/`. The exception is a workspace you create in the repository itself.
- In `build/`: empty CMake File API query files, next to what `catkin build` itself writes.
- In an existing catkin profile: nothing.

## Troubleshooting

| Message or symptom | What to do |
|---|---|
| *ROS 1 is not installed in /opt/ros* | CLion has to run where ROS is. With a dev container, install the plugin on the backend. |
| *There are several ROS 1 distributions* | In the workspace directory, choose one with `catkin config --extend /opt/ros/<name>`, then reload. |
| *Some packages were not loaded* | The other packages work. The reason is in the Build window, on the *Sync* tab. |
| *There are no catkin packages* | Check the source space of the active profile with `catkin config`. |
| *devel/setup.bash does not exist* | Build the workspace once. |
| Nothing loads and there is no message | Check that the project is trusted and that the packages are at most three directories deep. |
| Breakpoints do not stop or variables are missing | The profile probably builds without debug symbols. Set `RelWithDebInfo` or `Debug` with `catkin config --cmake-args -DCMAKE_BUILD_TYPE=RelWithDebInfo`. This replaces the existing CMake arguments of the profile. |
| The workspace was built with `catkin_make` | It is not supported. Create a separate workspace for catkin_tools. |
