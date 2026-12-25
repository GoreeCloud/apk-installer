#!/usr/bin/env bash
# Proves the release version starts and reads an app file. Only on disposable CI emulators.
# The signature is made here with a key that is thrown away, so this copy can never update a real install.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]] || {
  echo "Device changes are restricted to GitHub-hosted disposable CI." >&2; exit 2;
}
source ci/emulator-only.sh
serial="$(goreecloud_require_disposable_emulator 35)"
bundle="${RUNNER_TEMP:?}/gc-apk-bundle"
bash ci/verify-ci-bundle.sh "$bundle" "${GC_APK_BUNDLE_DIGEST:?}"
unsigned=app/build/outputs/apk/release/app-release-unsigned.apk
[[ "$(sha256sum "$unsigned" | cut -d' ' -f1)" == "${GC_RELEASE_DIGEST:?}" ]] || { echo "Release build changed." >&2; exit 2; }
tools="${ANDROID_HOME:?}/build-tools/36.0.0"
pkg=com.goreecloud.apkinstaller
device=(adb -s "$serial")
work="$(mktemp -d)"
name=gc-release-check.apk
cleanup() {
  "${device[@]}" uninstall "$pkg" >/dev/null 2>&1 || true
  "${device[@]}" shell rm -f "/sdcard/Download/$name" /sdcard/gc-window.xml >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT
umask 077
secret="$(openssl rand -hex 24)"
keytool -genkeypair -noprompt -alias throwaway -keystore "$work/key.p12" -storetype PKCS12 \
  -storepass "$secret" -keypass "$secret" -keyalg RSA -keysize 3072 -validity 2 \
  -dname 'CN=GoreeCloud disposable release check' >/dev/null 2>&1
"$tools/zipalign" -f -P 16 4 "$unsigned" "$work/aligned.apk"
PASS="$secret" "$tools/apksigner" sign --ks "$work/key.p12" --ks-key-alias throwaway --ks-pass env:PASS --key-pass env:PASS \
  --out "$work/release.apk" "$work/aligned.apk"
"$tools/apksigner" verify "$work/release.apk"
"${device[@]}" uninstall "$pkg.test" >/dev/null 2>&1 || true
"${device[@]}" uninstall "$pkg" >/dev/null 2>&1 || true
"${device[@]}" logcat -b crash -c
"${device[@]}" install "$work/release.apk"

screen() {
  "${device[@]}" shell uiautomator dump /sdcard/gc-window.xml >/dev/null 2>&1 || true
  "${device[@]}" exec-out cat /sdcard/gc-window.xml 2>/dev/null || true
}
# Wait for text on the screen. Prints only whether it appeared.
wait_for() {
  local tries
  for tries in $(seq 1 20); do
    screen > "$work/window.xml"
    if grep -Fq "$1" "$work/window.xml"; then echo "GC_RELEASE_CHECKPOINT: $2"; return 0; fi
    sleep 2
  done
  echo "The release version did not show: $2" >&2
  grep -o 'package="[^"]*"' "$work/window.xml" | sort -u >&2 || true
  "${device[@]}" logcat -b crash -d -t 60 >&2 || true
  return 1
}
"${device[@]}" shell am start -W -n "$pkg/.MainActivity" >/dev/null
wait_for 'text="Skip"' "the introduction"
at="$(python3 -B - "$work/window.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    if node.get("text") == "Skip":
        a, b, c, d = map(int, re.findall(r"\d+", node.get("bounds")))
        print((a + c) // 2, (b + d) // 2)
        break
PY
)"
[[ "$at" =~ ^[0-9]+\ [0-9]+$ ]] || exit 1
read -r x y <<< "$at"
"${device[@]}" shell input tap "$x" "$y"
wait_for 'Inspect first.' "the opening page"

# Open an app file the way another app would, with a read permission for that one file.
"${device[@]}" push "$bundle/launch-fixture.apk" "/sdcard/Download/$name" >/dev/null
"${device[@]}" shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
id="$("${device[@]}" shell "content query --uri content://media/external/file --projection _id --where \"_display_name='$name'\"" | tr -d '\r' | sed -n 's/^Row: 0 _id=\([0-9][0-9]*\)$/\1/p')"
[[ "$id" =~ ^[0-9]+$ ]] || { echo "Test file not found on the emulator." >&2; exit 1; }
"${device[@]}" shell am start -W -a android.intent.action.VIEW -t application/vnd.android.package-archive \
  -d "content://media/external/file/$id" --grant-read-uri-permission -n "$pkg/.MainActivity" >/dev/null
wait_for 'APK Installer Launch Fixture' "the review of an app file"
if "${device[@]}" logcat -b crash -d | grep -Fq "$pkg"; then echo "The release version crashed." >&2; exit 1; fi
echo "GC_RELEASE_CHECKPOINT: passed"
