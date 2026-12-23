# Instagram patch research

Scoped 2026-12-23 for a "kill slop, keep DMs & following" Instagram patch set on Pixel 9.
No Instagram patch code is added yet — pick a base version and confirm the keep list first.

## Top upstream candidates

| Repo | Stars | License | Latest / IG target | Notes |
|---|---|---|---|---|
| [SysAdminDoc/HushGram](https://github.com/SysAdminDoc/HushGram) | 656 | GPL-3.0 | `v0.0.26` (2026-12-15) — IG `459.0.0.47.68` | **217 patches.** Same author & architecture as Hushfacebook (already ported here). Best de-enshittification coverage. |
| [crimera/piko](https://github.com/crimera/piko) | 6394 | GPL-3.0 | `v3.12.0` (2026-12-06; repo active daily) — IG `456.0.0.53.78` / `458.0.0.58.163` | **73 IG patches.** Battle-tested, clean `Disable Reels scrolling`, `Disable ads`, `Disable explore`, `Customize navigation bar`, `Clone`. |
| [brosssh/morphe-patches](https://github.com/brosssh/morphe-patches) | 358 | Check before porting | IG `439.0.0.37.89` | 18 patches (older target). |

## Recommended starter set ("no-slop Instagram")

Best source to port from: **HushGram `v0.0.26`** (matches our Hushfacebook layout and Redex
helpers) — or **piko** if you want a smaller dependency surface.

- **Kill Reels & Explore slop:** `Hide the Reels tab`, `Hide Reels in the feed`, `Stop Reels scrolling`, `Hide the Explore grid` (keeps search), `Hide suggested posts`, `Hide suggested stories`, `Hide suggested accounts in DMs`, `Hide suggested people on profiles`
- **Kill ads & AI:** `Hide ads`, `Hide Meta AI`, `Hide the Threads button`, `Remove the advertising ID`, `Skip the ad data reminder`
- **Optional privacy (default off — server-visible / account-risk warning):** `Hide that you're typing`, `Read messages without the seen receipt`, `Don't send feed view history`, `Don't send reel watch history`
- **Drop:** cosmetic themes (glass tab bar, custom fonts/icons), `Keep online history`, `Keep story viewers`, anything needing extra settings bloat.

## Caveats to check before building

- **Instagram is Meta/Redex:** run `python3 tools/apk_xray.py base.apk` first to confirm anchors and check Firebase/FCM re-sign warnings (push notifications can break on re-signed Meta builds).
- **Clone vs. replace:** official IG must be uninstalled to install a re-signed `com.instagram.android`, or include a `Clone` patch.
- **Keep `Hushfacebook` pin style:** pin the exact commit + IG version in `docs/UPSTREAM_SYNC.md` so `upstream-watch.yml` tracks updates automatically.

## Next step

Supply the clean Instagram APK (`459.0.0.47.68` recommended for HushGram `v0.0.26`, or `458.0.0.58.163` for piko) and confirm the keep list above (e.g., DMs-only vs. Home + DMs).
