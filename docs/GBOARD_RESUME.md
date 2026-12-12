# Gboard typing capture: resume here

Handoff for a fresh session. Why things are the way they are: [GBOARD_DECISIONS.md](GBOARD_DECISIONS.md).
Research behind the choices: [GBOARD_RESEARCH.md](GBOARD_RESEARCH.md).

## Current state (2026-12-12)

- Latest release: bundle **2.16.0** (PR #13, `build-14`). Patch name in Manager: **Typing capture
  (local)**, used with **Clone app**, on Gboard `18.5.4.993608717-release-arm64-v8a` (APKMirror, plain
  APK variant, nodpi).
- Works on Logan's Pixel 9 (GrapheneOS, Android 16): settings screen, test write, export to
  `Downloads/gboard-capture/`, and real capture of fields, deletes, jumps and commits since 2.11.0.
- Whether 2.14.0 to 2.16.0 output (change kinds, `undone`, `dict`, `field_end` summary) looks right
  on device has not been reviewed by Logan yet.

## Open issues

1. **Clipboard is broken on the patched Gboard.** Reported after 2.9.0. Unverified suspects:
   (a) the `Window.Callback` touch proxy (now off by default since 2.10.0, so retest with Record
   taps off first); (b) Clone app renames providers and permissions, but Gboard may hardcode the
   original authority (e.g. `clipboard_content`), which Flexboard documents for Phenotype. If it is
   still broken with taps off, the next step is a Gboard-specific rename like Flexboard's. No APK
   was ever available to decompile, so this is untested.
2. **No composing region, so no words.** Gboard reports no composing region in any app, so
   composed words are not visible. Word-level data comes from commit-time diffs and the opt-in word
   samples (autocorrect fixes and undos, common words only), not from composition.
3. Old-format log lines from earlier versions are not purged. Logan said this is not critical; skip.

## Not possible or ruled out

- Tap offset from key centre: no layout available; finer than a keyboard half is key identity.
- Key identity, x/y, suggestion-strip contents: excluded by Logan's privacy rules.
- Separate-process theory for the early no-capture bug: ruled out.

## Next steps

1. Logan checks clipboard and Diagnostics on the latest build with Record taps off; report back.
2. If clipboard is still broken, write the Gboard-specific provider/authority rename (see Flexboard).
3. Review a day of real exports and tune `field_end` fields (`corrPer100`, `cpm`, counts by kind,
   undo, swipe/voice flag) if they do not answer the keyboard questions.
4. Feed the data into the Tokalot pipeline (diary/digest/replay harness proposals in
   `flyboy-byte/tokalot` PRs #2 and #3).

## Working notes

- Logan merges by saying "merge" or "build it". Ask before merging. A merge to `main` publishes.
- Each release: bump `version` in `gradle.properties` and `patches-bundle.json`.
- Local builds are not possible in the cloud environment; CI (`branch-build.yml`) builds and runs
  the plain-JUnit tests. A Maven Central 429 on the JUnit step: re-run.
- Consent condition: only run it on a phone whose owner knows and agrees (the cousin's phone too).
- Logs live in the clone's `no_backup/capture/cap-YYYYMMDD.jsonl`, 14 days; word samples in
  `words-YYYYMMDD.jsonl`, 7 days.
- Original prototype and design notes: `flyboy-byte/tokalot`, branch `claude/project-thread-c0m69r`,
  `tools/gboard-capture-mod/`.
