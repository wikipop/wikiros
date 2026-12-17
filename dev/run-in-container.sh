#!/usr/bin/env bash
# Starts CLion with the plugin where ROS is: in a throwaway container, on an export of the given ref.
# The repository is only read. The export and CLion's settings stay in .intellijPlatform/container until --fresh.
#
# Usage: run-in-container.sh [--fresh] REPO REF IMAGE [CLION ARGUMENT...]
#   e.g. run-in-container.sh ~/robot main <image with ROS Noetic and catkin_tools>
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
state=$root/.intellijPlatform/container
[[ $1 == --fresh ]] && { rm -rf "$state"; shift; }
repo=$1 ref=$2 image=$3
shift 3
name=$(basename "$repo")

"$root/gradlew" -p "$root" -q prepareSandbox
ide=$("$root/gradlew" -p "$root" -q idePath)
plugins=$(echo "$root"/.intellijPlatform/sandbox/plugin/*/plugins)

in_container() {
    docker run --rm --init ${DOCKER_OPTIONS:-} --entrypoint "" --user "$(id -u):$(id -g)" --cap-add SYS_PTRACE --shm-size 1g \
        -v "$state/ws:/ws" -v "$state/home:/home/wikiros" -v "$plugins:/plugins:ro" -v "$ide:/ide:ro" -v /tmp/.X11-unix:/tmp/.X11-unix \
        -e HOME=/home/wikiros -e CCACHE_DIR=/home/wikiros/.ccache -e DISPLAY -e CLION_VM_OPTIONS=/home/wikiros/vmoptions "$image" "$@"
}

if [[ ! -d $state/ws/src/$name ]]; then
    mkdir -p "$state/ws/src/$name" "$state/home"
    git -C "$repo" archive "$ref" | tar x -C "$state/ws/src/$name"
    # A repository of its own, so that `git status` shows what the plugin has touched
    git -C "$state/ws/src/$name" init -q
    git -C "$state/ws/src/$name" add -A 2>/dev/null
    git -C "$state/ws/src/$name" -c user.name=wikiros -c user.email=wikiros@localhost commit -qm "$ref"
    # -fcommon: some C libraries rely on the pre-GCC 10 default
    in_container bash -lc 'cd /ws && catkin config --init --extend "$(ls -d /opt/ros/*)" --cmake-args -DCMAKE_BUILD_TYPE=RelWithDebInfo -DCMAKE_C_FLAGS=-fcommon' >/dev/null
fi

cat > "$state/home/vmoptions" <<OPTIONS
-Xmx4g
-Duser.home=/home/wikiros
-Didea.plugins.path=/plugins
-Didea.trust.all.projects=${TRUST:-true}
-Djb.consents.confirmation.enabled=false
-Djb.privacy.policy.text=<!--999.999-->
-Didea.initially.ask.config=never
-Dide.newUsersOnboarding=false
${VM_OPTIONS:-}
OPTIONS
# The process id in a lock left by a killed container matches the new CLion, which then refuses to start
[[ -n $(docker ps -q --filter "volume=$state/ws") ]] && { echo "CLion is already running in a container" >&2; exit 1; }
rm -f "$state"/home/.config/JetBrains/*/.lock "$state"/home/.cache/JetBrains/*/.port

xhost +si:localuser:"$(id -un)" >/dev/null 2>&1 || true

# Without the variables of setup.bash, as when CLion is started from Toolbox: finding ROS is the job of the plugin
in_container env -u ROS_DISTRO -u ROS_ROOT -u ROS_PACKAGE_PATH -u ROS_ETC_DIR -u ROS_MASTER_URI -u ROS_VERSION -u ROS_PYTHON_VERSION \
    -u CMAKE_PREFIX_PATH -u LD_LIBRARY_PATH -u PKG_CONFIG_PATH -u PYTHONPATH PATH=/usr/local/bin:/usr/bin:/bin \
    bash /ide/bin/clion.sh "${PROJECT:-/ws/src/$name}" "$@"
