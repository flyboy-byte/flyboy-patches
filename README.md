<p align="center">
  <img src="patches-bundle.png" width="96" alt="Flyboy Patches penguin icon">
</p>

<h1 align="center">Flyboy Patches</h1>

<p align="center">
  <strong>Distraction-free, privacy-first versions of the Android apps I actually use.</strong><br>
  No Shorts, no Reels, no algorithmic feeds, no AI slop, no tracking — tuned for a Pixel 9
  (GrapheneOS), plus a Claude skill for building your own Morphe patches.
</p>

<p align="center">
  <a href="https://github.com/flyboy-byte/flyboy-patches/releases/latest"><img src="https://img.shields.io/github/v/release/flyboy-byte/flyboy-patches?label=bundle" alt="Latest bundle release"></a>
  <img src="https://img.shields.io/badge/mode-Morphe%20companion-1793d1" alt="Companion bundle for official Morphe Patches">
  <img src="https://img.shields.io/badge/apps-9-34a853" alt="9 apps">
  <img src="https://img.shields.io/badge/tested%20on-Pixel%209-34a853" alt="Tested on Pixel 9">
  <img src="https://img.shields.io/badge/license-GPLv3-informational" alt="GPLv3">
</p>

<p align="center">
  <a href="#add-it-to-morphe"><b>Add it</b></a> ·
  <a href="#whats-in-the-bundle"><b>Apps &amp; patches</b></a> ·
  <a href="#build-your-own-patches-with-claude"><b>Claude skill</b></a> ·
  <a href="#how-this-repo-works"><b>How it works</b></a> ·
  <a href="#license"><b>License</b></a>
</p>

<p align="center"><sub>Unofficial companion bundle for <a href="https://github.com/MorpheApp/morphe-patches">Morphe Patches</a> (~2.1 MB).</sub></p>

---

## Add it to Morphe

In **Morphe Manager → Sources → +**, paste:

```
https://github.com/flyboy-byte/flyboy-patches
```

> [!TIP]
> **Stacks cleanly alongside official Morphe Patches!**
> Enable **Morphe Patches** for YouTube / YT Music / Reddit updates, **plus Flyboy Patches** for
> standalone YouTube `Remove Shorts` and all custom apps below — zero `MORPHE_BRANDING.TXT` collisions.

---

## What's in the bundle

What has actually been checked on a phone, versus what merely builds:

| | App | Short summary | Status |
|---|---|---|---|
| ✅ | **YouTube** | Standalone `Remove Shorts` (playback, bottom tab, feed shelves & Search cards) + `Hide Shorts shortcut & widget` | Stacks cleanly with official Morphe. [Decisions](docs/YOUTUBE_DECISIONS.md) |
| ✅ | **Gboard** | Local-only typing stats on device (no letters stored) | Works on Pixel 9 (GrapheneOS). Off by default. [Details](#gboard-typing-capture) |
| ✅ | **Facebook** | Marketplace only — strips Feed, Reels, Watch, fake prices, ads & blocked sellers | Works on `585`; `589`/`591` & newer filters added. [Resume](docs/FACEBOOK_RESUME.md) |
| 🚧 | **Pixel Camera** | Opens Ente / third-party gallery, Add Me without EdgeTPU, Pixel 11 Looks | Upstream-verified. [Details](docs/PIXELCAMERA.md) |
| 🚧 | **WhatsApp** | Share multiple photos, Clone app, privacy & Meta AI toggles | Share helper checked pre-login; SMS rejected on clone. [Resume](docs/WHATSAPP_RESUME.md) |
| 🚧 | **Instagram** | Start on Following, hide Reels tab/scrolling/Explore/Threads/AI & ads | `459.0.0.47.68`, off by default. [Provenance](docs/INSTAGRAM_PROVENANCE.md) |
| 🚧 | **X (NewX)** | Live **Flyboy X Settings** menu — Grok (visible by default), Spaces, Communities, For You, ads, keywords, canonical URLs | `12.45.1–12.48.1`, off by default. [Provenance](docs/X_PROVENANCE.md) |
| ✅ | **Snapchat** | Chat-only — drops Discover, Spotlight, Map, Games, My AI & Team Snapchat (SQL + shortcut bar + rows), AMOLED dark; keeps friend stories in Chat | `14.37.0.56`, APKM required, off by default. |
| 🚧 | **Pinterest** | Removes sponsored & AI-labeled Pins; kills AppsFlyer, Google Engage, trackers, ad views & tracking params | `14.39.0–14.47.0`, off by default. |

<sub>For **Reddit** anti-slop setup on official Morphe, enable: keyword filter regex, hide For You tab, hide Communities shelf, hide Answers preview, hide Ask button, hide "People also search for", and disable home auto-refresh.</sub>

> [!WARNING]
> Modified **WhatsApp** and **Snapchat** clients can get your account banned. Only test them on a
> number or account you can afford to lose.

<details>
<summary><b>Full patch breakdown by app</b></summary>

<br>

| App | Target version(s) | Patches added / customized here |
|---|---|---|
| **YouTube** | `21.35.448` | 2 patches: Remove Shorts (blocks playback, hides bottom-bar tab, filters Shorts shelves & generic Search/feed cards via lazy protobuf inspection), Hide Shorts shortcut & widget |
| **Gboard** | `18.5.4.993608717` | 1 patch: Typing capture (local) — pair with **Clone app** |
| **Facebook** | `591.1.0.61.56`, `589.0.0.103.55`, `585.0.0.47.54` | 1 patch + in-app settings menu: Marketplace-only tab bar, ad & update-prompt blocks (`Hushfacebook v0.29.0`), fake/stand-in price filter (`$1`, `$123`, `$1234`, `$1111`, `$999999`), optional `$0` toggle, title-word filter, blocked seller ID list, chat privacy toggles |
| **Pixel Camera** | See [PIXELCAMERA.md](docs/PIXELCAMERA.md) | 9 patches: Third-party gallery (Ente or default), Add Me without EdgeTPU, Pixel 11 Camera Looks, Quick Access, Creator Suite, Portrait, Photo saving, clone |
| **WhatsApp** | `2.26.49.97` / `2.26.48.72` | 12 patches: Share multiple photos, Clone WhatsApp, typing, last seen, view once, Meta AI, read receipts, keep deleted messages (4/5-param revoke), and more |
| **Instagram** | `459.0.0.47.68` | 9 patches: Start Home on Following, Hide Reels tab, Disable Reels scrolling, Hide Reels & suggested slop in feed, Hide Explore grid, Hide Threads banner, Hide ads, Hide Meta AI, Remove advertising ID |
| **X (NewX)** | `12.45.1–12.48.1` | 12 patches: Live Flyboy X Settings menu, keyword filter, open canonical URLs, Hide For You / Grok / Spaces / Communities tabs, Hide Grok in drawer, Hide new posts pill, Hide ads & AI-disclosed slop, Hide premium upsell, Disable video scrolling, Hide Spaces bar, Remove share tracking |
| **Snapchat** | `14.37.0.56`, `14.33.1.0` | 12 patches: Remove Stories/Discover (friend story rings stay in Chat), Spotlight, Map & Games tabs, Hide My AI & Team Snapchat (SQL contact filter + row filter), Hide My AI & Games chat pills (shortcut-bar model filter), Start on Chat, AMOLED dark theme, Disable ads, Disable location, Spoof Snapchat signature |
| **Pinterest** | `14.39.0–14.47.0` | 7 patches: Hide sponsored and AI-labeled Pins, Disable AppsFlyer tracking, Disable Google Engage (manifest + worker), Disable third-party trackers (AdMob, Bugsnag, Firebase, Privacy Sandbox, `AD_ID`), Neutralize advertising ID, Hide ad views, Sanitize shared & copied links (offline) |

</details>

<details>
<summary><b>Where each app's code came from</b></summary>

<br>

| App | Ported from | Credit &amp; notes |
|---|---|---|
| Facebook | [Hushfacebook](https://github.com/SysAdminDoc/Hushfacebook) | [FACEBOOK_PROVENANCE.md](docs/FACEBOOK_PROVENANCE.md) |
| Instagram | [HushGram](https://github.com/SysAdminDoc/HushGram) | [INSTAGRAM_PROVENANCE.md](docs/INSTAGRAM_PROVENANCE.md) |
| X (NewX) | [crimera/piko](https://github.com/crimera/piko) | [X_PROVENANCE.md](docs/X_PROVENANCE.md) |
| Snapchat | [josselinonduty/morphe-patches](https://github.com/josselinonduty/morphe-patches) | Chat-only subset, standalone (no settings UI bloat), all off by default |
| Pinterest | [browzomje/browzomje-patches](https://github.com/browzomje/browzomje-patches) | Privacy & ad-view subset, offline URL stripper, all off by default |
| WhatsApp | [MightyMichs-Patches](https://github.com/mich111discord/MightyMichs-Patches), [WaEnhancer](https://github.com/Dev4Mod/WaEnhancer) | [WHATSAPP_RESEARCH.md](docs/WHATSAPP_RESEARCH.md) |
| Pixel Camera | [Gamer92000](https://github.com/Gamer92000/pixelcamera-patches), [matteomorganti](https://github.com/matteomorganti/pixel10pro-camera-patches), [Akshayykadam](https://github.com/Akshayykadam/Pixel-Camera) | [PIXELCAMERA.md](docs/PIXELCAMERA.md) |
| YouTube, Gboard | Written here | [YOUTUBE_DECISIONS.md](docs/YOUTUBE_DECISIONS.md), [GBOARD_DECISIONS.md](docs/GBOARD_DECISIONS.md) |

How to pull in upstream updates: [UPSTREAM_SYNC.md](docs/UPSTREAM_SYNC.md).

</details>

<details>
<summary><b id="gboard-typing-capture">Gboard typing capture: what it records</b></summary>

<br>

Pin Gboard `18.5.4.993608717-release-arm64-v8a` (clean APK from a trusted source). Select
**Typing capture (local)** together with **Clone app** so it installs beside Play Gboard.

| | |
|---|---|
| **Stored** | Gap buckets for keys and deletes, word lengths, autocorrect edit distance, undos, per-field counts, app package &amp; category |
| **Never stored** | Letters, key identities, exact timings, numbers as words. Password, email, URL, number, name, address &amp; incognito fields are skipped |
| **Optional** | **Record taps** (keyboard half), **Word samples** (common-word autocorrect fixes, kept 7 days) |
| **Where** | Clone's no-backup storage (`no_backup/capture/cap-YYYYMMDD.jsonl`), kept 14 days |
| **Controls** | Summary, **Export to Downloads now** (`Downloads/gboard-capture/`), Pause, hourly auto-export, Delete all |

Only run it on a phone whose owner knows it is active. Docs:
[GBOARD_RESEARCH.md](docs/GBOARD_RESEARCH.md), [GBOARD_DECISIONS.md](docs/GBOARD_DECISIONS.md),
[GBOARD_RESUME.md](docs/GBOARD_RESUME.md).

</details>

---

## Build your own patches with Claude

**[Morphe Patch Builder](.claude/skills/morphe-patch-builder)** is a Claude skill that turns
*"I want this app to do X"* into a working Morphe patch.

It searches **800+ public Morphe bundles** (18,000+ patches, 2,200+ apps) for existing work, reads
the actual source, and builds from the best pieces with credit. When nobody has patched an app yet,
it detects the stack (Kotlin, React Native, Flutter, webview, Unity…) and learns from similar apps.

```bash
cp -r .claude/skills/morphe-patch-builder ~/.claude/skills/
```

Then ask Claude: *"Build a Morphe patch that removes the ads in &lt;app&gt;."*
Setup, examples, and catalog search docs:
**[skill README](.claude/skills/morphe-patch-builder/README.md)**.

---

## How this repo works

```
upstream Morphe ─┐
other bundles ───┼─► claude/<topic> branch (CI + unit tests)
new patches ─────┘          │ PR
                            ▼
                    main ─► GitHub release (.mpp, ~17 MB)
                                    │
                                    ▼
                    Morphe Manager on Pixel 9

morphe-patches.software ─daily─► catalog branch (search index)
```

| Want to… | Read |
|---|---|
| Sync upstream, release, or patch on a phone | [docs/PROCESS.md](docs/PROCESS.md) |
| Work in this repo with an AI | [CLAUDE.md](CLAUDE.md) |
| Search all community patches | `python3 .claude/skills/morphe-patch-builder/scripts/catalog.py app <app>` |
| Browse the raw catalog | [`catalog` branch](https://github.com/flyboy-byte/flyboy-patches/tree/catalog) |

<details>
<summary><b>Repo layout</b></summary>

<br>

| Path | Contents |
|---|---|
| `patches/src/main/kotlin/app/morphe/patches/<app>/` | Patches, one folder per app (custom YouTube patches live in `youtube/custom/`) |
| `extensions/<app>/` | Java code merged into patched apps (all 7 custom extensions total ~105 KB) |
| `docs/` | Per-app research, decisions, provenance, resume notes &amp; playbook |
| `.claude/skills/morphe-patch-builder/` | Self-contained Claude skill &amp; catalog tool |
| `.github/workflows/` | `build.yml` (release), `branch-build.yml` (CI + tests), `catalog-sync.yml` (daily) |
| `tools/` | `apk_xray.py`, `check_repo.py`, `check_upstreams.py`, `smoke_test.sh` |
| `patches-bundle.json` | Metadata &amp; download link read by Morphe Manager |

</details>

---

## License

GPLv3 with the additional Section 7 terms from the upstream project. See [LICENSE](LICENSE) and
[NOTICE](NOTICE). Both must stay with any copy you distribute, and the "Morphe" name and logos may
not be used for this fork. Ported code keeps its original license and credit.
