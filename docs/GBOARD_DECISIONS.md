# Gboard "Typing capture (local)": decisions and how it was built

This is the decision log for the Gboard typing-capture patch, written so a new session (person or
AI) can pick the work up with no other context. Current state and next steps are in
[GBOARD_RESUME.md](GBOARD_RESUME.md). Same format as [WHATSAPP_DECISIONS.md](WHATSAPP_DECISIONS.md).

## What it is and who it is for

A Morphe patch that records how someone types on a patched copy of Gboard, as derived statistics
only, on the phone only. The data feeds Tokalot's keyboard-improvement pipeline (the "Route 4"
option in the Tokalot proposal PRs): what autocorrect gets wrong, how often people delete, how
fast and in what rhythm they type. It runs on Logan's own phone (Pixel 9, GrapheneOS) and is meant
for his cousin's phone too, on one plain condition: **the phone's owner knows it is running and
agrees.**

- Code: `patches/.../gboard/capture/` (patch) and `extensions/gboard/` (Java extension, plain-JUnit tests).
- Released through bundle versions 2.5.0 (first) to 2.16.0 (latest at time of writing).
- Target: Gboard `18.5.4.993608717-release-arm64-v8a`.

## Decisions, in the order they were made

### 1. Capture at the keyboard (IME) boundary, not in Gboard's internals

Alternatives considered: patching Gboard's obfuscated key and suggestion classes (what Flexboard
does) or switching on more Android logging. Logging was dropped: release Gboard uses R8 and sends
analytics to Google's own pipeline rather than logcat, so there is probably little to turn on
(inferred, not checked on an APK). Patching internals gives more detail (key identity, suggestion
taps) but needs a decompiled APK per build, and Logan wanted no key identity anyway. So the patch
hooks only what Android itself defines for any keyboard.

### 2. Hook framework-named methods, not obfuscated ones

Most Gboard bundles fingerprint obfuscated classes (`Lftq;`, `Lfsf;` in Flexboard) and break on
every new build. This patch hooks three methods that override public `InputMethodService` methods,
which R8 cannot rename: `onStartInputView(EditorInfo, boolean)`, `onFinishInput()` and
`onUpdateSelection(6 ints)`. Each hook is a single `invoke-static` at method entry that passes only
parameter registers, so no scratch-register analysis is needed (Flexboard's larger patches need it).

Follow-up (2.9.0, PR #4): the first version matched methods by name alone, and Morphe takes the
**first** match when validation is off, so the hooks probably landed on unrelated classes (the
2.8.0 install wrote nothing). The patch now hooks each method only on classes descending from
`InputMethodService`, on the most-derived declaring class (a parent's copy runs via `super`, so
hooking both would double count), logs which classes it hooked, and fails the build if
`onStartInputView`/`onUpdateSelection` are not found.

### 3. Pin 18.5.4.993608717 arm64

It is the newest build the most active, most-starred Gboard bundle (jasonwu1994/Gboard-patches)
targets, so its signature-bypass and package-rename patches could be adapted directly, and the
framework hooks do not depend on obfuscated names anyway. `18.0.3.954559732` is declared as an
experimental target (the build with the deepest documented internals, in Flexboard's `docs/`).
Pair the patch with **Clone app** so the patched copy installs beside Play Gboard; Play will not
auto-update a renamed clone.

### 4. Privacy rules (Logan's, from a line-by-line audit in 2.12/2.13)

- **Derived values only.** Gap buckets for keys and deletes, word lengths and case shape, kept or
  changed with edit distance, change kind (case, completion, split, fix, odd), jump-size buckets,
  app category. Numbers are never logged as words.
- **Skipped fields entirely:** password, visible/web password, email, URL, person name, postal
  address, number/phone/date fields, and any field with the no-personalized-learning flag
  (Gboard's own incognito signal).
- **No key identity and no x/y.** Tap offset from key centre was considered and ruled out: there
  is no layout to measure against, and anything finer than a keyboard half is key identity.
- **App name (package) is logged.** Logan reversed the earlier "no package" rule on 2026-12-09:
  "more data is good", provided passwords and sensitive fields stay out.
- **Timestamps rounded to the second**, stored in the app's `no_backup` private folder, **deleted
  after 14 days**.
- **Word samples are opt-in, off by default, 7 days, common-word list only** (about 5,100 words),
  and only for autocorrect fixes and undos.
- **Record taps** (which keyboard half) is off by default; when off, the touch proxy is not
  installed at all (2.10.0, see decision 7).

### 5. Interpretation lives in the logs

Logan did not want a separate analysis script, so each field ends with a `field_end` summary:
corrections per 100 words (`corrPer100`), characters per minute (`cpm`), counts by change kind,
undo count, and a swipe/voice flag. Changed commits are held until the next cursor move so they can
carry `undone: true/false` (2.15.0), and every commit carries `dict` (common word or not) plus
`typedDict` and the source (autocorrect or suggestion) on changed commits (2.16.0). Event order is
kept with a per-day-file line number `i`, because `t` is only second-accurate UTC (2.13.1). Day
files roll at local midnight; export overwrites one file per day.

### 6. Evaluate the field lazily (2.11.0)

On device, hooks on the keyboard service fired for selection changes and finish, but
`onStartInputView` **never fired** (Gboard calls into the service differently), so every field was
treated as not started and nothing was logged. The extension now evaluates the field from the first
selection event via `getCurrentInputEditorInfo()`. This is what made capture work (confirmed on the
Pixel 9, exports of Dec 8 to 9 show fields, deletes and jumps). The "separate process" theory was
ruled out: the code runs inside Gboard and writes to its own directory.

### 7. Taps are off by default

After 2.9.0 the clipboard stopped working on the patched keyboard. One suspect was the
`Window.Callback` proxy that wraps the keyboard window to see touches, so 2.10.0 added a **Record
taps** switch (off by default) and the proxy is not installed when it is off.

### 8. Where the code came from

| Need | Based on | What was taken |
|---|---|---|
| Patch/extension layout, Gradle, `extendWith`, fingerprints concept | `MorpheApp/morphe-patches-template`, `morphe-patcher` docs | Project shape, `.mpp`/`.mpe` build, `compatibleWith` |
| Pin choice, signature digests, signature bypass, package rename | `jasonwu1994/Gboard-patches` | The two Gboard signing digests, target version, "Clone app" approach |
| What obfuscated hooks cost, scratch registers, Phenotype/clipboard rename notes | `JZ6/Flexboard` (`docs/*.md`, 18.0.3) | Reason to avoid obfuscated names; the Gboard-specific rename that may be needed (see resume doc) |
| Privacy-style Gboard patching, shape-based fingerprints | `jkennethcarino/adobo` | Reference only |
| Clipboard internals | `ShubhamJ010/gboard-clipboard-history` | Reference only |

None of the Gboard bundles read (jasonwu1994, adobo, Flexboard, gboard-clipboard-history) logs
typing, so this patch is new rather than a port; the borrowed parts are the build shape, the
version pin and signature handling. The Gboard/keyboard repo subset (31 repos) and the full Morphe
list (~640 repos) are in the Tokalot project files (`gboard-capture/*.tsv`); `RESEARCH.md` is
summarised in [GBOARD_RESEARCH.md](GBOARD_RESEARCH.md). The original prototype and design notes
are in `flyboy-byte/tokalot`, branch `claude/project-thread-c0m69r`, `tools/gboard-capture-mod/`.

### 9. Ship early, build in CI

A merge to `main` publishes a release (`build.yml`, tags `build-N`/`vX.Y.Z`). `branch-build.yml`
builds and runs the plain-JUnit capture tests on PRs. The cloud environment cannot build locally
(Maven is blocked), so CI is the build; the JUnit step can hit Maven Central 429 and a re-run fixes
it. Bump `version` in `gradle.properties` **and** `patches-bundle.json` each release or Morphe
Manager will not see an update.

## Version history (bundle version, PR)

| Version | PR | Change |
|---|---|---|
| 2.5.0 | #1 | First patch: three IME hooks, masked logging |
| 2.7.0 | #2 | Settings screen, export to Downloads |
| 2.8.0 | #3 | Screen layout fix (edge to edge), diagnostics; installed but recorded nothing |
| 2.9.0 | #4 | Hook the real keyboard service (decision 2) |
| 2.10.0 | #5 | Record taps switch, off by default |
| 2.11.0 | #6 | Lazy field evaluation; first version that captured |
| 2.12 | n/a | Word tracker and privacy audit, never released on its own |
| 2.13.0 | #7 | Words without a composing region, privacy audit, word samples |
| 2.13.1 | #8 | Line numbers keep event order |
| 2.14.0 | #9 | Change kinds, field summaries, app names |
| 2.15.0 | #10 | Undone flag on changed commits |
| 2.16.0 | #13 | Dict flag and change source on commits |
