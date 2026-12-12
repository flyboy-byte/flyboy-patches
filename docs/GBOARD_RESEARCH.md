# Gboard capture: research notes (2026-12-08)

Verified means read in code or API results that day. Inferred means reasoning, not checked on a
device. Decisions drawn from this are in [GBOARD_DECISIONS.md](GBOARD_DECISIONS.md).

## Morphe repositories

About 640 distinct repositories match "morphe" (name, description or topics): bundles for one or
a few apps, managers, download helpers, auto-builders. Core (MorpheApp org): `morphe-patcher`
(engine), `morphe-patches-template`, `morphe-patches-library`, `morphe-patches` (official),
`morphe-manager`, `morphe-desktop`, `morphe-documentation`.

Gboard bundles (verified by reading source):

- `jasonwu1994/Gboard-patches` (1.4k stars): the largest. Clipboard, web clipboard, FTP server,
  themes, toolbar rows, long-press shortcuts, many flag patches. Single pinned build.
- `jkennethcarino/adobo`: privacy bundle (always-incognito, disable ads/trackers), fingerprints by
  shape, no version pin.
- `JZ6/Flexboard`: swipe gestures, undo-autocorrect, crash reporter. Detailed internals docs for 18.0.3.
- `ShubhamJ010/gboard-clipboard-history`: clipboard history with a ContentProvider API.
- Others (by description only): `bjspi/gboard-turbotyper-patches`, `abotmaker/gboard-rambler-enhancements`,
  `Xrishna/Gboard-Ultra-Patches`, `AlexViva0/gboard-patches` (audited jasonwu1994 fork without web
  clipboard/FTP/QuickJS), `zipzopzippy/gboard-morphe-patch`.

None of the four read in code logs typing.

## How Morphe patching works

1. Gradle (`./gradlew buildAndroid`) builds a **patch bundle** (`.mpp`) from Kotlin patches plus an
   optional Java **extension** (`.mpe`, dex merged into the target app).
2. The **patcher** decodes the APK (Smali + ARSCLib), runs each patch's `execute {}`, returns
   modified dex and resources.
3. A **fingerprint** describes a method (defining class or superclass, name, flags, return and
   parameter types, ordered instruction filters). It must match exactly one method.
4. Patches edit the match with smali (`addInstructions`, `replaceInstruction`, `returnEarly`),
   usually calling a static method in the extension.
5. `compatibleWith(Compatibility(package, signatures, targets))` tells Manager which APK to ask for.
6. The user supplies the original APK; Manager re-signs it with its own key. Gboard checks its own
   signature at startup, so Gboard bundles ship a signature bypass and a package rename. (Flexboard
   notes the bypass is cosmetic on 18.0.3: the throw lands on a background thread.)

## Version pin

| Repo | Gboard target in code |
|---|---|
| jasonwu1994/Gboard-patches | `18.5.4.993608717-release-arm64-v8a` (single, unit-tested; changelog 18.0.3 to 18.5.3 to 18.5.4) |
| ShubhamJ010/gboard-clipboard-history | 18.4.1, 18.3.1, 18.2.0, 18.1.0, 18.0.3, 18.0.0 |
| JZ6/Flexboard | `18.0.3.954559732-release-arm64-v8a` |
| bjspi/gboard-turbotyper-patches | 18.0.3 |
| jkennethcarino/adobo | none (signature only) |

Pinned 18.5.4 arm64; fallback 18.0.3.954559732. jasonwu1994's changelog lists 18.5.3 and 18.5.4 with
the same build id, probably a copy slip (not verified).
