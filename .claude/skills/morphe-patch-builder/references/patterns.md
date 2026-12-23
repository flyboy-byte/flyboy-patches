# Hard-won Morphe patch patterns (from flyboy-patches)

Lessons learned building, porting, and verifying real patches in this repo. Read before writing a
new patch from scratch or porting one to an obfuscated app.

## 1. Anchor on structure, not obfuscated names
- Names like `LX/5vn;` or `Lvfa;` break every release under R8/Redex.
- Anchor on stable **log tags, error strings, SQL constants, resource IDs, or Android framework
  types** (e.g. `MediaProvider`, `HandleMeComposing/sendComposing`, `INSERT_VIEW_ONCE_SQL`).
- In `tools/apk_xray.py`, use `--search <term>` to locate matching DEX files and methods quickly.
- Always **fail loudly** when an anchor matches `0` or `>1` methods. Never silently swallow an
  exception or skip a hook.

## 2. Dynamic registers and `invoke-*/range`
- Dalvik `invoke-static {vA, vB}` (35c format) only encodes registers **`v0` to `v15`**.
- When a patch picks a register dynamically at patch time (discovered in Pixel Camera `v2.21.1`
  Camera Looks: `invoke-static {v25}`), use `invoke-static/range {vN .. vN}` or verify the
  register index is `< 16`.
- `python3 tools/check_repo.py` flags literal `v16+` as errors and dynamic non-range invokes as
  warnings.

## 3. Predict re-sign failures before patching
- Running `python3 tools/apk_xray.py base.apk` flags common blockers immediately:
  - **PairIP** (`com/pairip/`): app may exit when re-signed.
  - **Play Integrity** (`StandardIntegrity`): server-checked features can reject re-signed builds.
  - **Firebase Installations / FCM**: restricted Google API keys return HTTP `403`
    (`FIS_AUTH_ERROR`) on re-signed APKs, killing push notifications (seen on WhatsApp
    `2.26.49.97` pre-login).
  - **Google Sign-In**: requires GmsCore / microG support on re-signed builds.

## 4. Stock-DEX compiler bugs (D8 crash vs. ART)
- Some obfuscated APKs ship stock DEX files whose `debug_info_off` line-table PCs exceed
  `insns_size` (WhatsApp `classes.dex` on `2.26.49.97`). R8/D8 crashes with an NPE even though
  the file is unmodified and ART verifies it fine on-device.
- Run `python3 tools/apk_xray.py base.apk --check-d8` upfront when starting a new app.
- For host-side verification of an app with this bug, only strip `debug_info_off` on a **temporary
  copy** used for D8 checking—never mutate untouched stock DEX files in the shipped APK.

## 5. Meta / Redex apps (Facebook, Instagram, Messenger, WhatsApp)
- Redex merges and renames classes heavily; check `patches/.../facebook/shared/`
  (`Redex.kt`, `MobileConfigReads.kt`, `Neuter.kt`) for reusable helpers.
- When an action shares a base class with unrelated actions (like WhatsApp's single-item
  selection gate), **branch only on the target action ID / instance** and preserve the original
  path for everything else.
- Prefer pure-Java helpers in `extensions/<app>/` with unit tests that run without Android
  classes or accounts.

## 6. Upstream Morphe API drift
- Patcher bumps move helper imports (e.g. `2.8.2` moved `addInstructionsAtControlFlowLabel` to
  `app.morphe.patcher.util`).
- Keep `tools/cloud/morphe-setup.sh` synced with `gradle/libs.versions.toml` and
  `settings.gradle.kts` (`tools/check_repo.py` enforces this).
- Never add `public_key` to `patches-bundle.json` for unsigned releases; keep `version` and
  `.mpp` filename in lockstep with `gradle.properties`.
