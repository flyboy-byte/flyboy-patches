# X (Twitter) patch research

Scoped 2026-12-23 for a "no-ads, no-For-You, no-Grok" X patch set on Pixel 9.
No X patch code is added yet — pick classic X vs. NewX (Compose UI) and confirm the keep list first.

## Top upstream candidates

| Repo | Stars | License | Latest / X target | Notes |
|---|---|---|---|---|
| [crimera/piko](https://github.com/crimera/piko) | 6394 | GPL-3.0 | `v3.12.0` (2026-12-06; active daily) — classic `12.19.1-release.0` & **NewX `12.45.1-prod.01`** | **132 X patches.** De facto standard. Separate patch sets for classic X and NewX (Compose UI). |
| [iamhoshino/HoshinoPatches](https://github.com/iamhoshino/HoshinoPatches) | 649 | Check before porting | X `12.19.1-release.0` | 13 patches: clean minimal set (`Hide who to follow`, `Hide trends module`, `Hide navigation tabs`, `Clear tracking params`). |
| [kveld9/kveld-extra-morphe-patches](https://github.com/kveld9/kveld-extra-morphe-patches) | 8 | Check before porting | X `12.50.0-prod.01` | 3 extra patches on newer NewX target. |

## Recommended starter set (NewX `12.45.1-prod.01` via piko)

Prefer **NewX** if you're on current Play Store X; use classic `12.19.1-release.0` only if you want
`Block redirecting to X Lite` + `Block update screen` to stay on the older UI.

- **Kill ads & upsells:** `NewX: Remove ads`, `NewX: Hide premium upsell`, `NewX: Hide who to follow`, `NewX: Hide Discover more`, `NewX: Hide Videos for you`, `NewX: Hide Spaces bar`
- **Kill AI / Grok slop:** `NewX: Hide profile Grok button`, `NewX: Hide AI-generated posts`
- **Clean feed & navigation:** `NewX: Customize timeline tabs` (hide For You, keep Following), `NewX: Customize navigation bar`, `NewX: Disable automatic timeline refresh`, `NewX: Disable video player scrolling`
- **Clean links:** `NewX: Remove share tracking parameters` (optional: `NewX: Permanent share links` or custom sharing domain like fxtwitter)
- **Side-by-side install:** `NewX: Clone` (if keeping Play Store X)
- **Drop:** heavy visual reskins, blur toggles, download-folder managers, reply-bar hiding (unless wanted).

## Caveats to check before building

- **Two completely different UIs:** X classic (`12.19.1`) vs. NewX (`12.45.1+`, Jetpack Compose) do **not** share patches. Decide which APK you actually want to pin before porting.
- **Play Store / re-sign:** run `python3 tools/apk_xray.py base.apk` first — check Firebase/FCM push and any integrity checks, plus `Disable Play Store updates` so Play doesn't nag over it.
- **Account risk:** hiding client-side UI/ads and stripping URL tracking params is low risk; avoid spoofing flags that alter server requests.

## Next step

Decide **NewX (`12.45.1-prod.01`)** vs **classic X (`12.19.1-release.0`)**, supply the clean APK, and confirm whether you want `Hide For You` + `Remove ads` + `No Grok` only or downloads too.
