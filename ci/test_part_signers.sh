#!/usr/bin/env bash
# Checks how one Android version answers about the signers of an app in parts.
# Reads invented files in the shell's own temporary folder. Installs nothing.
# Usage: test_part_signers.sh ADB_SERIAL SPLIT_SETS_DIRECTORY
# On a disposable CI emulator, ci/test_part_signers_app.sh then runs the app's own check.
set -euo pipefail
[[ "$#" == 2 && -n "$1" && -d "$2" ]] || exit 2
serial="$1"; sets="$(cd "$2" && pwd)"
cd "$(dirname "$0")/.."
a=(adb -s "$serial")
platform="$ANDROID_HOME/platforms/android-37.1/android.jar"
tools="$ANDROID_HOME/build-tools/36.0.0"
work="$(mktemp -d)"
remote="/data/local/tmp/gc-part-signers-$$"
cleanup() { "${a[@]}" shell rm -rf "$remote" >/dev/null 2>&1 || true; rm -rf "$work"; }
trap cleanup EXIT
mkdir "$work/classes" "$work/push"
javac -nowarn --release 11 -cp "$platform" -d "$work/classes" ci/PartSignerProbe.java
"$tools/d8" --min-api 26 --lib "$platform" --output "$work/push/probe.jar" "$work"/classes/*.class
for set in complete mixed altered damaged rotated; do
  python3 -I -c 'import sys, zipfile
source, target = sys.argv[1:]
with zipfile.ZipFile(source) as z:
    for i, m in enumerate(z.infolist()):
        with open(f"{target}-{i}.apk", "xb") as f: f.write(z.read(m))' "$sets/$set.apks" "$work/push/$set"
done
"${a[@]}" shell mkdir "$remote"
"${a[@]}" push "$work/push/." "$remote/" >/dev/null
r="$remote"
result="$("${a[@]}" shell "CLASSPATH=$r/probe.jar timeout 90 app_process / PartSignerProbe \
  complete=ACCEPTED:$r/complete-0.apk,$r/complete-1.apk,$r/complete-2.apk,$r/complete-3.apk \
  main-only=ACCEPTED:$r/complete-0.apk \
  rotated=ACCEPTED:$r/rotated-0.apk,$r/rotated-1.apk \
  mixed=REFUSED:$r/mixed-0.apk,$r/mixed-1.apk \
  altered=REFUSED:$r/altered-0.apk,$r/altered-1.apk,$r/altered-2.apk \
  altered-good-part=ACCEPTED:$r/altered-0.apk,$r/altered-2.apk \
  damaged-main=REFUSED:$r/damaged-0.apk,$r/damaged-1.apk 2>&1" | tr -d '\r')" || { printf '%s\n' "$result"; exit 1; }
printf '%s\n' "$result" | grep '^PART_SIGNERS'
# The way that ApkInspector uses on this version must be right every time.
api="$("${a[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
if (( api == 35 )); then
  # Android 15 calls a wrong part a match, so the app must not use its answer. If this ever
  # starts to pass every case, the limit in ApkInspector can be changed.
  grep -Fxq "PART_SIGNERS: API35 mixed FOLDER ACCEPTED FILES NOT_OFFERED" <<<"$result"
  echo "PART_SIGNERS: API35 answers wrongly, as expected, so the app doesn't use it"
  exit
fi
if (( api < 30 )); then
  # These versions can't read a folder, so the app must say that it didn't compare the parts.
  [[ "$(grep -c ' FOLDER UNREADABLE FILES NOT_OFFERED$' <<<"$result")" == 7 ]]
  echo "PART_SIGNERS: API$api gives no answer, as expected"
  exit
fi
way=FOLDER; (( api < 36 )) || way=FILES
grep -Fxq "PART_SIGNERS: API$api $way 7/7" <<<"$result"
echo "PART_SIGNERS: API$api passed with $way"
