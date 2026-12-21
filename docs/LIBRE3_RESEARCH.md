# FreeStyle Libre 3 on Pixel Watch: research (2026-12-21)

Goal as asked: patch the Libre 3 Android app so it runs on a Pixel Watch 2 or 3, with layouts that
fit the screen and debug work. Nothing has been patched or tested yet.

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

## Next
Logan chose (2026-12-21) to patch without a device test first.
1. Get the APK (APK sites are blocked from cloud sessions; Logan supplies it).
2. Inspect manifest, UI toolkit, WebView and NFC use, and integrity checks.
3. Write the first layout and compatibility patch. Whether the watch can scan a sensor stays
   unverified until it runs on the watch.
