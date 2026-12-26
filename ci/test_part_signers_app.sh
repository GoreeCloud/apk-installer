#!/usr/bin/env bash
# Disposable CI emulator only: runs the app's own check of every part's signer.
# Usage: test_part_signers_app.sh ANDROID_API SPLIT_SETS_DIRECTORY
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted && "$#" == 2 ]] || exit 2
source ci/emulator-only.sh
serial="$(goreecloud_require_disposable_emulator "$1")"
a=(adb -s "$serial")
pkg=com.goreecloud.apkinstaller
for set in complete mixed altered damaged rotated; do "${a[@]}" push "$2/$set.apks" "/data/local/tmp/gc-apk-set-$set.apks" >/dev/null; done
"${a[@]}" install -t app/build/outputs/apk/debug/app-debug.apk
"${a[@]}" install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
result="$(timeout 180 "${a[@]}" shell am instrument -w -r -e disposableEmulator true -e class $pkg.PartSignersDeviceTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r')"
printf '%s\n' "$result"
grep -Fxq 'OK (1 test)' <<<"$result"
