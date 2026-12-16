# Morphe patch builder (Claude skill)

A skill that turns Claude into a Morphe patching helper. Tell it the app and what you want
changed; it searches every public Morphe patch bundle for existing work to cherry-pick, and when
nobody has patched your app, it works out the app's tech stack (Kotlin, React Native, Flutter,
webview, Unity…) and learns from similar apps that have been patched.

## Install

**Claude Code:** copy this folder to `~/.claude/skills/morphe-patch-builder/` (all projects) or
to `.claude/skills/morphe-patch-builder/` inside your patches repo.

**Claude apps (claude.ai, desktop, mobile):** zip this folder (the zip must contain the
`morphe-patch-builder/` folder with `SKILL.md` in it) and upload it under
Settings → Capabilities → Skills. Code execution must be on for the catalog search to run.

Then just ask, for example: "I want to make a Morphe patch that removes the ads in <app>."

## What's inside
| File | |
|---|---|
| `SKILL.md` | the workflow Claude follows |
| `scripts/catalog.py` | searches the community catalog (every bundle and patch on morphe-patches.software) |
| `scripts/build_index.py` | turns the raw catalog into searchable files (used by the mirror and as a fallback) |
| `references/app-stacks.md` | how to identify an app's stack and how each one gets patched |
| `references/morphe-basics.md` | how Morphe patches, fingerprints, extensions and bundles work |
| `references/porting.md` | how to cherry-pick a patch from another bundle, with credit |

The catalog data comes from a daily mirror at
https://github.com/flyboy-byte/flyboy-patches/tree/catalog, or straight from
morphe-patches.software if that's unreachable. No account or key is needed.

From https://github.com/flyboy-byte/flyboy-patches. GPL-3.0, like the rest of that repo.
