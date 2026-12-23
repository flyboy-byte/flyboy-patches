# X (NewX) provenance

Ported 2026-12-23 from [crimera/piko](https://github.com/crimera/piko) (GPL-3.0)
at commit `969c49f` (2026-12-23), target NewX `12.45.1-prod.01`–`12.48.1-prod.01`.

| File here | Upstream source in piko | Changes |
|---|---|---|
| `patches/.../newx/NewXCompatibility.kt` | `newx/utils/Constants.kt` | Standalone object; marked `isExperimental = true`. |
| `patches/.../newx/HidePremiumUpsellPatch.kt` | `newx/premium/HidePremiumUpsellPatch.kt` | Rewritten onto plain `morphe-patcher` (no `piko-library`/settings UI); uses `const/16` for high registers; default `false`. |
| `patches/.../newx/DisableVideoScrollingPatch.kt` | `newx/misc/videoscrolling/DisableVideoScrollingPatch.kt` | Rewritten onto plain `morphe-patcher`; clears `userScrollEnabled` and bit `0x100`; default `false`. |
| `patches/.../newx/HideSpacesBarPatch.kt` | `newx/timeline/HideSpacesBarPatch.kt` | Rewritten onto plain `morphe-patcher`; uses `move-object/from16` for high `this` register; default `false`. |

Original GPL-3.0 license headers retained in every file. Untested on a Pixel 9.
