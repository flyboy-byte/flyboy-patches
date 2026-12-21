# Facebook Marketplace only: resume here

Handoff for a fresh session. Where every file came from: [FACEBOOK_PROVENANCE.md](FACEBOOK_PROVENANCE.md).
How to pull in newer upstream code: [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md).

## What it is

One Morphe patch, **Marketplace only**, on in the default selection, for Facebook
**585.0.0.47.54** (arm64-v8a or armeabi-v7a, Android 11+ `.apkm` bundle; the Android 9 bundle can't
be read by the patcher). Ported from [Hushfacebook](https://github.com/SysAdminDoc/Hushfacebook)
(GPL-3.0, read at commit `0451ad45`, Hushfacebook v0.20.0), keeping its package paths so upstream
fixes can be diffed in. Logan doesn't have the Facebook or Messenger apps installed, so there is no
"install beside Meta's apps" part.

Goal, in Logan's words: Facebook that shows only Marketplace, with login and the chat inside the
Facebook app still working ("Messenger" means that in-app chat, not the separate app), and adult
content kept out. Adult content mostly arrives through ads and the main feed, so the plan is to make
the feed unreachable and block ads, with a listing title filter as a secondary net.

## Current state

- Marketplace only, login and the in-app chat work on Logan's phone (confirmed on the first release,
  PR #11, and used since). Installed through Morphe Manager from this repo's release.
- **Tab bar** keeps only Marketplace, Notifications and the profile/menu tab; the app **opens on
  Marketplace** (`navigation/`).
- **Re-signed app fixes** (`misc/resignedtrust/`): a re-signed Facebook loses screens and push
  registration, so the patch restores trust and fixes the FBNS signer check. Without it login or
  push breaks.
- **Ads**: ad prefetch and ad telemetry blocked (`ads/prefetch`, `ads/telemetry`); sponsored
  Marketplace listings, search ads and video ads hidden by request/response hooks
  (`ads/sponsoredmarketplace`, extension `ads/MarketplaceAdFilter.java`). Added in PR #16. A missing
  anchor is logged and skipped rather than failing the build. The three hooks (ad requests, answers,
  video ads) are skipped one by one, and feed answers are checked for ads too (Flyboy addition,
  checked with a JVM harness on made-up answers, not real Facebook ones).
- **Listing title word list** (extension `MarketplaceSearchSyntax`): hides listings whose title holds
  a listed word, whole words only. Default list is in `FlyboySettings.DEFAULT_TITLE_WORDS`, editable
  in the dialog. The dialog's "Since Facebook started" section counts what the ad and title hooks
  did (in memory, main process), so they can be checked on the phone without logs. The version under
  its title is the `VERSION` constant in `FlyboyEntry.java`; bump it with the release.
- **Quiet notifications**: stops push notifications for feed videos, memories, birthdays, group and
  event activity, suggestions, likes, live videos. Push only; the list inside the Notifications tab
  is not filtered (that needs a hook found in the 585 dex).
- **Chat privacy** (off by default): hide typing indicator, hide read receipts.
- **Stop update prompts** (on by default).
- **Settings dialog** (our own, not Hushfacebook's settings screen). Opens from the launcher
  shortcut "Marketplace settings", or by **long-pressing the screen title** (Logan uses the Niagara
  launcher, which hides shortcuts). Settings are stored in `flyboy_settings.properties` in the app's
  files, a plain file so every Facebook process reads the same values. Code: extension
  `settings/FlyboyEntry.java`, `FlyboySettings.java`, patch `settings/FlyboySettingsPatch.kt`.
- Never depend on Hushfacebook's `SettingsPatch`; it pulls in about 32k lines. The `shim/` package
  stands in for its logger and hook status.

## Open items and what's needed

1. **Refine particular screens.** Logan said he'd send screenshots of the screens he wants changed.
   Nothing is queued until he does; ask for them first.
2. **Phone-verify the newer pieces.** Sponsored-listing and search-ad hiding, the title word list,
   quiet notifications, chat privacy and update-prompt hooks were compile-checked only. No 585 APK
   exists in the build environment (APK hosts are blocked by its network settings), so the anchors
   are untested against real code. Ask Logan whether ads still show and whether anything misbehaves,
   then read the patch log (`patchLog`). A failed hook writes a warning with "skipped:" (or "goes on
   with the N of M" for prefetch and telemetry). A working ad patch writes "Hide sponsored
   Marketplace listings: hooked the ..." four times (requests, answers, two video drawers).
3. **In-tab notification list** is not filtered (see above). Needs a hook found in the 585 dex.
4. **Audience Network ads** were skipped on purpose; revisit only if ads still leak.
5. **Not ported**: Hushfacebook's feed prefetch guard, FamilyLinkHandoff, install-beside, its other
   patches. Port them only if Logan asks.
6. **When Facebook moves past 585**, anchors may break. Diff upstream against the pinned commit
   (provenance file), update `AppCompatibilities.kt`, rebuild, retest.

## Working notes

- Every push to `main` publishes a release. Logan tests through releases installed in Morphe Manager,
  so ask before merging; he merges by saying "merge" or "build it".
- Releases are named `v<version>` from `gradle.properties`. Bump `version` there **and** in
  `patches-bundle.json` together (`version` plus the `patches-<version>.mpp` in `download_url`), or
  Manager's download 404s.
- No local build in the cloud environment. Push a `claude/**` branch; `branch-build.yml` runs
  `:patches:buildAndroid` as the compile check. A Maven Central HTTP 429 in the Gboard JUnit step is
  harmless; re-run the job.
- Keep upstream's file headers (GPL-3.0), add a "Modified for Flyboy Patches" line when changing a
  ported file, and record new ported files in `FACEBOOK_PROVENANCE.md`. Credit is in `NOTICE`.
- Ported files keep upstream paths on purpose; resist restructuring them.
