#!/usr/bin/env bash
# Install one test build on a WATCH and save its log. Usage: ./watch-test.sh stock|resigned|layout|debug
# Uninstalls Libre 3 from the watch first. Refuses to run against anything that is not a watch.
set -euo pipefail
cd "$(dirname "$0")"
pkg=com.freestylelibre3.app.us
adb shell getprop ro.build.characteristics | grep -q watch || {
  echo "The connected device is not a watch. Nothing was changed. (Set ANDROID_SERIAL to pick the watch.)"; exit 1; }
{ for p in ro.product.model ro.build.fingerprint ro.product.cpu.abilist ro.product.cpu.abilist32 ro.product.cpu.abilist64 ro.zygote; do
    echo "$p=$(adb shell getprop $p)"; done; adb shell pm list features; } > device-info.txt
splits=(split_config.armeabi_v7a.apk split_config.xhdpi.apk split_config.en.apk)
case "${1:-}" in
  stock) files=(stock/base.apk "${splits[@]/#/stock/}") ;;
  resigned|layout|debug) files=("ours/base-$1.apk" "${splits[@]/#/ours/}") ;;
  *) echo "Usage: $0 stock|resigned|layout|debug"; exit 1 ;;
esac
adb uninstall "$pkg" >/dev/null 2>&1 || true
adb install-multiple "${files[@]}"
adb logcat -c
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null
echo "Look at the watch. Waiting 30 seconds..."; sleep 30
adb logcat -d > "log-$1.txt"
adb exec-out screencap -p > "screen-$1.png"
if adb shell pidof "$pkg" >/dev/null; then echo "$1: app is still running"; else echo "$1: app is NOT running"; fi
echo "Saved log-$1.txt, screen-$1.png and device-info.txt"
