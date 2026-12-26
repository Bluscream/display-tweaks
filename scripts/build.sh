#!/usr/bin/env bash
# Full gate for Display Tweaks, run inside the `build-box` distrobox:
#   unit tests -> Android lint (warnings are errors) -> debug + release APKs -> file size limit.
# Usage: scripts/build.sh [extra gradle args]
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
jdk=/usr/lib/jvm/java-21-openjdk-amd64

if [[ ! -e /run/.containerenv && -z "${CONTAINER_ID:-}" ]]; then
    # build-box-env filters the environment (a bare `distrobox enter` shows every session secret
    # in `ps`) and starts the box through its systemd unit. KEYSTORE_PROPERTIES is the path of the
    # signing config, not a secret, but its name matches the deny list, hence the explicit pass.
    box_env="$(command -v build-box-env)" || {
        echo "build.sh: build-box-env is not on PATH; refusing to run a bare \`distrobox enter\`" >&2
        exit 1
    }
    export BUILD_BOX_ENV_PASS="KEYSTORE_PROPERTIES,${BUILD_BOX_ENV_PASS:-}"
    export BUILD_BOX_ENV_EXTRA="ANDROID_HOME ANDROID_SDK_ROOT GRADLE_OPTS ${BUILD_BOX_ENV_EXTRA:-}"
    exec "$box_env" distrobox enter build-box -- bash -lc "$(printf '%q ' "$root/scripts/build.sh" "$@")"
fi

cd "$root"
export JAVA_HOME="$jdk"
# ~/.gradle/gradle.properties may pin a host JDK; the box's JDK wins for this project.
./gradlew -Dorg.gradle.java.home="$jdk" --console=plain testDebugUnitTest lintDebug assembleDebug assembleRelease "$@"

limit=1000
over=$(find app/src -name '*.kt' -exec wc -l {} + | awk -v l="$limit" '$2 != "total" && $1 > l')
if [[ -n "$over" ]]; then
    echo "files over $limit lines:" >&2
    echo "$over" >&2
    exit 1
fi
echo "gate passed"
