# Upstreams and how to sync with them

**Start with [PROCESS.md](PROCESS.md)** for the overall workflow and change log.

Flyboy Patches pulls code from several outside projects. None of them is a Git parent of this repo:
each was copied in at a known commit. This page lists those commits and how to bring in newer
upstream work later.

## Where each app's code comes from

| App | Source | Pinned at | Local notes |
|---|---|---|---|
| Whole repo, YouTube, YouTube Music, Reddit, shared code, build | [MorpheApp/morphe-patches](https://github.com/MorpheApp/morphe-patches) (GPL-3.0 + NOTICE terms) | `49148694a` (v2.7.0, 2026-12-22); imported at `6cad6cf` (v2.4.0) on 2026-12-01, synced to v2.5.0 (12-11), v2.6.0 (12-21), v2.7.0 (12-23) | [UPSTREAM_README.md](UPSTREAM_README.md) is upstream's patch list |
| Instagram (459.0.0.47.68) | [SysAdminDoc/HushGram](https://github.com/SysAdminDoc/HushGram) (GPL-3.0) | `ca71fd0` (audited past v0.0.26, 2026-12-23) | [INSTAGRAM_PROVENANCE.md](INSTAGRAM_PROVENANCE.md), [INSTAGRAM_RESEARCH.md](INSTAGRAM_RESEARCH.md) |
| X / NewX (12.45.1–12.48.1) | [crimera/piko](https://github.com/crimera/piko) (GPL-3.0) | `969c49f` (2026-12-23) | [X_PROVENANCE.md](X_PROVENANCE.md), [X_RESEARCH.md](X_RESEARCH.md) |
| Snapchat (14.37.0.56, 14.33.1.0) | [josselinonduty/morphe-patches](https://github.com/josselinonduty/morphe-patches) (GPL-3.0) | `e010746` (v1.6.0, 2026-12-25) | `patches/.../snapchat/`, `extensions/snapchat/` (Chat-only standalone subset, SQL contact + shortcut-bar filters, AMOLED, all off by default) |
| Pinterest (14.39.0–14.47.0) | [browzomje/browzomje-patches](https://github.com/browzomje/browzomje-patches) (GPL-3.0) | `1f8e480` (2026-12-23) | `patches/.../pinterest/`, `extensions/pinterest/` (privacy, ad-view & offline link stripper, all off by default) |
| YouTube: Remove Shorts | written here | n/a | `patches/.../youtube/custom/removeshorts/`; hide-Shorts options default on; upstream's "Open Shorts in regular player" and "Skip live Shorts" patches removed; decisions in [YOUTUBE_DECISIONS.md](YOUTUBE_DECISIONS.md) |
| Gboard: Typing capture (local) | written here (no upstream) | n/a | `patches/.../gboard/capture/`, `extensions/gboard/`; design notes in flyboy-byte/tokalot `tools/gboard-capture-mod/`; README section |
| Facebook: Marketplace only (591.1.0.61.56, 589.0.0.103.55, 585.0.0.47.54) | [SysAdminDoc/Hushfacebook](https://github.com/SysAdminDoc/Hushfacebook) (GPL-3.0) | `f8bd341` (audited past v0.29.0, 2026-12-24) | [FACEBOOK_PROVENANCE.md](FACEBOOK_PROVENANCE.md), file by file |
| WhatsApp (2.26.42 to 2.26.49.97) | [mich111discord/MightyMichs-Patches](https://github.com/mich111discord/MightyMichs-Patches) (GPL-3.0) | `d0b63e4` (v1.25.0, 2026-12-24; KeepDeletedMessages 5-param port) | [WHATSAPP_RESEARCH.md](WHATSAPP_RESEARCH.md), [WHATSAPP_DECISIONS.md](WHATSAPP_DECISIONS.md) |
| Pixel Camera: gallery, Add Me | [Gamer92000/pixelcamera-patches](https://github.com/Gamer92000/pixelcamera-patches) (GPL-3.0-or-later) | `8d45074` (v1.0.4, 2026-07-26) | [PIXELCAMERA.md](PIXELCAMERA.md) |
| Pixel Camera: 11.1 gallery gate, Looks, Quick Access, Creator Suite, Portrait, Photo saving, clone | [matteomorganti/pixel10pro-camera-patches](https://github.com/matteomorganti/pixel10pro-camera-patches) (GPL-3.0), originally [Akshayykadam/Pixel-Camera](https://github.com/Akshayykadam/Pixel-Camera) | `7c1dbf8` (v0.1.0, 2026-11-25) | [PIXELCAMERA.md](PIXELCAMERA.md) |
| WhatsApp anchors | [Dev4Mod/WaEnhancer](https://github.com/Dev4Mod/WaEnhancer) (GPL-3.0) | `63808526` (1.7.1-63808526, 2026-12-18) | `patches/.../whatsapp/WaAnchors.kt` header (anchors verified unchanged vs 1.7.0) |

Build versions at the time of writing: `morphe-patcher` 2.9.0 and `morphe-patches-library` 2.5.0-dev.3
(`gradle/libs.versions.toml`, now published under `io.github.morpheapp`), Gradle plugin
`software.morphe.patches` 2.3.1 (`settings.gradle.kts`), bundle version 2.30.0 (`gradle.properties`).

When you sync, update the "Pinned at" column here and the commit in the relevant file header or
provenance doc, in the same PR.

## Syncing Morphe (YouTube, YT Music, Reddit, shared code)

The fork was imported as a single commit, so `git merge` with upstream would see unrelated
histories. Port upstream's *changes since our base* instead:

```sh
git remote add morphe https://github.com/MorpheApp/morphe-patches
git fetch morphe --tags
# What changed upstream since our base:
git diff --stat 49148694a <new-upstream-tag>
# Apply those changes as a 3-way patch onto a new branch:
git checkout -b claude/morphe-sync-<tag> origin/main
git diff 49148694a <new-upstream-tag> -- . ':!.github' ':!README.md' ':!patches-bundle.json' ':!patches-list.json' ':!gradle.properties' ':!CHANGELOG.md' ':!docs' ':!*.DS_Store' | git apply -3
```

Notes from the v2.5.0 sync: the diff touched ~1650 files; `git apply` aborts on a file both sides deleted (`interaction/shorts/SkipLiveShortsPatch.kt`) and on `.DS_Store`, so exclude those paths. Only two files conflicted, `Settings.java` and `HideShortsComponentsPatch.kt`; re-take upstream's version and reapply the Shorts edits described in YOUTUBE_DECISIONS.md. On v2.6.0 (~1940 files) only `HideShortsComponentsPatch.kt` conflicted: upstream added a toggle to the Shorts feed category that the fork removes.

Then resolve conflicts. Places where Flyboy differs from upstream and must be kept:

- `.github/workflows/`: upstream's workflows were replaced by `build.yml` (release on push to
  `main`) and `branch-build.yml` (build and Gboard unit tests on `claude/**` and PRs). Don't take
  upstream's.
- `README.md`, `patches-bundle.json`, bundle name/author/source metadata (rebranded; the bundle
  has no `public_key` so Morphe Manager accepts the unsigned bundle).
- `gradle.properties` `version`: keep ours and bump it.
- YouTube Shorts: Remove Shorts patch, default-on hide options, removed Shorts patches.
- Everything under `gboard/`, `facebook/`, `whatsapp/`, `util/` files listed in
  FACEBOOK_PROVENANCE.md, and their extensions.
- `NOTICE` (Morphe's text must stay; Facebook and WhatsApp sections are added).

If upstream bumps `morphe-patcher` or `morphe-patches-library`, take the bump and expect API
changes in the Facebook and WhatsApp code (e.g. fingerprint/filter signatures, `returnEarly`).
The branch CI build is the check. Refresh `docs/UPSTREAM_README.md` from upstream's README.

## Syncing WhatsApp for a new WhatsApp version

WhatsApp ships every week or two, and R8 renames classes each time. The patches rely on log-string
anchors, which usually survive, but must be re-checked:

1. **See what WaEnhancer changed.** Compare our pin with its latest release:
   `https://github.com/Dev4Mod/WaEnhancer/compare/88f9e7d...<new-tag>` and look at
   `app/src/main/java/com/wmods/wppenhacer/xposed/core/devkit/Unobfuscator.kt` and
   `features/privacy/{TypingPrivacy,FreezeLastSeen,ViewOnce}.kt`. If a lookup's string or steps
   changed (`loadGhostModeMethod`, `loadFreezeSeenMethod`, `loadViewOnceMethod`,
   `loadFMessageClass`, `loadMessageKeyField`, the Meta AI flag ids), mirror it in `WaAnchors.kt`
   / the patch, and update the commit in its header.
2. **Check MightyMichs-Patches** for new targets or fixes to Keep deleted messages, Read receipts
   and Usage data: compare `3ec12a4...<new>` under
   `patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/`. Port only fixes that anchor on
   something that survives obfuscation (see the table in WHATSAPP_RESEARCH.md). Don't take back the
   dropped patches, and never the force-update bypass.
3. **Check the anchors against the new APK.** The strings to look for:

   | Patch | Must find |
   |---|---|
   | Typing indicator | `HandleMeComposing/sendComposing` |
   | Freeze last seen | `presencestatemanager/setAvailable/new-state` |
   | View once media | `INSERT_VIEW_ONCE_SQL`, `FMessage/getSenderUserJid/key.id` |
   | Remove Meta AI | `Unknown BooleanField` (and flags 7413, 8025, 6251 still mean Meta AI) |
   | Read receipts | `ReadReceipts/sendReceiptForIncomingMessage ignoring key=`, class `com.whatsapp.messaging.receipts.jobqueue.job.SendReadReceiptJob` |
   | Keep deleted messages | `msgstore/revoke: Failed to re-insert revoked message:` |
   | Usage data | class `WAFalcoLoggerImpl` with `logFalcoEvent` / `triggerUpload` / `bumpHealthCounter` |

   The four WaEnhancer-based patches and Keep deleted messages stop the build if an anchor is
   missing, so patching the APK in Morphe Manager is itself a test. The loose ones log a count.
4. **Add the version** to `targets` in `WhatsAppCompatibility.kt` (mark it `isExperimental = true`
   until it has been run on a phone), bump `version` in `gradle.properties` and the version and
   `download_url` in `patches-bundle.json`.

## Syncing Facebook

Same idea against Hushfacebook: compare `0451ad4...<new>` and port fixes file by file using the
table in FACEBOOK_PROVENANCE.md (paths match upstream on purpose). Hushfacebook targets one
Facebook version at a time; when it moves to a new one, the Marketplace only patch moves with it.

## Building and releasing

- `main` is published: every push to `main` (each merged PR) builds and creates a GitHub release
  named after `version` in `gradle.properties` (`v2.19.0`; a repeat build gets `-<run number>`).
  Morphe Manager reads `patches-bundle.json` on `main`, which points at
  `releases/latest/download/patches-<version>.mpp`. A commit message containing `[skip ci]` skips
  the release (used for docs-only commits).
- Work goes on `claude/...` branches; `branch-build.yml` builds them (no release) and uploads the
  `.mpp` as an artifact. Open a PR, merge when green.
- Release habit: ship early, off by default when untested, and iterate from phone feedback.

## Limits of the cloud build environment

Claude cloud sessions on this repo could not reach `maven.pkg.github.com` (Morphe's package
registry), GitHub release downloads, or APK mirror sites. So:

- Don't try to build locally there; push to a `claude/**` branch and read the branch-build CI result.
- An APK (WhatsApp, Facebook, Gboard) has to be supplied by Logan, e.g. uploaded to the session.
- The build needs `GITHUB_TOKEN` with `packages: read` to fetch Morphe's packages; CI has it.
