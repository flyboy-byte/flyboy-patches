#!/usr/bin/env bash
# Local post-patch smoke check for an Android device connected via adb.
# Safe by default: inspects an ALREADY-installed package without uninstalling or touching data.
#
# Usage:
#   tools/smoke_test.sh <package> [seconds]
#
# What it checks:
# 1. `cmd package compile -m verify -f <package>` (on-device ART verification)
# 2. Clears logcat buffer, force-stops & launches the launcher activity
# 3. Captures logcat for N seconds (default: 6) and flags:
#    - Fatal exceptions / VerifyError / NoClassDefFoundError / ClassNotFoundException
#    - FIS_AUTH_ERROR / Firebase Installations 403 (re-sign push breakage)
#    - Play Integrity / StandardIntegrity checks
# 4. Saves output to /tmp/morphe-smoke-<package>/
set -euo pipefail

PKG="${1:-}"
WAIT_SECS="${2:-6}"
if [ -z "$PKG" ]; then
  echo "Usage: $0 <package> [seconds]" >&2
  exit 1
fi

command -v adb >/dev/null || { echo "ERROR: adb not found" >&2; exit 1; }
OUT="/tmp/morphe-smoke-${PKG}"
mkdir -p "$OUT"

echo "==> Checking package: $PKG"
adb shell pm path "$PKG" > "$OUT/pm-path.txt"
if [ ! -s "$OUT/pm-path.txt" ]; then
  echo "ERROR: $PKG is not installed on the connected device" >&2
  exit 1
fi

echo "==> ART verify"
adb shell cmd package compile -m verify -f "$PKG" | tee "$OUT/art-verify.txt"

echo "==> Launch + capture logcat (${WAIT_SECS}s)"
adb logcat -c
adb shell am force-stop "$PKG"
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep "$WAIT_SECS"
adb logcat -d -v time > "$OUT/logcat.txt"

PID="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' || true)"
echo "PID: ${PID:-NOT RUNNING}" | tee "$OUT/pid.txt"

echo "==> Signal scan"
PATTERN='FATAL EXCEPTION|VerifyError|NoClassDefFoundError|ClassNotFoundException|UnsatisfiedLinkError|FIS_AUTH_ERROR|ACCESS_DENIED|StandardIntegrity|Pairip'
if grep -E -n "$PATTERN" "$OUT/logcat.txt" > "$OUT/signals.txt"; then
  head -n 25 "$OUT/signals.txt"
else
  echo "None of the error/integrity/push markers matched."
fi

echo "==> Saved to $OUT"
