# Flyboy Patches

Personal patch bundle for YouTube, YouTube Music, Reddit, Gboard, Facebook, WhatsApp and Pixel Camera, forked from
[Morphe Patches](https://github.com/MorpheApp/morphe-patches) (itself based on
[ReVanced](https://github.com/ReVanced)).

This is an independent, modified version and is **not** the official Morphe
project. It is not affiliated with or endorsed by Morphe.

## Changes from upstream
- Rebranded bundle metadata (name, author, source).
- Gboard: **Typing capture (local)** patch (`patches/.../gboard/capture/`, extension in `extensions/gboard/`). Off by default. Logs masked typing statistics on the phone only; see below.
- Facebook: **Marketplace only** patch for 585.0.0.47.54 (arm64-v8a or armeabi-v7a, Android 11+ `.apkm`), ported from [Hushfacebook](https://github.com/SysAdminDoC/Hushfacebook). Keeps the Marketplace, Notifications and profile tabs and opens on Marketplace. Long-press the screen title for its settings. Resume/handoff: `docs/FACEBOOK_RESUME.md`; code origin: `docs/FACEBOOK_PROVENANCE.md`.
- WhatsApp: 10 patches for 2.26.42 to 2.26.48.72, ported from [MightyMichs-Patches](https://github.com/mich111discord/MightyMichs-Patches), with typing, last seen, view once and Meta AI rewritten on [WaEnhancer](https://github.com/Dev4Mod/WaEnhancer)'s lookups. **All off by default and not yet tested on a phone. A patched WhatsApp can get your number banned: use one you can lose.** See `docs/WHATSAPP_RESEARCH.md` and `docs/WHATSAPP_DECISIONS.md`.
- Pixel Camera: **Use third-party gallery** (the thumbnail opens your default gallery, e.g. Ente, instead of Google Photos) and **Run Add Me without the EdgeTPU** from [Gamer92000/pixelcamera-patches](https://github.com/Gamer92000/pixelcamera-patches), for 11.1.040 and 10.4.117 (11.3 experimental); plus Camera Looks, Quick Access, Creator Suite, Portrait fix and a clone patch from [matteomorganti/pixel10pro-camera-patches](https://github.com/matteomorganti/pixel10pro-camera-patches) (via [Akshayykadam/Pixel-Camera](https://github.com/Akshayykadam/Pixel-Camera)), 11.1.040 only. How to patch and what came from where: `docs/PIXELCAMERA.md`.
- Custom additions live in `patches/src/main/kotlin/app/morphe/patches/youtube/custom/`.
- Full change history is in the Git log.

The upstream patch list is kept in `docs/UPSTREAM_README.md`.
Where each app's code comes from, and how to sync with Morphe, Hushfacebook, MightyMichs-Patches
and WaEnhancer later, is in `docs/UPSTREAM_SYNC.md`.

## 🧩 Build your own patches with Claude

This repo ships **[Morphe Patch Builder](.claude/skills/morphe-patch-builder)**, a Claude skill
that helps anyone make Morphe patches, even with no experience. Tell Claude the app and what you
want changed; it searches **every public Morphe bundle** (800+ bundles, 18,000+ patches) for
existing work, reads the source, and builds your patch from the best pieces, with credit. When an
app has never been patched, it works out how the app was built (Kotlin, React Native, Flutter,
webview, Unity…) and learns from apps built the same way.

- **Install and examples:** [skill README](.claude/skills/morphe-patch-builder/README.md)
- **Search the catalog yourself:** `python3 .claude/skills/morphe-patch-builder/scripts/catalog.py app "pixel camera"`
- **Raw catalog data:** the [`catalog`](https://github.com/flyboy-byte/flyboy-patches/tree/catalog)
  branch, refreshed daily from [morphe-patches.software](https://morphe-patches.software)
- **Working in this repo with an AI:** start from [`CLAUDE.md`](CLAUDE.md) and
  [`docs/PROCESS.md`](docs/PROCESS.md)

## License
GPLv3 with the additional Section 7 terms from the upstream project.
See [LICENSE](LICENSE) and [NOTICE](NOTICE). Both must stay with any copy
you distribute, and the "Morphe" name and logos may not be used for this fork.

## Gboard typing capture (prototype)
Pin Gboard `18.5.4.993608717-release-arm64-v8a` (original APK from a source you trust). Select
**Typing capture (local)** together with **Clone app** so the patched copy installs beside Play Gboard.
The log is in the clone's no-backup private storage (`no_backup/capture/cap-YYYYMMDD.jsonl`) and is
kept 14 days. It skips password, email, URL, number, name, address and incognito fields, and stores
derived values only: gap buckets for keys and deletes, word lengths, autocorrect kept/changed with edit
distance, autocorrect undos, per-field typed/deleted counts and the app package and category. No letters, key
identities or exact timings are written, numbers are never logged as words, and
timestamps are rounded to the second. **Record taps** (off by default) adds which keyboard half each
press landed on. **Word samples** (off by default) saves typed and corrected words for autocorrect fixes
and undos only, when the result is one of ~5,100 common dictionary words, kept 7 days in
`words-YYYYMMDD.jsonl`. The **Typing capture** screen has a summary, **Export to Downloads now**
(`Downloads/gboard-capture/`), Pause, optional hourly auto-export and Delete all. Only use it on a phone
whose owner knows it is running. Status: runs on a Pixel 9 (GrapheneOS) since 2.11.0. Decisions: `docs/GBOARD_DECISIONS.md`; resume/handoff: `docs/GBOARD_RESUME.md`; research: `docs/GBOARD_RESEARCH.md`.
