<h1 align="center">Morphe Patch Builder</h1>

<p align="center">
  <strong>A Claude skill that turns "I want this app to do X" into a working Morphe patch.</strong><br>
  It searches every public patch bundle for work that already exists, and when an app<br>
  has never been patched, learns from apps built the same way.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Claude-skill-d97757" alt="Claude skill">
  <img src="https://img.shields.io/badge/catalog-800%2B%20bundles%20%C2%B7%2018k%20patches-1793d1" alt="800+ bundles, 18k patches">
  <img src="https://img.shields.io/badge/scripts-Python%203%2C%20no%20deps-3776ab" alt="Python 3, no dependencies">
  <img src="https://img.shields.io/badge/license-GPLv3-informational" alt="GPLv3">
</p>

<p align="center">
  <a href="#install"><b>Install</b></a> •
  <a href="#what-you-can-ask"><b>Examples</b></a> •
  <a href="#how-it-decides"><b>How it decides</b></a> •
  <a href="#the-catalog-search"><b>Catalog search</b></a> •
  <a href="#whats-in-this-folder"><b>Files</b></a>
</p>

---

## The short version

Almost nothing in Android patching needs to be invented. Someone has already removed AdMob ads
from an app, rerouted a camera's gallery button, or patched a Flutter paywall. The hard part is
finding that work and understanding it.

This skill makes Claude do exactly that. It searches the
[morphe-patches.software](https://morphe-patches.software) catalog, reads the source of the best
matches, and ports the pieces that fit what you asked for, with credit and license intact. If your
app has no patches at all, it identifies the app's stack from the APK (Kotlin, React Native,
Flutter, webview, Unity, …) and works from similar apps instead.

---

## What works

What's been run against real data, versus what's only written:

| | Piece | Notes |
|---|---|---|
| ✅ | **Daily catalog mirror** | GitHub Action, first run published 804 bundles, 18,194 patches, 2,264 apps |
| ✅ | **Catalog search** (`app`, `search`, `bundle`, `apps`) | Run on the live data. Finds all 6 Pixel Camera bundles and their 4 gallery patches |
| ✅ | **Claude Code install** | Loads from `.claude/skills/` in [flyboy-patches](https://github.com/flyboy-byte/flyboy-patches) |
| 🚧 | **Stack search** (`stack flutter`, …) | Keyword match on patch descriptions. Good for leads, can miss or over-match |
| 🚧 | **Claude apps (zip upload)** | Should work with code execution on; not tried end to end yet |
| 🚧 | **Building a new patch from scratch** | The workflow is the one used for this repo's YouTube, Gboard, Facebook, WhatsApp and Pixel Camera patches; not yet run by someone new |

---

## Install

**Claude Code** (terminal, desktop, web):

```bash
git clone https://github.com/flyboy-byte/flyboy-patches.git
cp -r flyboy-patches/.claude/skills/morphe-patch-builder ~/.claude/skills/
```

**Claude apps** (claude.ai, desktop, mobile):

1. Zip this folder so the zip holds `morphe-patch-builder/SKILL.md`.
2. Upload it under **Settings → Capabilities → Skills**.
3. Turn on **code execution**, so Claude can run the catalog search.

> [!TIP]
> You don't need to call the skill by name. Ask about making or fixing a Morphe patch and Claude
> picks it up on its own.

---

## What you can ask

| You say | What happens |
|---|---|
| *"Make Pixel Camera open Ente instead of Google Photos"* | Lists the 6 Pixel Camera bundles, compares their 4 gallery patches, explains how each works, ports the best fit |
| *"Remove ads from &lt;an app nobody has patched&gt;"* | Detects the ad SDK and stack, finds bundles that removed that SDK's ads elsewhere, adapts them |
| *"This app is Flutter. Can it even be patched?"* | Explains what's realistic (Java side vs. Dart code in `libapp.so`) and shows bundles that did it |
| *"Port the AMOLED theme from bundle X into my repo"* | Reads it at a pinned commit, keeps the license, strips what you don't want, writes a provenance note |
| *"My patch broke on the new app version"* | Compares how other bundles find the same code and moves you to sturdier anchors |
| *"I've never made a patch. Where do I start?"* | Walks you through Morphe, the template repo, and your first patch, one step at a time |

---

## How it decides

```
your intent ──► search the catalog for this app
                        │
         found ◄────────┴────────► nothing for this app
           │                              │
 read each bundle's source       identify the app's stack
 compare how they work           from the APK
 shortlist what fits                      │
           │                     find similar apps that were
           │                     patched: same stack, same
           │                     feature, same SDK
           │                              │
           └────────► pick the patch level ◄┘
                      manifest → resources → bytecode
                      → Java extension → native code
                                │
             build ──► test on the phone ──► write down decisions
```

<details>
<summary><b>Stacks it knows, and how each one gets patched</b></summary>

<br>

| Stack | How you spot it in the APK | Usual way in |
|---|---|---|
| Kotlin / Java | Only `classes*.dex` | Bytecode + Java extension |
| Jetpack Compose | `androidx/compose` classes, few layouts | Bytecode, anchored on strings and resource IDs |
| Obfuscated (R8, Redex) | Class names like `a.b.c` | Bytecode, never anchored on names |
| React Native | `assets/index.android.bundle`, `libhermes.so` | Edit the JS bundle, or the Java native modules if it's Hermes bytecode |
| Flutter | `libflutter.so` + `libapp.so` | Java side (platform channels, intents); native patch as a last resort |
| Cordova / Capacitor | `assets/www/index.html` | Edit the web assets, or inject JS |
| Unity | `libil2cpp.so` or `Assembly-CSharp.dll` | Java side for ads; IL2CPP is hard |
| Xamarin / .NET | `assemblies/`, `libmonodroid.so` | Patch the .NET assembly |
| PairIP | `com/pairip` classes | Existing generic "disable PairIP" patches |

The full guide is [`references/app-stacks.md`](references/app-stacks.md).

</details>

---

## The catalog search

`scripts/catalog.py` is what Claude runs for you. You can run it yourself too:

```bash
python3 scripts/catalog.py app "pixel camera"     # every patch for an app
python3 scripts/catalog.py search remove ads      # a feature, across all apps
python3 scripts/catalog.py search gallery --app GoogleCamera
python3 scripts/catalog.py stack flutter          # bundles that patched Flutter apps
python3 scripts/catalog.py bundle crimera/piko    # everything in one bundle
python3 scripts/catalog.py apps 50                # the most-patched apps
```

```
$ python3 scripts/catalog.py search gallery --app GoogleCamera
# 6 patches match

- [Gamer92000/pixelcamera-patches ★8] Use third-party gallery (on)
    Allows the Pixel Camera thumbnail to open captured media in the system-default
    gallery instead of requiring Google Photos.
    versions: com.google.android.GoogleCamera@10.4.117.936816638.14
- [Gamer92000/pixelcamera-patches ★8] Use third-party gallery on lock screen (off)
    Also opens lock screen captures in the system-default gallery. Third-party
    galleries do not implement Android's secure review contract, so the gallery may
    show your entire library above the lock screen.
…
```

Stacks: `react-native`, `flutter`, `webview`, `unity`, `xamarin`, `compose`, `kotlin`,
`obfuscated`, `native-lib`, `pairip`, `gms`.

> [!NOTE]
> The data comes from a daily mirror on the
> [`catalog` branch](https://github.com/flyboy-byte/flyboy-patches/tree/catalog) of
> flyboy-patches (about 10 MB, cached in `~/.cache/morphe-catalog`). If that can't be reached, it
> pulls from morphe-patches.software directly. No account or key. The catalog lists what patches
> claim to do but has no source code, so the skill always reads the bundle's repo before trusting
> or copying anything.

---

## What's in this folder

| File | What it's for |
|---|---|
| [`SKILL.md`](SKILL.md) | The workflow Claude follows |
| [`references/app-stacks.md`](references/app-stacks.md) | Identifying an app's stack, and how each one gets patched |
| [`references/morphe-basics.md`](references/morphe-basics.md) | Morphe in one page: patches, fingerprints, extensions, bundles, tools |
| [`references/porting.md`](references/porting.md) | Cherry-picking from another bundle: research, decisions, credit, updates |
| [`scripts/catalog.py`](scripts/catalog.py) | Searches the catalog |
| [`scripts/build_index.py`](scripts/build_index.py) | Turns the raw catalog into searchable files |

The three reference files are plain Markdown and worth reading on their own if you're learning.

<details>
<summary><b>New to Morphe? The 60-second version</b></summary>

<br>

- **Morphe** patches Android apps on your phone. You give **Morphe Manager** an original APK,
  pick patches, and it installs a modified copy.
- **Patches** come in **bundles**: GitHub repos anyone can publish. You add one to Manager as a
  "source".
- A patch is a small **Kotlin** program. It finds a spot in the app's code with a **fingerprint**
  (a description of one method) and changes it, often by calling a bit of **Java** (an
  "extension") that gets added to the app.
- To make your own bundle, start from
  [MorpheApp/morphe-patches-template](https://github.com/MorpheApp/morphe-patches-template).
  GitHub Actions builds and releases it for you.

</details>

---

## Ground rules

| | |
|---|---|
| **Credit** | Ported code keeps its license header and a note saying where it came from. Code with no license is read for ideas, not copied |
| **Risk** | Patches that change what an app sends (read receipts, "online" status, spoofing) can get accounts banned. The skill says so and keeps them off by default |
| **Limits** | No bypassing payment or DRM for content you haven't paid for, and no patching an app to watch someone else |
| **Honesty** | Flutter AOT, Hermes bytecode and Unity IL2CPP are hard and break on updates. The skill says so and looks for an easier route first |

## Credits

Built in [flyboy-byte/flyboy-patches](https://github.com/flyboy-byte/flyboy-patches). Catalog data
from [morphe-patches.software](https://morphe-patches.software); each bundle belongs to its
authors. Morphe is at [morphe.software](https://morphe.software); this skill isn't affiliated with
it. GPLv3, like the rest of flyboy-patches.
