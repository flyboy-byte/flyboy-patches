# Flyboy Patches: notes for AI sessions

A personal fork of Morphe Patches (Android app patches applied with Morphe Manager). Owner:
flyboy-byte. Target phone: Pixel 9.

## Start here
- **Making, porting or fixing any patch:** use the `morphe-patch-builder` skill in
  `.claude/skills/morphe-patch-builder/` (Claude Code loads it automatically). It searches every
  public Morphe bundle (`scripts/catalog.py`), finds similar apps by tech stack when an app has
  no patches, and has the porting method this repo uses.
- **How this fork runs** (sync with upstream, releases, phone testing): `docs/PROCESS.md`.
- **Per app:** `docs/<APP>_RESEARCH.md`, `_DECISIONS.md`, `_PROVENANCE.md`, `_RESUME.md`. Read the
  app's docs before touching its patches, and update them when you change something.

- **Cloud build tooling:** `tools/cloud/morphe-setup.sh` (needs open network access).
- **Pipeline tools:** `tools/apk_xray.py` (pre-patch APK inspector, risk/D8/anchor scan),
  `tools/smoke_test.sh` (post-install ADB ART verify + crash/push/integrity scan),
  `tools/check_repo.py` (metadata + setup-script drift + patch lint),
  `tools/check_upstreams.py` (checks `docs/UPSTREAM_SYNC.md` pins; run weekly by
  `upstream-watch.yml`).
- **Libre 3 watch work:** moved to private repo `flyboy-byte/extraction` (`docs/LIBRE3_RESUME.md`, `tools/libre3-watch/`).

## Rules that bite
- Every push to `main` builds and publishes a GitHub release (`build.yml`). Work on a
  `claude/<topic>` branch (built by `branch-build.yml`, no release) and merge with a PR.
- Docs-only commits and PR titles get `[skip ci]`.
- A release needs the version bumped in both `gradle.properties` and `patches-bundle.json`
  (`version` and the `.mpp` name in `download_url`). `patches-bundle.json` must not have a
  `public_key` field.
- New patches go in their own folders (`patches/src/main/kotlin/app/morphe/patches/<app>/`,
  extensions in `extensions/<app>/`); keep edits to upstream files small and list them in the
  app's decisions doc.
- Ported code keeps its license header and gets a provenance entry.
- `gh pr create` doesn't work from Claude cloud sessions: use
  `gh api repos/flyboy-byte/flyboy-patches/pulls -f title=... -f head=... -f base=main`.
- Build logs: `gh api repos/flyboy-byte/flyboy-patches/actions/jobs/<job id>/logs`, search for
  lines starting with `e:`.

## Catalog mirror
`.github/workflows/catalog-sync.yml` copies the morphe-patches.software catalog to the `catalog`
branch daily (apps.tsv, bundles.tsv, patches.tsv, by-app/<package>.json). That branch is
rebuilt on every run; never commit to it by hand.
