#!/usr/bin/env bash
# Build the watch test installs from a Libre 3 .apkm.
# Usage: build.sh <app.apkm> <keystore> <out dir>     (keystore: alias "watch", password "android")
# Needs apktool >= 2.12 (APKTOOL_JAR), apksigner, zipalign, unzip.
set -euo pipefail
apkm=$(realpath "$1"); key=$(realpath "$2"); out=$(realpath -m "$3")
here=$(cd "$(dirname "$0")" && pwd)
apktool=(java -jar "${APKTOOL_JAR:?set APKTOOL_JAR}")
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
mkdir -p "$out/stock" "$out/ours"
unzip -q "$apkm" -d "$work/apkm"
splits=(split_config.armeabi_v7a.apk split_config.xhdpi.apk split_config.en.apk)

sign() { # <in> <out>
  zipalign -f -p 4 "$1" "$work/aligned.apk"
  apksigner sign --ks "$key" --ks-key-alias watch --ks-pass pass:android --out "$2" "$work/aligned.apk"
  rm -f "$2.idsig"
}

for s in base.apk "${splits[@]}"; do cp "$work/apkm/$s" "$out/stock/"; done
for s in "${splits[@]}"; do sign "$work/apkm/$s" "$out/ours/$s"; done
sign "$work/apkm/base.apk" "$out/ours/base-resigned.apk"

# -s keeps the dex files byte for byte
"${apktool[@]}" d -q -s -o "$work/layout" "$work/apkm/base.apk"
python3 -I "$here/scale_layouts.py" "$work/layout"
"${apktool[@]}" b -q -o "$work/layout.apk" "$work/layout"
sign "$work/layout.apk" "$out/ours/base-layout.apk"

"${apktool[@]}" d -q -s -o "$work/debug" "$work/apkm/base.apk"
sed -i 's/<application /<application android:debuggable="true" /' "$work/debug/AndroidManifest.xml"
grep -q 'android:debuggable="true"' "$work/debug/AndroidManifest.xml"
"${apktool[@]}" b -q -o "$work/debug.apk" "$work/debug"
sign "$work/debug.apk" "$out/ours/base-debug.apk"

cp "$here/watch-test.sh" "$out/"
