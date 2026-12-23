# YouTube: Shorts removal, decisions and resume notes

Handoff for a fresh session. How to pull in newer Morphe code: [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md).
Upstream's patch list: [UPSTREAM_README.md](UPSTREAM_README.md).

## Goal (Logan's words, paraphrased)
Keep all of Morphe's YouTube patches, and fully strip Shorts: hidden everywhere (home,
subscriptions, search, creator pages, history, notifications, descriptions), and the app must not
play them. Done when patching, not through toggles inside the app. Patched on the phone with
Morphe Manager; the repo is built by GitHub Actions.

## What was built
- **`Remove Shorts` patch** (`patches/.../youtube/custom/removeshorts/RemoveShortsPatch.kt`, extension
  `RemoveShortsPatch.java`). It depends on `hideShortsComponentsPatch` and calls
  `hookVideoIntent(..., detectShorts = true)`. The extension method always returns `true`, which
  consumes the Shorts playback intent before it starts, so a Short never opens or plays.
- **Hide options default on** in `Settings.java` (`morphe_hide_shorts_button`, `_home`,
  `_subscriptions`, `_search`, `_channel`, `_history`, `_notifications`, `_video_description`,
  `_live_streams`, `_posts`).
- **No toggles**: the Shorts feed and hide categories are removed from the settings screen in
  `HideShortsComponentsPatch.kt`, and the launcher-shortcut and widget removal are hard-coded on
  (the patch options are gone). The Shorts player button toggles are left; they can't matter.
- **Removed upstream patches** that would play Shorts: `Open Shorts in regular player`
  (`layout/shortsplayer/`) and, on v2.4.0, `Skip live Shorts` (upstream no longer has it as of
  v2.5.0). The extension class `OpenShortsInRegularPlayerPatch.java` stays as dead code because
  `Settings.java` references it.

## Why these choices
- Hooking the video intent, not just hiding UI, is what makes a Short unable to play from a
  creator page, search or a shared link, without depending on each screen's layout strings.
- Removing the regular-player patch is required: it hooks the same place and would send Shorts to
  the normal player.
- Toggles are removed because Logan wants it fixed at patch time, unlike other patch sets.
  An old install can keep a saved "off" value; clear the patched app's data once.
- The repo name avoids "Morphe" (NOTICE terms). Internal packages stay `app.morphe.*`.

## Manager gotchas found on the way
- `patches-bundle.json` is what Morphe Manager reads. Upstream's copy pointed at Morphe's own
  release file, so the Manager was installing Morphe's bundle under our source. Keep ours pointing
  at `releases/latest/download/patches-<version>.mpp`, and update it with every version bump.
- Do not put an empty `public_key` in it. The Manager reads `""` as a real key and refuses an
  unsigned bundle ("not signed by the key this source used before"). Leave the field out. If a
  source already pinned Morphe's key, delete and re-add the source.
- GitHub's Actions API lagged during the first build and showed "in progress" for a finished run.
  Trust release tags and the job steps.

## Status (2026-12-11)
- Upstream stable is `v2.5.0` (2026-12-04); dev is `v2.6.0-dev.10` (2026-12-10, not used).
  YouTube targets in v2.5.0: 21.47.483, 21.46.524, 21.45.90, 21.35.448, 21.30.216.
- The Shorts removal compiled and shipped on the v2.4.0 base (releases `build-1`, `build-2`,
  then `v2.x` releases). Synced to v2.5.0 and released as v2.20.0 (2026-12-12); patched on YouTube 21.35.448 and
  confirmed working on Logan's phone.
- The v2.5.0 sync (PR #21) also moved `morphe-patcher` 2.5.0 to 2.8.2 and `morphe-patches-library`
  2.3.0 to 2.3.3.

## Status (2026-12-21): v2.6.0 sync
- Synced to upstream `v2.6.0` (2026-12-14). Newest YouTube target is 21.49.128; 21.35.448 is still listed.
- The fork's Shorts edits are unchanged. Upstream's new "disable Shorts vertical swiping" toggle
  is left out with the rest of the feed category (it can't matter when Shorts never open).
- Not yet tested on a phone. Check that Shorts are still blocked.

## Status (2026-12-23): v2.7.0 sync
- Synced to upstream `v2.7.0` (2026-12-22). Newest YouTube target is 21.50.524; 21.35.448 and 21.49.128 remain listed.
- Only `HideShortsComponentsPatch.kt` conflicted (`morphe_hide_shorts_where` dialog removed as before).
- Not yet tested on a phone.

## Open items
- When patching, select Flyboy patches only (see [PROCESS.md](PROCESS.md), section 4).
- Decide on additional YouTube additions beyond Shorts (none yet).
- Remove the dead `OpenShortsInRegularPlayerPatch.java` once a build confirms nothing needs it.
- After a sync, check for new Shorts-related upstream settings or patches that could play Shorts.
  In v2.5.0, `OpenChannelOfLiveAvatarPatch` and `RememberVideoQualityPatch` also hook the video
  intent.
