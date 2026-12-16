# App stacks: how to tell them apart and how each one gets patched

Every Morphe patch edits an APK. *What* you can edit easily depends on how the app was built. Find
the stack first, then pick the level, then look for a bundle that already patched an app with the
same stack (`catalog.py stack <stack>`).

## Identifying the stack from an APK

Unzip the APK (it's a zip) or open it in jadx / apktool and look for:

| You see | Stack | `catalog.py stack` |
|---|---|---|
| Only `classes*.dex`, readable Java/Kotlin classes, `kotlin/` folder | Native Kotlin/Java | `kotlin` |
| `androidx/compose/...` classes, few XML layouts | Jetpack Compose (still Kotlin) | `compose` |
| Short class names like `a.b.c`, `X.0Ab` | Obfuscated (R8/ProGuard/Redex) | `obfuscated` |
| `assets/index.android.bundle`, `lib/*/libhermes.so` or `libjsc.so` | React Native | `react-native` |
| `lib/*/libflutter.so` and `lib/*/libapp.so` | Flutter (Dart AOT) | `flutter` |
| `assets/www/` or `assets/public/` with `index.html`, `cordova.js` / `capacitor` | Cordova / Capacitor / Ionic (webview) | `webview` |
| `lib/*/libil2cpp.so`, `assets/bin/Data/Managed/Metadata/global-metadata.dat` | Unity IL2CPP | `unity` |
| `assemblies/` or `libmonodroid.so`, `libxamarin-app.so` | Xamarin / .NET MAUI | `xamarin` |
| `com/pairip/` classes | PairIP license / integrity protection | `pairip` |
| Big custom `.so` libraries doing the real work | Native C/C++ | `native-lib` |

A split APK (`.apks`, `.xapk`) holds several APKs; the code is in `base.apk`, native libs in the
`config.<abi>` split. Most apps mix stacks: a React Native app still has a Java `MainActivity`,
and a Flutter app talks to Android through Java "platform channels". That Java/Kotlin edge is
often the easiest place to patch any stack.

## Patching levels, easiest first

1. **Manifest** (`resourcePatch`, edit `AndroidManifest.xml`): permissions, exported activities,
   intent filters, debuggable, new launcher entries, package rename. Works on every stack.
2. **Resources / assets** (`resourcePatch` / raw resource patch): strings, colors, themes, layouts,
   and any file under `assets/`, including a plain-JS React Native bundle or a webview's HTML/JS.
3. **Dex bytecode** (`bytecodePatch` with fingerprints): change what a Java/Kotlin method does.
   The main tool for native apps, and the bridge layer of every other stack.
4. **Extension code** (Java in `extensions/`, merged into the app): put real logic in Java and have
   the bytecode hook just call it. Easier to write and debug than smali.
5. **Native libraries** (`.so`): byte patches on ARM code. Fragile, version-locked, last resort.

## Per stack

### Native Kotlin / Java (and Compose)
Bytecode + extension. Fingerprint on string constants, log tags, or a method's shape (return type,
parameters, opcode pattern). Compose UI is code, not XML, so "hide this button" means finding the
composable function, usually through a string or resource ID it uses. Most of the catalog is this
stack: look at the biggest bundles for idioms.

### Obfuscated apps (R8, Redex, DexGuard)
Same as above, but names change every release, so **never fingerprint on obfuscated names**. Use
strings, log messages, resource IDs, framework calls (`Landroid/...`), and method shapes. Redex
(Meta apps: Facebook, Instagram, WhatsApp, Messenger) also inlines and merges methods; Meta bundles
in the catalog show how people cope. Expect to re-check anchors on each app update.

### React Native
Logic lives in JavaScript, in `assets/index.android.bundle`.
- **Plain JS bundle** (text, readable): patch it as an asset: find and replace a stable code
  snippet, or append JS. Fairly easy.
- **Hermes bytecode** (bundle starts with the Hermes magic bytes; `libhermes.so` present): not
  text. Options: patch at the Java/Kotlin native-module boundary (the RN modules that call into
  Android), or patch Hermes bytecode with tools like `hbctool`/`hermes-dec` for the exact version
  (fragile). Say which is realistic.
- Native modules (`com.facebook.react...` and the app's own Java modules) are ordinary bytecode.

### Flutter
Dart is compiled ahead of time into `libapp.so`; there's no bytecode to fingerprint. Options:
- Patch the Java/Kotlin side: plugins and platform channels (`MethodChannel` handlers), the
  activity, the manifest, intents. Often enough for "open X instead of Y", permissions, links.
- Native patch of `libapp.so` after locating the function with tools like `blutter` or
  `reFlutter`. Version-locked and slow; be upfront about it.
- Network-level changes (certificate pinning) are usually done in the Dart engine's `libflutter.so`.

### Cordova / Capacitor / Ionic (webview apps)
The app is a website in `assets/www` (or `public`). Patch the HTML/JS/CSS files as assets, or
inject a script into the webview from the Java side (`WebView.loadUrl("javascript:...")` or a
`WebViewClient` hook). Usually the easiest non-native stack.

### Unity (IL2CPP / Mono)
- **Mono**: game logic is in .NET DLLs under `assets/bin/Data/Managed/` (`Assembly-CSharp.dll`).
  Patchable as files with .NET tools, then repacked as an asset.
- **IL2CPP**: C# is compiled into `libil2cpp.so`. Use `Il2CppDumper` with `global-metadata.dat`
  to find functions, then native-patch. Hard and per-version.
- The Java side (`UnityPlayerActivity`, ad SDKs, billing) is ordinary bytecode; ads are often
  removable there without touching the game.

### Xamarin / .NET MAUI
Logic is in .NET assemblies (in `assemblies/` or packed inside `libassemblies.*.so` /
`libxamarin-app.so`). Extract with `pyxamstore` or similar, patch the DLL, repack. The Java side
is thin "callable wrappers" and can be hooked like any bytecode.

### PairIP and integrity checks
Google's PairIP (`com.pairip`) kills re-signed apps; several catalog bundles ship a generic
"disable PairIP license check" patch (`catalog.py stack pairip`). Newer VM-based PairIP variants
may not be bypassable. Play Integrity cannot be faked from inside the app for server-checked
features; say so instead of promising.

### Google sign-in / Play services
A re-signed app can't use Google sign-in through Play services. Bundles solve it with a "GmsCore
support" patch that routes to microG (`catalog.py stack gms`).

## Reasoning from similar apps

When the person's app has no patches:
1. Same stack + same feature (best): `catalog.py stack flutter`, then look for the feature.
2. Same feature, any stack: `catalog.py search remove ads` and read how the Java-side parts work.
3. Same company or SDK: apps from one developer, or using the same ad / analytics / billing SDK,
   share code. Ad SDK patches (AdMob, AppLovin, Unity Ads) transfer almost verbatim.
4. Same app category: camera apps share intent flows, keyboards share `InputMethodService`, media
   players share ExoPlayer/Media3.

Tell the person which analog you're using and why, so they can judge it.
