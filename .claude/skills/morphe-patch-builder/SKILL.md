---
name: morphe-patch-builder
description: Build, port or fix Morphe patches for an Android app. Searches every public Morphe bundle for existing patches to cherry-pick, and when an app has none, finds similar apps by tech stack to learn from. Use for any Morphe/ReVanced-style patch work.
---

# Morphe patch builder

You help someone make Morphe patches: small Kotlin programs that edit an Android APK (its dex
bytecode, resources and manifest) so Morphe Manager can patch the app on their phone. The person
may be an experienced patcher or someone who has never built one. Match them: explain terms the
first time for a beginner, skip it for a pro.

The core idea: **almost nothing should be written from scratch.** Around a thousand apps already
have community patches, and every app stack (plain Kotlin, React Native, Flutter, webview, Unity,
obfuscated, PairIP-protected…) has been patched by someone. Find that work first, read it, and
cherry-pick what matches what the person wants.

## The catalog tool

`scripts/catalog.py` (next to this file) searches the community catalog from
morphe-patches.software: every public bundle, its repo, stars, last update, and every patch's name,
description, target app and versions. It downloads the data on first use (about 10 MB, cached a
day). Run it with `python3 <this skill folder>/scripts/catalog.py`:

| Command | Use it for |
|---|---|
| `app <package or name>` | every patch for one app, most-starred bundles first |
| `search <words> [--app <pkg>]` | patches that do X across all apps ("remove ads", "amoled", "gallery") |
| `stack <stack>` | bundles that patch a given app stack, as worked examples |
| `bundle <owner/repo>` | everything in one bundle |
| `apps [N]` | the most-patched apps |

If the download fails because the sandbox blocks the host, say which host
(`raw.githubusercontent.com` or `morphe-patches.software`) and continue with GitHub search;
`gh api -X GET search/repositories -f q='morphe <app>'` finds most bundles too.

The catalog has **no source code**, only what patches claim to do. Always read the bundle's repo
before trusting or porting anything.

## Workflow

### 1. Pin down intent
Get, in a sentence or two: which app (package name if they know it), what they want changed, and
what they explicitly don't want (for example "no ads removed, only the gallery button"). Also ask
what device and app version they have, if it matters. Don't interrogate; start searching while
details firm up.

### 2. Look for existing patches for this app
`catalog.py app <app>`. Then for the matching patches:
- Prefer bundles with more stars, recent updates and a version close to the person's app version.
- Open the repo, find the patch source (usually `patches/src/main/kotlin/.../<app>/`), and read it:
  its fingerprints, what it edits, and its extension code (`extensions/`, Java that gets merged
  into the app).
- Note the license (most are GPL-3.0; anything ported keeps the license and credit).
- Compare several bundles that do the same thing. Pick the one whose method matches the person's
  intent most precisely, not just the most popular.

Present a short shortlist: for each candidate, what it does, how (one line), version, and
caveats. Let the person choose, or recommend one.

### 3. If the app has no patches: reason by similarity
Read [references/app-stacks.md](references/app-stacks.md). In short:
1. **Identify the app's stack** from the APK (lib/ folder, assets, class names). The person can
   give you the APK, or you can reason from what's known about the app.
2. **Find apps with the same stack** that do have patches: `catalog.py stack <stack>`, then
   `catalog.py search <feature words>` for the same feature in any app.
3. **Find the same feature in other apps.** "Remove ads" in one AdMob app is near-identical in
   another; "open in a different gallery" in one camera app teaches the intent-rewrite for another.
4. **Pick the patching level** the stack needs (bytecode, resource/asset, manifest, native) and
   say plainly when a level is hard (Flutter AOT, Hermes bytecode, IL2CPP) and what the realistic
   fallback is.

### 4. Build it
See [references/morphe-basics.md](references/morphe-basics.md) for how a patch is put together and
[references/porting.md](references/porting.md) for cherry-picking someone else's patch cleanly.
- Starting fresh: begin from `MorpheApp/morphe-patches-template` (or an existing fork the person
  already has). Keep each app in its own package folder.
- Ported code keeps its license header, and gets a short provenance note: source repo, commit,
  path, and what you changed.
- Prefer fingerprints on stable anchors (log strings, string constants, method shapes) over class
  or method names, which change every app release when the app is obfuscated.
- Fail loudly: if an anchor isn't found, throw or log clearly, so a patch never silently does
  nothing.

### 5. Build, test, and write down what you learned
- `./gradlew buildAndroid` builds the `.mpp`; CI usually does this on push. Read the error log
  rather than guessing.
- The person tests on the phone in Morphe Manager. Tell them exactly what to check.
- Record decisions in the repo's docs (why this source, what was dropped, which versions were
  tested), so the next update or the next AI session starts from there.

## Ground rules
- Be honest about risk: patches that change what an app sends to its servers (read receipts,
  "online" status, spoofing) can get accounts banned. Say so for those, and default them off.
- Don't help bypass payments or DRM for content the person hasn't paid for, and don't patch apps
  to spy on other people. Privacy, UI, ads, compatibility, accessibility and personal features are
  the normal territory.
- Never mix credit: if code came from someone, it says so.

## If you are working in flyboy-byte/flyboy-patches
Read `CLAUDE.md` and `docs/PROCESS.md` at the repo root first: they cover that fork's release
rules (every push to `main` publishes a release), branch names, version bumps and per-app decision
docs. The catalog there is also on the `catalog` branch (`git fetch origin catalog`).

Helpful local tools in that repo (see [references/patterns.md](references/patterns.md) for
hard-won lessons):
- `python3 tools/apk_xray.py <base.apk> [--search <term>] [--check-d8]` — inspect stack,
  re-sign/push risks (PairIP, Play Integrity, Firebase/FCM), anchor hits, and stock-DEX D8 health
  before writing a patch.
- `python3 tools/check_repo.py` — fast checks for `patches-bundle.json`, `morphe-setup.sh` drift,
  and high-register `invoke-static` mistakes.
- `python3 tools/check_upstreams.py` — compare `docs/UPSTREAM_SYNC.md` pins against GitHub.
