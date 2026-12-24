<p align="center">
  <img src="patches-bundle.png" width="96" alt="Flyboy Patches penguin icon">
</p>

<h1 align="center">Flyboy Patches</h1>

<p align="center">
  <strong>A personal Morphe patch bundle for a Pixel 9, plus a Claude skill<br>
  that helps anyone build their own patches.</strong><br>
  YouTube without Shorts, Pixel Camera that opens your own gallery, Facebook as Marketplace only,
  and more.
</p>

<p align="center">
  <a href="https://github.com/flyboy-byte/flyboy-patches/releases/latest"><img src="https://img.shields.io/github/v/release/flyboy-byte/flyboy-patches?label=bundle" alt="Latest bundle release"></a>
  <img src="https://img.shields.io/badge/apps-8-1793d1" alt="8 apps">
  <img src="https://img.shields.io/badge/tested%20on-Pixel%209-34a853" alt="Tested on Pixel 9">
  <img src="https://img.shields.io/badge/Claude%20skill-morphe--patch--builder-d97757" alt="Claude skill">
  <img src="https://img.shields.io/badge/license-GPLv3-informational" alt="GPLv3">
</p>

<p align="center">
  <a href="#add-it-to-morphe"><b>Add it</b></a> •
  <a href="#whats-in-the-bundle"><b>Patches</b></a> •
  <a href="#build-your-own-patches-with-claude"><b>Build your own</b></a> •
  <a href="#how-this-repo-works"><b>How it works</b></a> •
  <a href="#license"><b>License</b></a>
</p>

> [!NOTE]
> An independent, modified fork of [Morphe Patches](https://github.com/MorpheApp/morphe-patches)
> (itself based on [ReVanced](https://github.com/ReVanced)). It is **not** the official Morphe
> project and is not affiliated with or endorsed by Morphe. Every upstream Morphe patch is still
> included; this fork adds to it.

---

## Add it to Morphe

In **Morphe Manager → Sources → +**, add:

```
https://github.com/flyboy-byte/flyboy-patches
```

The source card should say **Flyboy Patches**. Releases are built automatically on every merge.

> [!IMPORTANT]
> **Select patches from Flyboy Patches only.** It already contains all of Morphe's patches.
> Turning on the official Morphe source too makes the branding patch run twice, and the patch
> fails with `File already exists: MORPHE_BRANDING.TXT`.

---

## What's in the bundle

What has actually been checked on a phone, versus what only builds:

| | App | What this fork adds | Notes |
|---|---|---|---|
| ✅ | **YouTube** | **Remove Shorts**: hidden everywhere, and Shorts links open in the normal player | Works on a Pixel 9, YouTube 21.35.448. [Decisions](docs/YOUTUBE_DECISIONS.md) |
| ✅ | **Gboard** | **Typing capture (local)**: typing statistics on the phone only, no letters stored | Runs on a Pixel 9 (GrapheneOS). Off by default. [Details below](#gboard-typing-capture) |
| ✅ | **Facebook** | **Marketplace only** for 591.1.0.61.56, 589.0.0.103.55 & 585.0.0.47.54: Marketplace, notifications and profile tabs; Hushfacebook `v0.29.0` ad, update-prompt, fake/free price & blocked-seller filters | Marketplace, login and chat work on 585; 589/591 & newer ad/price/seller hooks untested. [Resume](docs/FACEBOOK_RESUME.md) |
| 🚧 | **Pixel Camera** | **Use third-party gallery** (thumbnail opens Ente or any default gallery), **Add Me without the EdgeTPU**, Pixel 11 Camera Looks, Quick Access, Creator Suite | Verified upstream on other Pixels; not yet on this Pixel 9. [Details](docs/PIXELCAMERA.md) |
| 🚧 | **WhatsApp** | 12 patches: **Share multiple photos** + **Clone WhatsApp** (recommend `2.26.49.97`), plus typing, last seen, view once, Meta AI and more (`2.26.48.72`) | Share helper verified pre-login; SMS verification rejected on re-signed clone. All off by default. [Resume](docs/WHATSAPP_RESUME.md) |
| 🚧 | **Instagram** | 9 experimental patches for 459.0.0.47.68: Start Home on Following, Hide ads, Hide Meta AI, Disable Reels scrolling, Hide Reels tab, Hide Reels & suggested slop in feed, Hide Explore grid, Hide Threads banner, Remove advertising ID | Untested. All off by default. [Provenance](docs/INSTAGRAM_PROVENANCE.md) |
| 🚧 | **X (NewX)** | 7 experimental productivity patches for 12.45.1–12.48.1: Hide For You tab, Hide Grok/Spaces/Communities tabs, Hide ads/AI-disclosed/timeline slop, Hide premium upsell, Disable video scrolling, Hide Spaces bar, Remove share tracking params | Untested. All off by default. [Provenance](docs/X_PROVENANCE.md) |
| 🚧 | **Snapchat** | 10 experimental Chat-only patches for `14.37.0.56` & `14.33.1.0`: Remove Stories/Discover, Spotlight, Map & Games tabs (friends' story rings stay in Chat), Hide My AI & Team Snapchat, Start on Chat, Disable ads & location, Spoof Snapchat signature | Untested. APKM required. All off by default — test account only. |
| ✅ | **Reddit** | Morphe's patches + **anti-slop defaults** (default adult/slop keyword regex, hide For You tab, Communities shelf, Answers/Ask AI, People also search for, auto-refresh off) | Configurable in-app. [Upstream list](docs/UPSTREAM_README.md) |
| ✅ | **YouTube Music** | Morphe's own patches, unchanged | As upstream. [Upstream list](docs/UPSTREAM_README.md) |

> [!WARNING]
> Modified WhatsApp and Snapchat clients can get your account banned. Only use them on a number/account you can lose.

<details>
<summary><b>Where each app's code came from</b></summary>

<br>

| App | Ported from | Credit and changes |
|---|---|---|
| Facebook | [Hushfacebook](https://github.com/SysAdminDoC/Hushfacebook) | [FACEBOOK_PROVENANCE.md](docs/FACEBOOK_PROVENANCE.md) |
| Instagram | [HushGram](https://github.com/SysAdminDoc/HushGram) | [INSTAGRAM_PROVENANCE.md](docs/INSTAGRAM_PROVENANCE.md) |
| X (NewX) | [crimera/piko](https://github.com/crimera/piko) | [X_PROVENANCE.md](docs/X_PROVENANCE.md) |
| Snapchat | [josselinonduty/morphe-patches](https://github.com/josselinonduty/morphe-patches) | Chat-only subset, standalone (no settings UI bloat), all off by default |
| WhatsApp | [MightyMichs-Patches](https://github.com/mich111discord/MightyMichs-Patches), lookups from [WaEnhancer](https://github.com/Dev4Mod/WaEnhancer) | [WHATSAPP_RESEARCH.md](docs/WHATSAPP_RESEARCH.md) |
| Pixel Camera | [Gamer92000/pixelcamera-patches](https://github.com/Gamer92000/pixelcamera-patches), [matteomorganti/pixel10pro-camera-patches](https://github.com/matteomorganti/pixel10pro-camera-patches), [Akshayykadam/Pixel-Camera](https://github.com/Akshayykadam/Pixel-Camera) | [PIXELCAMERA.md](docs/PIXELCAMERA.md) |
| YouTube, Gboard | Written here | [YOUTUBE_DECISIONS.md](docs/YOUTUBE_DECISIONS.md), [GBOARD_DECISIONS.md](docs/GBOARD_DECISIONS.md) |

How to pull in later upstream changes for each source: [UPSTREAM_SYNC.md](docs/UPSTREAM_SYNC.md).

</details>

<details>
<summary><b id="gboard-typing-capture">Gboard typing capture: what it records</b></summary>

<br>

Pin Gboard `18.5.4.993608717-release-arm64-v8a` (original APK from a source you trust). Select
**Typing capture (local)** together with **Clone app** so the patched copy installs beside Play
Gboard.

| | |
|---|---|
| **Stored** | Gap buckets for keys and deletes, word lengths, autocorrect kept/changed with edit distance, autocorrect undos, per-field typed/deleted counts, app package and category |
| **Never stored** | Letters, key identities, exact timings, numbers as words. Password, email, URL, number, name, address and incognito fields are skipped entirely |
| **Optional** | **Record taps** (which keyboard half), **Word samples** (autocorrect fixes that are one of ~5,100 common words, kept 7 days) |
| **Where** | The clone's no-backup storage, `no_backup/capture/cap-YYYYMMDD.jsonl`, kept 14 days |
| **Controls** | Summary, **Export to Downloads now** (`Downloads/gboard-capture/`), Pause, hourly auto-export, Delete all |

Only use it on a phone whose owner knows it is running. Research, decisions and handoff notes:
[GBOARD_RESEARCH.md](docs/GBOARD_RESEARCH.md), [GBOARD_DECISIONS.md](docs/GBOARD_DECISIONS.md),
[GBOARD_RESUME.md](docs/GBOARD_RESUME.md).

</details>

---

## Build your own patches with Claude

**[Morphe Patch Builder](.claude/skills/morphe-patch-builder)** is a Claude skill that turns
"I want this app to do X" into a working Morphe patch, even if you've never made one.

It searches **every public Morphe bundle** (800+ bundles, 18,000+ patches, 2,200+ apps) for work
that already exists, reads the real source, and builds your patch from the best pieces, with
credit. When nobody has patched your app, it works out how the app was built (Kotlin, React
Native, Flutter, webview, Unity…) and learns from apps built the same way.

```bash
cp -r .claude/skills/morphe-patch-builder ~/.claude/skills/
```

Then ask Claude: *"I want to make a Morphe patch that removes the ads in &lt;app&gt;."*
Install for the Claude apps, examples and the catalog search tool:
**[skill README](.claude/skills/morphe-patch-builder/README.md)**.

---

## How this repo works

```
upstream Morphe ─┐
other bundles ───┼─► claude/<topic> branch (test build)
new patches ─────┘          │ PR
                            ▼
                    main ─► GitHub release (.mpp)
                                    │
                                    ▼
                    Morphe Manager on the phone

morphe-patches.software ─daily─► catalog branch (search data)
```

| Want to… | Read |
|---|---|
| Sync with upstream, release, patch on the phone | [docs/PROCESS.md](docs/PROCESS.md) |
| Work here with an AI | [CLAUDE.md](CLAUDE.md) |
| Search all community patches | `python3 .claude/skills/morphe-patch-builder/scripts/catalog.py app <app>` |
| See the raw catalog | [`catalog` branch](https://github.com/flyboy-byte/flyboy-patches/tree/catalog) |

<details>
<summary><b>Repo layout</b></summary>

<br>

| Path | What's there |
|---|---|
| `patches/src/main/kotlin/app/morphe/patches/<app>/` | Patches, one folder per app. This fork's YouTube additions are in `youtube/custom/` |
| `extensions/<app>/` | Java code merged into patched apps |
| `docs/` | Per-app research, decisions, provenance and resume notes; the process playbook |
| `.claude/skills/morphe-patch-builder/` | The Claude skill |
| `.github/workflows/` | `build.yml` (release on `main`), `branch-build.yml` (test builds), `catalog-sync.yml` (daily catalog mirror) |
| `patches-bundle.json` | What Morphe Manager reads: version and download link |

</details>

---

## License

GPLv3 with the additional Section 7 terms from the upstream project. See [LICENSE](LICENSE) and
[NOTICE](NOTICE). Both must stay with any copy you distribute, and the "Morphe" name and logos may
not be used for this fork. Ported code keeps its original license and credit.
