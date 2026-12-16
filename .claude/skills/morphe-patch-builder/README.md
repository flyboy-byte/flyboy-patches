# 🧩 Morphe Patch Builder

**A Claude skill that helps anyone build Morphe patches for Android apps, from "I've never done
this" to porting a feature across bundles.**

You tell Claude which app you want to change and what you want it to do. The skill makes Claude
search **every public Morphe patch bundle** (800+ bundles, 18,000+ patches, 2,200+ apps) for work
that already exists, read the real source, and build your patch from the best pieces, with credit.
If nobody has ever patched your app, it works out how the app was built and learns from apps built
the same way.

> **Why this works:** almost nothing in patching needs to be invented. Someone has already removed
> ads from an AdMob app, rerouted a camera's gallery button, or patched a Flutter paywall. The hard
> part is finding that work and understanding it. That's what this skill does.

---

## What it can do

| You say | What happens |
|---|---|
| "Make Pixel Camera open Ente instead of Google Photos" | Finds every Pixel Camera bundle (6 of them), compares the 4 different gallery patches, explains how each one works, and ports the one that fits |
| "Remove ads from *some app nobody has patched*" | Detects the ad SDK and app stack, finds bundles that removed the same SDK's ads in other apps, and adapts that patch |
| "This app is Flutter, can it even be patched?" | Explains what's realistic for Flutter (Java side vs. Dart AOT in `libapp.so`), and shows 25+ bundles that patched Flutter apps |
| "Port the AMOLED theme from bundle X into my repo" | Reads the source at a pinned commit, copies it with its license, strips what you don't want, and writes a provenance note |
| "My patch broke on the new app version" | Compares how other bundles anchor the same method and moves you to sturdier fingerprints |

## How it thinks

```
  your intent ──► search the catalog for this app
                      │
          found ◄─────┴─────► nothing for this app
            │                        │
  read each bundle's source    identify the app's stack
  compare approaches           (Kotlin, Compose, obfuscated,
  shortlist what fits          React Native, Flutter, webview,
            │                   Unity, Xamarin, PairIP…)
            │                        │
            │                  find similar apps that were
            │                  patched: same stack, same
            │                  feature, same SDK
            │                        │
            └──────────► pick the patch level ◄──┘
                         (manifest → resources → bytecode
                          → extension → native)
                                     │
                     build ► test on the phone ► write down decisions
```

## Install

### Claude Code (terminal, desktop or web)
Copy this folder into a skills directory:

```bash
# for every project on your machine
cp -r morphe-patch-builder ~/.claude/skills/

# or just inside your patches repo
cp -r morphe-patch-builder <your-repo>/.claude/skills/
```

Inside [flyboy-patches](https://github.com/flyboy-byte/flyboy-patches) it's already there and
loads automatically.

### Claude apps (claude.ai, desktop, mobile)
1. Zip this folder so the zip contains `morphe-patch-builder/SKILL.md`.
2. Go to **Settings → Capabilities → Skills** and upload the zip.
3. Make sure **code execution** is on, so Claude can run the catalog search.

### Then just ask
> "I want to make a Morphe patch for **&lt;app&gt;** that **&lt;does something&gt;**. I've never made
> one before."

Claude picks up the skill on its own when you talk about Morphe or patching an app.

## The catalog search tool

`scripts/catalog.py` is a small Python script (standard library only) that Claude runs for you,
but you can use it yourself too:

```bash
python3 scripts/catalog.py app "pixel camera"          # every patch for an app
python3 scripts/catalog.py search remove ads           # a feature across all apps
python3 scripts/catalog.py search gallery --app GoogleCamera
python3 scripts/catalog.py stack flutter               # bundles that patch Flutter apps
python3 scripts/catalog.py bundle crimera/piko         # everything in one bundle
python3 scripts/catalog.py apps 50                     # the most-patched apps
python3 scripts/catalog.py update                      # refresh the data
```

Stacks it knows: `react-native`, `flutter`, `webview`, `unity`, `xamarin`, `compose`, `kotlin`,
`obfuscated`, `native-lib`, `pairip`, `gms`.

**Where the data comes from:** [morphe-patches.software](https://morphe-patches.software), the
community patch browser, publishes its whole catalog as one JSON file. A GitHub Action in
flyboy-patches mirrors it every day to the
[`catalog` branch](https://github.com/flyboy-byte/flyboy-patches/tree/catalog) as plain files
(`apps.tsv`, `bundles.tsv`, `patches.tsv`, `by-app/<package>.json`). The script downloads that
mirror (about 10 MB, cached in `~/.cache/morphe-catalog`); if the mirror can't be reached, it pulls
from the site directly and indexes it locally. No account or API key.

The catalog says what patches exist and what they claim to do. It has no source code, so the skill
always reads the bundle's repo before trusting or copying anything.

## What's in this folder

| File | What it's for |
|---|---|
| [`SKILL.md`](SKILL.md) | The workflow Claude follows: intent → search → similar apps → build → test → document |
| [`references/app-stacks.md`](references/app-stacks.md) | How to tell an app's stack from its APK, and how each stack gets patched |
| [`references/morphe-basics.md`](references/morphe-basics.md) | Morphe in one page: patches, fingerprints, extensions, bundles, Manager, tools |
| [`references/porting.md`](references/porting.md) | Cherry-picking from another bundle: research, decisions, provenance, licensing, updates |
| [`scripts/catalog.py`](scripts/catalog.py) | Search the catalog |
| [`scripts/build_index.py`](scripts/build_index.py) | Turn the raw catalog into searchable files (used by the daily mirror and as a fallback) |

The reference files are plain Markdown and worth reading on their own if you're learning.

## New to Morphe? The 60-second version

- **Morphe** patches Android apps on your phone. You give **Morphe Manager** an original APK, pick
  patches, and it installs a modified copy.
- **Patches** come in **bundles**: GitHub repos anyone can publish. You add a bundle to Manager as
  a "source".
- A patch is a small **Kotlin** program. It finds a spot in the app's code with a **fingerprint**
  (a description of one method) and changes it, often by calling a bit of **Java** (an
  "extension") that gets added to the app.
- To make your own bundle, start from
  [MorpheApp/morphe-patches-template](https://github.com/MorpheApp/morphe-patches-template).
  GitHub Actions builds and releases it for you.

The skill walks you through each of these as you need them.

## Ground rules the skill follows

- **Credit and license.** Ported code keeps its license header and gets a note saying where it
  came from. Code with no license is read for ideas, not copied.
- **Honest about risk.** Patches that change what an app sends to its servers (read receipts,
  "online" status, spoofing) can get accounts banned. The skill says so and keeps them off by
  default.
- **No piracy or spying.** It won't help bypass payment or DRM for content you haven't paid for,
  or patch an app to watch someone else.
- **Honest about difficulty.** Flutter AOT, Hermes bytecode and Unity IL2CPP are hard and break on
  every update. The skill says so and looks for an easier route first.

## Credits

Built in [flyboy-byte/flyboy-patches](https://github.com/flyboy-byte/flyboy-patches), from the
method used there for YouTube, Gboard, Facebook, WhatsApp and Pixel Camera. Catalog data from
[morphe-patches.software](https://morphe-patches.software), maintained by the community; each
bundle belongs to its authors. Morphe itself is at [morphe.software](https://morphe.software).
This skill is not affiliated with or endorsed by Morphe.

License: GPL-3.0, like the rest of flyboy-patches.
