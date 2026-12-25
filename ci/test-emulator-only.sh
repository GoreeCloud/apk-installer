#!/usr/bin/env bash
# Offline, no-device safety regression for the disposable emulator preflight.
# Synthetic ADB is first on PATH. No real handset, emulator, install, or input.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cat > "$tmp/adb" <<'SH'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$GC_QA_ADB_TRACE"
case "$*" in
  "-s emulator-5554 get-state")
    printf '%s\n' "${GC_QA_STATE:-device}" ;;
  "-s emulator-5554 shell getprop ro.kernel.qemu")
    printf '%s\n' "${GC_QA_QEMU:-1}" ;;
  "-s emulator-5554 shell getprop ro.build.version.sdk")
    printf '%s\n' "${GC_QA_SDK:-35}" ;;
  *)
    echo 'UNSAFE: attempted non-preflight ADB command' >&2
    exit 99 ;;
esac
SH
chmod 700 "$tmp/adb"
export GC_QA_ADB_TRACE="$tmp/trace"
export PATH="$tmp:$PATH"

# The helper itself is read-only: exactly three explicitly pinned ADB probes.
: > "$GC_QA_ADB_TRACE"
serial="$(bash -c 'source ci/emulator-only.sh; goreecloud_require_disposable_emulator 35')"
[[ "$serial" == "emulator-5554" ]]
[[ "$(wc -l < "$GC_QA_ADB_TRACE")" -eq 3 ]]
if grep -Ev '^-s emulator-5554 (get-state|shell getprop ro.kernel.qemu|shell getprop ro.build.version.sdk)$' "$GC_QA_ADB_TRACE"; then
  echo 'Unexpected ADB command in preflight' >&2
  exit 1
fi

refuse() {
  local reason="$1" api="$2"
  : > "$GC_QA_ADB_TRACE"
  if bash -c 'source ci/emulator-only.sh; goreecloud_require_disposable_emulator "$1"' _ "$api" > "$tmp/output" 2>&1; then
    echo "Preflight admitted an unsafe synthetic device: $reason" >&2
    exit 1
  fi
  if grep -Ev '^-s emulator-5554 (get-state|shell getprop ro.kernel.qemu|shell getprop ro.build.version.sdk)$' "$GC_QA_ADB_TRACE"; then
    echo "Unsafe ADB command before refusal: $reason" >&2
    exit 1
  fi
}
GC_QA_QEMU=0 refuse not-an-emulator 35
GC_QA_SDK=26 refuse wrong-api 35
GC_QA_STATE=offline refuse offline 35
for api in 25 27 37; do
  refuse unsupported-api "$api"
  grep -Fq 'Unsupported disposable emulator API level.' "$tmp/output"
  [[ ! -s "$GC_QA_ADB_TRACE" ]]
done

# The device scripts must refuse to run outside hosted CI, before any ADB command.
for script in device-smoke.sh test_packageguard_art.sh test_packageguard_app.sh test_part_signers_app.sh; do
  : > "$GC_QA_ADB_TRACE"
  if env -u GITHUB_ACTIONS -u RUNNER_ENVIRONMENT bash "ci/$script" 35 > "$tmp/output" 2>&1; then
    echo "$script ran outside hosted CI" >&2
    exit 1
  fi
  [[ ! -s "$GC_QA_ADB_TRACE" ]]
done
echo 'PASS: device scripts refuse real phones, wrong API levels, offline targets and non-hosted runs'
