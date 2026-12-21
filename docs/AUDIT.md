# Audit of the patches we ship (2026-12-21, release v2.22.0)

The WhatsApp login patch is not covered here. It has its own work.

"Applies" means the patcher changed a real APK without errors. **No patched app was run on a
device**, so nothing here proves behaviour or that Android accepts the new code.

## Results

| App (version tested) | Result |
|---|---|
| Published bundle | The released `patches-2.22.0.mpp` matches a local build of the source (4786 files; only `MANIFEST.MF` differs). |
| Upstream Morphe code | Upstream files are unchanged from v2.6.0 except the Shorts edits in YOUTUBE_DECISIONS.md. |
| YouTube 20.26.46 (oldest supported) | 139 applied, 0 failed, including Remove Shorts. 21.x not tested. |
| YouTube Music 9.46.51 (forced) | 68 applied, 0 failed. |
| YouTube Music 9.51.51 (newer than supported, forced) | Fails: the Settings patch does not match, so nearly everything fails. |
| Reddit | Not tested. No trustworthy APK. |
| Pixel Camera 10.4.117 | Use third-party gallery, Add Me and Clone apply. The 11.1-only patches fail, as expected. |
| Pixel Camera 11.1.040 | Not tested here (no APK). Logan reports these work on their phone. |
| WhatsApp 2.26.49.1 (newer than supported, forced) | 8 of 10 apply. See below. |
| Facebook | Not tested (no 585.0.0.47.54 APK). Code only partly reviewed: the signature spoof answers only for the app itself. |
| Gboard | 30 of 30 unit tests pass. No networking code found in the extension. |

## Problems found

1. **WhatsApp "Black AMOLED theme" does nothing.** WhatsApp strips resource names, so the patch,
   which picks colours by name, changes none of them. It still reports success. With "App icon" also
   selected, it turns the new icon's background black.
2. **WhatsApp "View once media" fails** on 2.26.49.1: it needs 2 spare registers in setters that
   have none. All four matching setters are trivial, so it probably fails on supported versions too
   (unproven).
3. **WhatsApp "Keep deleted messages" fails** on 2.26.49.1: the method it looks for now has a
   different shape. This may only be version drift. Its "Highlight deleted messages" option does
   nothing on any version.
4. **WhatsApp "Usage data"** reports success even if its target class is missing. On 2.26.49.1 it
   found it and disabled 6 methods.

WhatsApp, checked in the patched code: Typing indicator and Freeze last seen return early from the
intended methods; Read receipts removes all four places that queue a receipt job, plus the single
send helper; Remove Meta AI reads the correct flag-id register (whether ids 7413, 8025 and 6251
still mean Meta AI is unproven).

## Prebuilt code in the Pixel Camera patches

| File | Verdict |
|---|---|
| `TomteInitHelper.dex` | All 200 methods match an assembly of `docs/pixelcamera-reference/smali/`. No networking calls. |
| Native library inside it (`libpropatcher.so`, loaded into the camera) | Code and data are byte-identical to a build of Akshayykadam/Pixel-Camera `10b75fa` `jni/propatcher/propatcher.c` with NDK 28.2.13676358, `-O3`. Only the compiler version string differs. It imports no file, network or process functions. |
| `PortraitControllers.dex`, `QuickAccessControllers.dex` | Same bytes as upstream `10b75fa`. No networking calls. They are modified Google classes with no source, so what was changed is **unverified** until compared with the 11.1.040 APK. |

Upstream has newer builds of these three files and notes further fixes. We have not taken them.
EOF
python3 -I - <<'E'
p='tools/cloud/morphe-setup.sh'; s=open(p).read()
s=s.replace('PLUGIN=2.1.2 PATCHER=2.8.2 LIBRARY=2.3.3','PLUGIN=2.3.1 PATCHER=2.9.0 LIBRARY=2.5.0-dev.2')
s=s.replace('clone() {','''# plugins.gradle.org redirects to Maven Central, which the rule above misses. Ask the mirror first.
cat > "$HOME/.gradle/init.d/central-mirror-first.gradle" <<'G'
beforeSettings { s ->
    s.pluginManagement.repositories {
        maven { it.url = 'https://maven-central.storage-download.googleapis.com/maven2/' }
        google()
        gradlePluginPortal()
    }
}
G
clone() {''',1)
open(p,'w').write(s)
