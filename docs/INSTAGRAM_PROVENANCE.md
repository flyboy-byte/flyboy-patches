# Instagram provenance

Ported 2026-12-23 from [SysAdminDoc/HushGram](https://github.com/SysAdminDoc/HushGram) (GPL-3.0)
at commit `b7498a4` (`v0.0.26`, 2026-12-15), target Instagram `459.0.0.47.68`.

| File here | Upstream source in HushGram | Changes |
|---|---|---|
| `patches/.../instagram/InstagramCompatibility.kt` | `shared/compat/AppCompatibilities.kt` | Standalone object; marked `isExperimental = true`. |
| `patches/.../instagram/InstagramAnchors.kt` | `instagram/misc/extension/PooledStrings.kt`, `instagram/misc/flags/FlagReads.kt` | Condensed Redex string-pool + `const-wide` flag-read helpers; no extension/settings deps. |
| `patches/.../instagram/HideAdsPatch.kt` | `instagram/ads/HideAdsPatch.kt`, `ads/Fingerprints.kt` | Feed ad-injector early-return `false`; default `false` until phone-tested. |
| `patches/.../instagram/HideMetaAiPatch.kt` | `instagram/metaai/HideMetaAiPatch.kt` | Forces the 4 `459.0.0.47.68` Meta AI search/inbox/home flags to `false`; default `false`. |
| `patches/.../instagram/DisableReelsScrollingPatch.kt` | `instagram/reels/scrolling/StopReelsScrollingPatch.kt` | Forces `ViewPager2.setUserInputEnabled(false)` after Reels pager store with safe low-register check; default `false`. |

Original GPL-3.0 license headers retained in every file. Untested on a Pixel 9.
