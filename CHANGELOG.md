# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).
The section of the current version is also the *What's New* text on JetBrains Marketplace.

## [Unreleased]

## [1.0.0]

The first version. It supports ROS 1 workspaces built with catkin_tools.

### Added

- Loading of all catkin packages in one window, with the targets and flags of `catkin build`.
- Setup of a catkin workspace for a fresh clone.
- *Build* and *Build Project* through `catkin build`, with clickable errors.
- Run and debug configurations for every C++ node, with the ROS environment set by the plugin.
- Google Test configurations with a tree of results, and all other tests through `catkin test`.
- An offer to reload the workspace when a `CMakeLists.txt` or `package.xml` changes.
