#!/usr/bin/env bash
# Installs the release APK and opens it. Usage: scripts/deploy.sh <adb serial> [--no-start]
# Copies the APK first: `adb install` streams it, which hangs on the owner's phone.
set -euo pipefail
serial="${1:?usage: deploy.sh <adb serial> [--no-start]}"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
app=io.github.bluscream.displaytweaks
remote=/data/local/tmp/displaytweaks.apk
timeout 30 adb -s "$serial" push "$root/app/build/outputs/apk/release/app-release.apk" "$remote"
timeout 60 adb -s "$serial" shell "pm install --user 0 -r $remote; result=\$?; rm -f $remote; exit \$result"
[[ "${2:-}" == --no-start ]] && exit 0
timeout 20 adb -s "$serial" shell "am start -W -n $app/.ui.MainActivity" | grep -E 'Status|Error'
