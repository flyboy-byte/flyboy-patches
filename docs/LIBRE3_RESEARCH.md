# FreeStyle Libre 3 on Pixel Watch: research (2026-12-21)

Goal as asked: patch the Libre 3 Android app so it runs on a Pixel Watch 2 or 3, with layouts that
fit the screen and debug work. Test builds exist; nothing has run on a device yet.

This app shows glucose readings and alarms. A patched build must not be relied on for either until
checked against the unpatched app. Moving a sensor to another device can stop alarms on the first.

## Found
- No Libre 3 patches in the catalog mirror (`apps.tsv`, searched 2026-12-21).
- 32-bit: APKMirror lists US 3.6.0 as a universal APK with arm64-v8a, armeabi-v7a, x86, x86_64,
  minimum Android 8.0.
  <https://www.apkmirror.com/apk/abbott-diabetes-care-inc/freestyle-libre-3-us/freestyle-libre-3-us-3-6-0-release/freestyle-libre-3-us-3-6-0-android-apk-download/>
- Juggluco's FAQ: a watch without NFC can receive readings over Bluetooth after a phone has scanned
  the sensor and transferred its information; the watch can then connect to the sensor directly.
  Its Wear OS app does this today. <https://www.juggluco.nl/Juggluco/faq.html>
- Juggluco's patched-app page reports that an armeabi-v7a function in one unofficial APK gave wrong
  results. <https://www.juggluco.nl/Juggluco/libre3/patched.html>
- Libre 3 is a different app from the newer combined "Libre by Abbott".

## Risks for running Abbott's app on the watch (not verified on a device)
- Starting or taking over a sensor needs an NFC scan. Many Wear OS watches, Google's included,
  don't give third-party apps tag reading. If so, the app can't be paired on the watch by itself.
- Wear OS has no WebView. Any sign-in or terms screen that uses one would fail.
- A re-signed (patched) APK may trip the app's integrity checks. Not inspected.

## The APK (inspected 2026-12-21)
US `com.freestylelibre3.app.us` 3.6.10 (14202), universal `.apkm` from APKMirror, min SDK 26,
target 36, armeabi-v7a split present. `uses-feature android.hardware.nfc` is required, which `adb
install` ignores. The APK itself is not in this repo.

- Protected: 1,740 of 123,448 methods are `native` (681 of 19,484 under `com.adc`), including
  `TridentMainApplication.onCreate` and the splash screen. App components load
  `libybwzfcmrim.so` in their static initializers (assets `ybwzfcmrim/`). Bytecode patches cannot
  reach the moved method bodies. The app also ships whiteCryption Secure Key Box.
- Whether that library rejects a re-signed or edited APK is **unknown**. Static inspection did not
  settle it; the watch test below does.
- Screens are XML layouts (`res/layout*`), so layout work can be done as resource edits.

## Watch test builds
`tools/libre3-watch/build.sh <app.apkm> <keystore> <out>` makes: `stock` (Abbott's signatures),
`resigned` (same files, our key), `layout` (every dp x0.62, sp x0.75 with a 10sp floor, our key)
and `debug` (`android:debuggable`, our key). Dex files are unchanged in all of them.
`watch-test.sh <variant>` installs one on a watch and saves the log and a screenshot.
The built zip and key are in the project files under `libre3/`, not in git.

Read the results in this order:
1. `stock` fails: the app does not run on Wear OS as shipped. Fix that before anything else.
2. `stock` runs, `resigned` fails: the app checks its signature. Stop there: this project does not
   circumvent integrity or sensor security checks.
3. `resigned` runs: layout and debug patches are possible. Turn `scale_layouts.py` into a Morphe
   resource patch and tune it from the screenshots.

## ABI
The armeabi-v7a split has the same library set as arm64-v8a, so this app needs no 64-bit userspace.
Not inspected: the newer "Libre by Abbott" app (`com.abbott.adc.freestyle.libre.us`).

See also [LIBRE3_BACKGROUND.md](LIBRE3_BACKGROUND.md).
