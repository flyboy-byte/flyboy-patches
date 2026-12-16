# How Morphe patching works

Morphe is a fork of ReVanced's patching system. ReVanced patches and guides mostly apply, with
package names changed (`app.revanced.*` → `app.morphe.*`).

## Pieces
- **Patcher** (`MorpheApp/morphe-patcher`): the engine. Decodes the APK (dex via smali/dexlib2,
  resources via ARSCLib), runs patches, writes the result.
- **Patch bundle** (`.mpp`): your compiled patches. Built from a Gradle project, usually started
  from `MorpheApp/morphe-patches-template`. The official bundle is `MorpheApp/morphe-patches`.
- **Extension** (`.mpe`): optional Java code compiled to dex and merged into the patched app, so
  hooks can call real Java instead of long smali.
- **Morphe Manager** (phone app): the person adds a source (a GitHub repo with a
  `patches-bundle.json` pointing at a released `.mpp`), picks an APK, picks patches, and installs
  the re-signed result. `https://morphe.software/add-source?github=<owner>/<repo>` adds a source
  in one tap.

## Anatomy of a patch (Kotlin)
```kotlin
val myPatch = bytecodePatch(
    name = "Hide promo banner",
    description = "Removes the banner on the home screen.",
    default = true,                    // on by default in Manager?
) {
    compatibleWith(MyAppCompatibility)  // package, signatures, versions (AppTarget)
    dependsOn(myExtensionPatch)         // other patches this one needs
    execute {
        PromoBannerFingerprint.method.returnEarly()
    }
}

internal object PromoBannerFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(string("home_promo_banner_shown")),
)
```
- `bytecodePatch` edits dex; `resourcePatch` edits resources and the manifest; a plain `patch {}`
  can do either via `resourceXml(...)` and class lookups.
- A **fingerprint** describes one method (defining class, return/parameter types, access flags,
  ordered instruction filters such as strings, method calls, opcodes). It must match exactly one
  method, or the patch fails.
- Edits: `addInstructions(index, smali)`, `replaceInstruction`, `removeInstructions`,
  `returnEarly(value)`, adding fields/methods/classes, and calls into extension classes
  (`invoke-static {p0}, Lapp/morphe/extension/<app>/Foo;->bar(Ljava/lang/Object;)V`).
- Settings: bigger bundles add a settings screen in the app so users toggle features at runtime.
  Small personal bundles often skip it and expose choices as patch options instead.
- Compatibility: `Compatibility(packageName, signatures, targets = listOf(AppTarget(version)))`.
  Pin the versions you tested; mark others `isExperimental`.

## Building and releasing
- `./gradlew buildAndroid` builds the bundle; template repos ship GitHub Actions that build and
  release on push. The patcher library comes from GitHub Packages, so local builds need a GitHub
  token with `read:packages`.
- `patches-bundle.json` at the repo root is what Manager reads: version, `download_url` of the
  `.mpp`, description. Keep its version in step with the build.
- Read build errors from the log; patcher updates sometimes move functions between packages.

## Tools for reading an APK
- **jadx** (decompile to Java), **apktool** (smali + resources), `aapt2 dump badging` (package,
  version). APKMirror is the usual source of exact app versions; never re-patch an already patched
  APK.
- For finding anchors: search decompiled code for user-visible strings, log tags and resource
  names, then pick the method that uses them.

## Testing
Patch in Manager on the phone, install, and check the exact behaviour asked for. Manager's patch
log shows each patch's result; make patches log what they hooked, so a no-op is visible.
