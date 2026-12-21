# Libre 3 on Wear OS: resume here

State on 2026-12-21. Read this, then [LIBRE3_RESEARCH.md](LIBRE3_RESEARCH.md) (APK findings) and
[LIBRE3_BACKGROUND.md](LIBRE3_BACKGROUND.md) (watches, risks, links).

## Goal
Run Abbott's own US Libre 3 app (`com.freestylelibre3.app.us`, not "Libre by Abbott") on a Pixel
Watch 2 or 3 or similar, with layouts that fit and debug builds. 32-bit.

## Where it stands
- Four test installs were built from 3.6.10 (14202). **None has run on a watch.**
- Next: run `./watch-test.sh stock`, `resigned`, `layout`, `debug` on a watch nobody relies on
  (model not yet known). Collect `log-*.txt`, `screen-*.png` and `device-info.txt`.
- Then follow "Read the results in this order" in LIBRE3_RESEARCH.md.
- Not started: a Morphe patch. The layout change is only an apktool resource edit so far.
- Keep sensors away from the test watch, do not sign in, and uninstall afterwards.
- Do not defeat integrity, sensor security, warning or alarm safeguards.

## In this repository
`tools/libre3-watch/artifacts/libre3-us-3.6.10-watch-test-patched.zip`: the `resigned`, `layout`
and `debug` builds plus `watch-test.sh`, pushed 2026-12-21 with the owner's OK. It contains most of
Abbott's app (re-signed, and for `layout`/`debug` also resource-edited); anyone with the repo can
get it. The `stock` build (Abbott's own signed APK) and the test signing key are **not** here and
should not be added: the owner asked for the APK to stay out, and this repo is public.

## Not in this repository
The original APK and the test signing key. To rebuild, you need the APK from the owner:
`com.freestylelibre3.app.us_3.6.10-14202_..._apkmirror.com.apkm`. A new key is fine, because
`watch-test.sh` uninstalls before every install:

```sh
keytool -genkeypair -keystore watch-test.keystore -alias watch -keyalg RSA -keysize 2048 \
  -validity 10000 -storepass android -keypass android -dname CN=watch-test
```

## Rebuild the test installs
Or unzip the artifact above for the already-built `resigned`/`layout`/`debug` installs and
`watch-test.sh`, and skip straight to running it. To rebuild from scratch, you need open network access, a JDK, `apt-get install -y apksigner zipalign`, and
[apktool 2.12.1](https://github.com/iBotPeaches/Apktool/releases/download/v2.12.1/apktool_2.12.1.jar)
(the Debian package is too old).

```sh
APKTOOL_JAR=apktool_2.12.1.jar tools/libre3-watch/build.sh app.apkm watch-test.keystore out/
```

For reading the code: jadx 1.5.1 from its GitHub release, and `pip install androguard`.
To build Morphe patches in a cloud session, run `tools/cloud/morphe-setup.sh`.
