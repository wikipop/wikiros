#!/usr/bin/env bash
# Runs RealRepositoryTest where ROS is: in a throwaway container, on an export of the given ref. The repository is only read.
#
# Usage: test-in-container.sh REPO REF IMAGE
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
repo=$1 ref=$2 image=$3
name=$(basename "$repo")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

mkdir -p "$work/code/$name" "$work/home" "$work/project"
git -C "$repo" archive "$ref" | tar x -C "$work/code/$name"
# A copy: classes compiled in the container must not mix with those of the host
git -C "$root" ls-files -co --exclude-standard -z | tar c -C "$root" --null -T - | tar x -C "$work/project"
"$root/gradlew" -p "$root" -q testClasses
jdk=$("$root/gradlew" -p "$root" -q idePath)/jbr

# Gradle processes negotiate locks of the shared cache over the loopback interface
docker run --rm --init --network host --entrypoint "" --user "$(id -u):$(id -g)" --shm-size 1g -w "$work/project" \
    -v "$work:$work" -v "$HOME/.gradle:$HOME/.gradle" \
    -e HOME="$work/home" -e GRADLE_USER_HOME="$HOME/.gradle" -e JAVA_HOME="$jdk" -e CCACHE_DIR="$work/ccache" \
    -e WIKIROS_TEST_REPOSITORY="$work/code/$name" "$image" \
    ./gradlew --no-daemon --project-cache-dir "$work/cache" :plugin:test --tests '*RealRepositoryTest' -i 2>&1 | tee "$work/log" | grep -E '^ *(Loaded|Built|Started|Packages|Tests) |RealRepositoryTest >|^e: |BUILD|AssertionError|Exception:' || true
echo "Files created or changed in the repository, besides .idea: $(find "$work/code/$name" -newer "$work/project" -type f -not -path '*/.idea/*' | wc -l)"
[[ -n ${KEEP_LOG:-} ]] && cp "$work/log" "$KEEP_LOG"
grep -q 'BUILD SUCCESSFUL' "$work/log"
