# How we run this fork: start to finish

The playbook for working on Flyboy Patches: how we took a published patch set and made our own, and
how to keep it updated. Per-app details live in the other `docs/` files; this file links them.
Last updated: 2026-12-23.

## 1. Taking a published patch set and making it ours (done once, 2026-12-01)
1. **Copy the whole upstream repo.** We cloned
   [MorpheApp/morphe-patches](https://github.com/MorpheApp/morphe-patches) at a stable tag
   (v2.4.0), removed its git history, and committed it as our first commit. The pinned commit is
   recorded in [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md); every later sync starts from it.
2. **Rename and credit.** Upstream is GPLv3 with Section 7 terms: keep `LICENSE` and `NOTICE`, say
   the fork is modified and unofficial, and don't use the "Morphe" name or logos. We changed the
   bundle name, author and source in `patches/build.gradle.kts` and `settings.gradle.kts`, wrote our
   own `README.md`, and kept upstream's at `docs/UPSTREAM_README.md`. Internal packages stay
   `app.morphe.*`; renaming them is risky and nobody sees them.
3. **Put our changes in their own places.** New patches go in their own folders
   (`patches/.../youtube/custom/...` and the per-app folders), so an upstream update rarely
   conflicts with them. When we must change an upstream file, we keep the edit small and list the
   file in that app's decisions doc, so it can be re-applied after a sync.
4. **Remove upstream patches that fight ours** (for YouTube: "Open Shorts in regular player").
   See [YOUTUBE_DECISIONS.md](YOUTUBE_DECISIONS.md).
5. **Replace upstream's automation.** We deleted Morphe's workflows (translations, issue bots,
   signed releases) and added our own: `build.yml` builds and releases on every push to `main`;
   `branch-build.yml` builds and tests other branches without releasing.
6. **Point Morphe Manager at our releases.** `patches-bundle.json` is the file Manager reads from
   the repo. It must point at our own `.mpp` and must have no `public_key` field (our releases are
   unsigned; an empty key makes Manager refuse them).
7. **Add the source on the phone:** Manager → Sources → **+** →
   `https://github.com/flyboy-byte/flyboy-patches`. The card must say **Flyboy Patches**.

## 2. Updating to a new upstream release
1. **Check what's new.** Look at upstream's releases page or `git tag` for the newest stable
   `vX.Y.Z` (skip `-dev` tags). Note the release date, new features, and the YouTube versions it
   targets (`patches/.../youtube/shared/Constants.kt`).
2. **Make a branch** (`claude/morphe-sync-vX.Y.Z`). Never sync straight onto `main`.
3. **Apply upstream's changes** with the 3-way method in [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md):
   diff from our pinned upstream commit to the new tag, excluding our own files, and
   `git apply -3`. Exclude paths that both sides deleted, and `.DS_Store` files.
4. **Fix conflicts by re-taking upstream's file and re-applying our edit**, using the file lists in
   the app decisions docs. On v2.5.0 only `Settings.java` and `HideShortsComponentsPatch.kt`
   conflicted.
5. **Check for new upstream patches or settings that undo ours** (for YouTube: anything new that
   plays Shorts or adds Shorts toggles).
6. **Bump the version** in `gradle.properties` and in `patches-bundle.json` (the version and the
   `.mpp` file name in `download_url` must match).
7. **Push the branch and read the build.** If it fails, read the log:
   `gh api repos/flyboy-byte/flyboy-patches/actions/jobs/<job id>/logs`, then search for
   lines starting with `e:`. Library bumps can break our own code; fix it on the branch.
8. **Update the docs:** the new pin in UPSTREAM_SYNC.md, the status in the app decisions docs, and
   any new gotcha here.
9. **Merge with a pull request** (REST API, since `gh pr create` doesn't work from Claude sessions:
   `gh api repos/flyboy-byte/flyboy-patches/pulls -f title=... -f head=... -f base=main`). The merge
   builds and publishes the release.
10. **Patch on the phone** (section 4) and test.

## 3. Docs-only changes
Put `[skip ci]` in the commit or pull-request title, so no build or release runs.

## 4. Patching on the phone (Morphe Manager)
1. Use a clean YouTube APK from Google, at a version the bundle supports. Never re-patch an APK
   that was already patched.
2. **Select patches from Flyboy Patches only.** Turn off the official Morphe Patches source (or
   deselect every one of its patches). Our bundle already contains all of Morphe's patches; mixing
   the two makes the branding patch run twice and fail with "Provided APK is already modified with
   Morphe patches (File already exists: MORPHE_BRANDING.TXT)". The Manager then names a different
   patch as failed (for example Casting), because it depends on Settings, which depends on branding.
3. Make sure Remove Shorts is on, patch, install.
4. If an old patched install is on the phone, clear its data once, so saved "off" Shorts settings
   don't carry over.

## 5. Adding a new app or feature: use the skill
Use the `morphe-patch-builder` skill (`.claude/skills/morphe-patch-builder/`; root `CLAUDE.md`
points AI sessions to it). It searches the community catalog for every existing patch for the
app or feature (`scripts/catalog.py app|search|stack|bundle`), falls back to similar apps by tech
stack when nobody has patched the app, and follows the research → decisions → port → provenance
method used for Gboard, Facebook and WhatsApp. The catalog is mirrored daily to the `catalog`
branch by `catalog-sync.yml`. The skill folder is self-contained, so it can be shared and
imported on its own (see its README).

## Log
| Date | What happened |
|---|---|
| 2026-12-01 | Forked Morphe Patches v2.4.0, added Remove Shorts, first release `build-1`. Fixed `patches-bundle.json` (pointed at Morphe's file, then an empty `public_key` blocked installs). |
| 2026-12-01 to 12-10 | Other sessions added Gboard, Facebook and WhatsApp patches (releases up to v2.19.0). |
| 2026-12-11 | Synced to upstream v2.5.0 on a branch; added YOUTUBE_DECISIONS.md. |
| 2026-12-12 | Branch build failed: patcher 2.8.2 moved `addInstructionsAtControlFlowLabel` to `app.morphe.patcher.util`; fixed two Facebook imports. Merged PR #21, released v2.20.0. |
| 2026-12-12 | Patched YouTube 21.35.448 on a Pixel 9 (Android 17, Manager 2.11.0). First try failed from mixing Flyboy and official Morphe patches; worked with Flyboy only. Shorts removal confirmed working by Logan. |
| 2026-12-16 | Added Pixel Camera patches (gallery for Ente, Add Me, 11.1 feature backports) from Gamer92000 and matteomorganti; see PIXELCAMERA.md. Released v2.21.0. |
| 2026-12-16 | Added CLAUDE.md, the morphe-patch-builder skill and the daily catalog mirror (`catalog` branch). |
| 2026-12-16 | v2.21.0 Camera Looks failed on a Pixel 9 (Manager 2.11.0, patcher 2.9.0): `invoke-static {v25}` is invalid, the 35c form only reaches v0 to v15. Hooks whose register is picked at patch time now use `invoke-static/range`. Released v2.21.1. Expect more such fixes: the 11.1 patches had never run on a device. |
| 2026-12-21 | Synced to upstream v2.6.0 on a branch (`morphe-patcher` 2.9.0). Version 2.22.0. Not yet phone tested. |
| 2026-12-23 | Added CI checks, upstream drift watch, `apk_xray.py`, `smoke_test.sh` (PR #35). Synced to upstream v2.7.0 (`morphe-patches-library` 2.5.0-dev.3) and added experimental standalone Instagram (459.0.0.47.68) and X/NewX (12.45.1–12.48.1) patches. Version 2.23.0. |
| 2026-12-23 | Merged WhatsApp `Share multiple photos` (`2.26.49.97`, recommended target + real signing certs + `APKM` type) and hardened WhatsApp patches. Version 2.24.0. |
| 2026-12-23 | Added `Clone WhatsApp` patch (`com.whatsapp.morphe`, rewrites manifest + hardcoded `com.whatsapp` Intent/ComponentName/provider/permission strings). Version 2.25.0. |
| 2026-12-23 | Fixed `Clone WhatsApp` `SecurePendingIntent` crash in `RegisterPhone` (and `MediaProvider` authority) by rewriting the `APPLICATION_ID` getter (`LX/00X;->A00`). Version 2.25.1. |
| 2026-12-23 | Pixel 9 test of `v2.25.1` (`Clone WhatsApp` + `Share multiple photos`) reached SMS verification; server rejected re-signed clone (*"Something is wrong with your version of WhatsApp"*). Logged full state in `WHATSAPP_RESUME.md`. |
| 2026-12-23 | Rebased Facebook on `Hushfacebook` `v0.29.0` (591/589/585, themed/local/highlights Marketplace ad filters, 5th update-prompt hook, 586+ read-receipts & 587/588 start-tab anchors). Expanded X/NewX productivity (`Hide For You tab`, `Hide ads & timeline slop`, `Remove share tracking`) and Instagram anti-slop (`Hide Reels tab`, `Hide Reels & suggested slop in feed`, `Hide Explore grid`, `Hide Threads banner`, `Remove advertising ID`) with tiny standalone extensions. Verified `WaEnhancer` `1.7.1` anchors unchanged; audited & skipped `MightyMichs` `v1.24.0` (`HideTyping.kt` regression). Version 2.26.0. |
| 2026-12-23 | Added Instagram `Start Home on Following` (defaults Home to Following and strips For You from picker) + adult/slop word helper; Facebook Marketplace fake/stand-in price filter (`$1`, `$123`, `$1234`, `$1111`, `$999999`), free-listing toggle (respecting searches asking for free), and blocked seller ID list; X/NewX `Hide Grok, Spaces, and Communities tabs` and `hasAiGeneratedDisclosure=true` filtering in timeline slop. Version 2.27.0. |
| 2026-12-23 | Audited all 7 `check_repo.py` dynamic-register warnings: added missing `v15` guard in Facebook `HideSponsoredMarketplaceListingsPatch.kt` (`handTheTextOver`; the other 6 were already guarded or replaced existing 35c invokes). Cleaned up `StartOnFollowingPatch.kt` warning. Added JUnit unit tests for Instagram & X `ProductivityFilter` helpers in CI (`branch-build.yml`). Scouted Snapchat (`josselinonduty/morphe-patches`, 14 patches, `14.37.0.56` — Chat-only while keeping friends' stories in Chat) and noted Pinterest (74 patches across 7 bundles) for later. Version 2.27.1. |
| 2026-12-23 | Ported standalone **Snapchat** Chat-only patches from `josselinonduty/morphe-patches` (`ec7f936`, `v1.5.0`, `14.37.0.56` & `14.33.1.0`, `extensions/snapchat.mpe`, no settings UI bloat, all off by default with ban warning): Remove Stories/Discover tab (friends' story rings in Chat stay viewable), Spotlight, Map, Games, Hide My AI & Team Snapchat, Start on Chat, Disable ads & location, Spoof Snapchat signature. Added **Reddit** anti-slop defaults in `extensions/reddit/.../Settings.java` (adult/slop keyword regex, hide For You tab, Communities shelf, Answers/Ask AI, People also search for, auto-refresh off). Version 2.28.0. |
| 2026-12-23 | Excluded non-English `addresources-json/**` from `patches/build.gradle.kts` `processResources` (English default `addresources/values/` kept intact; ~6 MB smaller `.mpp` download). Version 2.28.1. |
| 2026-12-23 | Added standalone **Pinterest** privacy & ad-blocking suite from `browzomje/browzomje-patches` (`1f8e480`, `14.39.0–14.47.0`, `extensions/pinterest.mpe`, offline link stripper, `UrlStripperTest` in CI, all off by default): Disable AppsFlyer, Google Engage (manifest + worker), third-party trackers (AdMob, Bugsnag, Firebase, Privacy Sandbox, `AD_ID`), Neutralize ad ID, Hide ad views, Sanitize shared & copied links. Trimmed `libass-jni` ABIs to `arm64-v8a` only (Pixel 9; ~1.5 MB smaller). Version 2.29.0. |
| 2026-12-23 | Added **Pinterest** `Hide sponsored and AI-labeled Pins` feed filter (`PinDetector.java` using version-proof Gson `@SerializedName` reflection, keeping viewer-owned Pins; `PinDetectorTest` added to CI). Audited `Hushfacebook` (`f8bd341`) and `HushGram` (`ca71fd0`) HEAD commits — all commits past `v0.29.0`/`v0.0.26` were Reels/Stories/Chat-reels/report changes with zero Marketplace/Home deltas needed. Version 2.30.0. |
| 2026-12-23 | Fixed YouTube `Captions` patch crash (`Missing nekocap-ass/lib/armeabi-v7a/libass.so` on Pixel 9 fat APK with `Libraries: kept`): `NekoCapAssResources.kt` now skips ABIs omitted from the arm64-only bundle instead of throwing. Version 2.30.1. |
| 2026-12-23 | Added 4 standalone **X (NewX)** productivity & privacy patches adapted from `crimera/piko` (zero settings UI / piko-library): `Filter posts by keyword` (`blockedKeywords` patch option, whole-word + phrase matching, `getPostText` stub), `Open canonical URLs` (skips `t.co` via static `UrlEntity` helpers + `resolveCanonicalCardUrl` for cards), `Hide new posts pill`, and `Hide Grok button in drawer`. Decoupled `newXTimelineHookPatch` so `Hide ads and timeline slop` and `Filter posts by keyword` toggle independently. Version 2.31.0. |
| 2026-12-23 | Added in-app **Flyboy X Settings** menu (`FlyboyXSettings.java` + `FlyboyXEntry.java` + `NewXSettingsMenuPatch.kt`, modeled on Facebook's `FlyboyEntry`: launcher shortcut `"X settings"` + long-press top header, zero manifest/resource edits). Converted all 11 X patches to live runtime toggles (only patched hooks appear in the menu); **Grok tab and Grok drawer button default to visible** so Grok bot stays accessible and can be toggled off/on anytime. Added live-editable keyword list + Restart X button. Version 2.32.0. |
| 2026-12-24 | Converted **Flyboy Patches** into a **pure companion bundle** designed to run side-by-side with official Morphe Patches (zero `MORPHE_BRANDING.TXT` or extension collision, massive size drop). Removed duplicated upstream `all/`, `music/`, `reddit/`, `youtube/`, `shared/*` (kept `AppCompatibilities.kt`), `extensions/{all,assistant,music,reddit,shared,shared-youtube,youtube}`, upstream resources (kept Pixel Camera's 3 `.dex` files), and `addResourcesJson`/`libassResources` Gradle tasks. Replaced YouTube Shorts removal with 2 standalone zero-extension patches that stack cleanly with official Morphe: `Remove Shorts` (`ShortsPlaybackIntent` `return-void`, 21.20+ & legacy fallback) and `Hide Shorts shortcut & widget` (idempotent XML edit). Version 3.0.0. |
| 2026-12-24 | Added privacy-respecting **Snapchat** upgrades after Pixel 9 login verification: `AMOLED dark theme` (ported from `josselinonduty/morphe-patches`, native + Valdi true OLED black), `Hide My AI & Games chat pills` (`UiChatPills.java`, scoped to top horizontal chip bar), and hardened `UiChatList` whitespace matching. Skipped screenshot/replay bypasses to preserve sender privacy expectations and reduce ban risk. Version 3.1.0. |
| 2026-12-24 | Fixed Snapchat `Hide My AI & Games chat pills` patch failure on `14.37.0.56` (`MainActivity.onCreate(Bundle) not found`): now overrides `onCreate(Bundle)` on `MainActivity` when inherited from its superclass. Version 3.1.1. |
| 2026-12-24 | Upgraded standalone YouTube `Remove Shorts` (`extensions/flyboy-youtube.mpe`, `app.morphe.extension.flyboy.youtube.ShortsKiller` + `ShortsRules`) to **gut Shorts automatically** with zero Morphe settings toggling needed: blocks playback (`ShortsPlaybackIntent`), hides the bottom-bar Shorts tab (`PivotBar` `TAB_SHORTS`/`TAB_SHORTS_CAIRO`), and removes Shorts shelves/grids/carousels from Home, Search, Subs, Channel & History via Litho `EmptyComponent`. Added `ShortsKillerTest` to CI. Version 3.2.0. |
| 2026-12-24 | Fixed Snapchat `Hide My AI & Games chat pills` launch crash (`LinkageError: MainActivity.onCreate(Bundle) overrides final method in ScopedFragmentActivity`) on `14.37.0.56`: hooks the declaring `onCreate(Bundle)` via `superclassChain(MAIN_ACTIVITY)` instead of overriding it, guards `UiChatPills.watch(Activity)` to `com.snap.mushroom.MainActivity`, and defers `getDecorView()` until after `onCreate` completes. Version 3.2.1. |
| 2026-12-24 | Fixed YouTube Shorts still appearing in Search (`Remove Shorts`): added lazy `ShortsKiller$ElementBytes` protobuf buffer inspection (`UpbMessage.jniEncode`) for generic Search/feed cards (`compact_video.e`, `video_lockup_with_attachment.e`, `video_card.e`, `lockup.e`, `horizontal_shelf.e`) checking `/frame0.jpg` & `/oar*.jpg` with `/mqdefault.jpg` regular-video guard, plus exact length-prefixed `"Shorts"` header check on `shelf_header.e`. Also hooked the last `RETURN_OBJECT` before `"Element missing correct type extension"` and overwrote the return register instead of adding an extra `return-object` so Flyboy and official Morphe `LithoFilterPatch` both execute regardless of patch order. Version 3.2.2. |
| 2026-12-24 | Moved Libre 3 Wear OS watch docs, scripts, and 51 MB patched test zip out of this public repo into private `flyboy-byte/extraction` (`docs/LIBRE3_*.md`, `tools/libre3-watch/`). `[skip ci]` |
| 2026-12-26 | **Snapchat** ported `josselinonduty/morphe-patches` `v1.6.0` SQL contact filter (`ContactFilter.java` + `RemoveContactsPatch.kt`, removing My AI & Team Snapchat from Chat/New Chat/Send To/Search while preserving groups and single lookups) and shortcut-bar data-model filter (`ShortcutBarFingerprint` + `UiChatList.filterShortcuts`, replacing the `onCreate` view-tree scanner in `HideChatPillsPatch.kt`). Fixed `UiChatList` false warning for `friendDisplayName:`. Added `ContactFilterTest` to CI. **WhatsApp** ported `MightyMichs` `v1.25.0` 4/5-parameter revoke `apply` matcher in `KeepDeletedMessages.kt`. Synced `README.md` (`~2.1 MB` companion bundle, accurate 65-patch counts). Version 3.3.0. |

## Current position (end of 2026-12-23 session)
- **Live release:** `Flyboy Patches v2.30.0` (`patches-2.30.0.mpp`, **17.38 MB**, English-only, `arm64-v8a` `libass.so`). Penguin icon live in `patches-bundle.png` and README.
- **Apps covered (11):** YouTube, Gboard, Facebook Marketplace, Reddit (anti-slop defaults), YouTube Music, Pixel Camera, WhatsApp, Instagram (9 patches), X/NewX (7 patches), Snapchat (10 Chat-only patches, clone sig fix), Pinterest (7 patches incl. sponsored/AI Pin feed filter).
- **CI unit tests (`branch-build.yml`):** Gboard (`CaptureGuardTest`, `WordTrackerTest`), Instagram (`ProductivityFilterTest`), X (`ProductivityFilterTest`), Pinterest (`UrlStripperTest`, `PinDetectorTest`).
- **Queued for Pixel 9 testing:** Facebook `589`/`591` + price/seller filters; Instagram `Start Home on Following` + anti-slop; X `Hide Grok/Spaces/Communities` + AI-disclosed filter; Snapchat Chat-only (test account only, `APKM`); Pinterest privacy + sponsored/AI Pin filter.
- **Parked / preferences:** Instagram caption-word hook needs a clean `459` APK (`caption` moved into a holder object in 458+); Libre 3 and Gboard untouched; no further bundle size-shrinking focus; avoid noisy "untested on device" labels in patch descriptions.
