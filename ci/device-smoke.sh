#!/usr/bin/env bash
# Only disposable CI emulators; never target a personal handset or default ADB serial.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]] || {
  echo "Device mutation is restricted to GitHub-hosted disposable CI." >&2; exit 2;
}
source ci/emulator-only.sh
serial="$(goreecloud_require_disposable_emulator 35)"
[[ "$(adb devices | awk 'NR>1 && $2=="device"{print $1}')" == "$serial" ]] || {
  echo "Exactly one disposable emulator must be attached." >&2; exit 2;
}
bundle="${RUNNER_TEMP:?}/gc-apk-bundle"
bash ci/verify-ci-bundle.sh "$bundle" "${GC_APK_BUNDLE_DIGEST:?}"
adb_target=(adb -s "$serial")
fixture=com.goreecloud.apkinstaller.fixture
launch_fixture=com.goreecloud.apkinstaller.launchfixture
split_fixture=com.goreecloud.apkinstaller.splitfixture
sets="${RUNNER_TEMP:?}/gc-split-sets"
[[ "$(cd "$sets"; sha256sum complete.apks missing.apks mixed.apks damaged.apks stranger.apks altered.apks rotated.apks | sha256sum | cut -d' ' -f1)" == "${GC_SPLIT_SETS_DIGEST:?}" ]] || exit 2
pkg=com.goreecloud.apkinstaller
work="$(mktemp -d)"
# Read only the bounded events tail from the already verified disposable target.
# Never clear the logs, emit raw reasons, dismiss windows or change test results.
event_evidence() {
  local phase="$1" summary
  echo "GC_APK_ANDROID_EVENT_PHASE: $phase"
  if summary=$(timeout 15 "${adb_target[@]}" logcat -b events -d -t 1000 -v brief -s am_anr:I am_crash:I '*:S' 2>/dev/null |
      python3 -B ci/summarize_android_events.py); then
    printf '%s\n' "$summary"
    # Our own app must never freeze or crash, even when every test passes.
    if grep -Eq '"am_(anr|crash):installer"' <<< "$summary"; then
      echo "APK Installer froze or crashed." >&2; exit 1
    fi
  else
    echo "GC_APK_ANDROID_EVENTS: collection unavailable"
  fi
}
cleanup() {
  "${adb_target[@]}" shell rm -f /data/local/tmp/gc-apk-installer-fixture.apk /data/local/tmp/gc-apk-installer-launch-fixture.apk /data/local/tmp/gc-apk-set-altered.apks /data/local/tmp/gc-apk-set-rotated.apks /data/local/tmp/gc-apk-set-complete.apks /data/local/tmp/gc-apk-set-missing.apks /data/local/tmp/gc-apk-set-mixed.apks /data/local/tmp/gc-apk-set-damaged.apks /data/local/tmp/gc-apk-set-stranger.apks >/dev/null 2>&1 || true
  "${adb_target[@]}" uninstall "$split_fixture" >/dev/null 2>&1 || true
  "${adb_target[@]}" uninstall "$fixture" >/dev/null 2>&1 || true
  "${adb_target[@]}" uninstall "$launch_fixture" >/dev/null 2>&1 || true
  "${adb_target[@]}" shell appops set --user 0 "$pkg" REQUEST_INSTALL_PACKAGES default >/dev/null 2>&1 || true
  rm -rf "$work"
}
# A fresh fixture identity is required before any changes.
if "${adb_target[@]}" shell pm path "$fixture" | grep -q '^package:'; then
  echo "Fixture package already present; refusing mutation." >&2; exit 2
fi
if "${adb_target[@]}" shell pm path "$pkg" | grep -q '^package:'; then
  echo "Installer already present; refusing mutation." >&2; exit 2
fi
if "${adb_target[@]}" shell pm path "$launch_fixture" | grep -q '^package:'; then
  echo "Launch fixture already present; refusing mutation." >&2; exit 2
fi
if "${adb_target[@]}" shell pm path "$split_fixture" | grep -q '^package:'; then
  echo "Split fixture already present; refusing mutation." >&2; exit 2
fi
trap cleanup EXIT
for name in complete missing mixed damaged stranger altered rotated; do
  "${adb_target[@]}" push "$sets/$name.apks" "/data/local/tmp/gc-apk-set-$name.apks"
done
"${adb_target[@]}" push "$bundle/fixture.apk" /data/local/tmp/gc-apk-installer-fixture.apk
"${adb_target[@]}" push "$bundle/launch-fixture.apk" /data/local/tmp/gc-apk-installer-launch-fixture.apk
"${adb_target[@]}" install -t "$bundle/app.apk"
"${adb_target[@]}" install -t "$bundle/test.apk"
"${adb_target[@]}" shell appops set --user 0 "$pkg" REQUEST_INSTALL_PACKAGES deny
# On a slow emulator, Android's own home screen can freeze while it starts, and its "not responding"
# window then covers the app under test. Restart that home screen; nothing else is closed or dismissed.
"${adb_target[@]}" shell am force-stop com.google.android.apps.nexuslauncher
"${adb_target[@]}" shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null
event_evidence before-instrumentation
if ! "${adb_target[@]}" shell am instrument -w -r -e disposableEmulator true -e class com.goreecloud.apkinstaller.InstallerDeviceTest#inboundIntentsAcceptOneGrantedContentUriOnly,com.goreecloud.apkinstaller.InstallerDeviceTest#systemHeldConfirmationTicketCanBeFoundAndCancelled,com.goreecloud.apkinstaller.InstallerDeviceTest#syntheticApkPermissionDenialCancelAndInstall,com.goreecloud.apkinstaller.InstallerDeviceTest#archiveInventoryNeverCreatesInstallSession,com.goreecloud.apkinstaller.FocusDiagnosticsTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$work/results.txt"; then
  event_evidence instrumentation-command-failed
  exit 1
fi
event_evidence after-instrumentation
grep -q 'OK (8 tests)' "$work/results.txt"
grep -Fq 'GC_APK_CHECKPOINT: Open action launched exact newly installed fixture and retained completion' "$work/results.txt"
! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed' "$work/results.txt"

# Runs by itself because it needs the install permission that the tests above start without.
"${adb_target[@]}" shell am instrument -w -r -e disposableEmulator true -e class com.goreecloud.apkinstaller.InstallerDeviceTest#appInPartsInstallsAndBadSetsAreRefused "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$work/sets.txt"
grep -q 'OK (1 test)' "$work/sets.txt"
grep -Fq 'GC_APK_CHECKPOINT: App in parts installed with only the parts this device needs' "$work/sets.txt"
event_evidence after-sets

# Pictures of the real screens with invented apps, for design review.
"${adb_target[@]}" shell am instrument -w -r -e disposableEmulator true -e class com.goreecloud.apkinstaller.ScreenshotsTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$work/screens.txt"
"${adb_target[@]}" pull "/sdcard/Android/data/$pkg/files/screens" "$RUNNER_TEMP/gc-screens"
grep -q 'OK (1 test)' "$work/screens.txt"
event_evidence after-screens

# The home screen widgets: every state as a picture, then on a real widget host.
"${adb_target[@]}" shell am instrument -w -r -e disposableEmulator true -e class com.goreecloud.apkinstaller.WidgetsTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$work/widgets.txt"
"${adb_target[@]}" pull "/sdcard/Android/data/$pkg/files/widgets" "$RUNNER_TEMP/gc-screens/widgets"
grep -q 'OK (2 tests)' "$work/widgets.txt"
event_evidence after-widgets
