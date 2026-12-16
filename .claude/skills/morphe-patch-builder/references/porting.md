# Cherry-picking a patch from another bundle

This is the method that has worked on every app in flyboy-patches (YouTube, Gboard, Facebook,
WhatsApp): research several sources, take the best pieces, write down where everything came from.

## 1. Research
- `catalog.py app <pkg>` and `catalog.py search <feature>`: list every bundle that touches the app
  or the feature.
- For the top candidates, read the real source at the newest commit and record: repo, commit SHA,
  date, path, license, app version it targets, and how it finds its anchors.
- Compare approaches. Typical differences: fingerprints on names (break every release) vs. on
  strings/shapes (survive); always-on vs. a setting; one hook vs. many; silent failure vs. a
  logged one. Also look outside Morphe: Xposed/LSPosed modules (they find the same methods at
  runtime with DexKit; their lookups translate into fingerprints) and ReVanced forks.
- Write it up as `docs/<APP>_RESEARCH.md`: sources read, what each does, verified vs. inferred.

## 2. Decide with the person
Turn their intent into a short list: keep, change, drop. Examples: "Marketplace only, no feed",
"every WhatsApp patch off by default", "keep Shorts removal, drop the patch that fights it".
Record it as `docs/<APP>_DECISIONS.md`, including what upstream files you had to edit, so they can
be re-applied after an update.

## 3. Port
- Copy the files with their paths, so a later upstream fix can be diffed in. Rename the package
  to your bundle's.
- Keep the original license header; add "Modified for <your bundle>" where you changed a file.
- Strip what the person didn't ask for (settings screens, unrelated hooks, telemetry), but keep
  dependencies the kept patches need.
- Replace fragile anchors with sturdier ones when you can, and make a missing anchor fail or log
  loudly.
- Keep a provenance table (`docs/<APP>_PROVENANCE.md`): file here, upstream path, changes.

## 4. Version and release
Bump the bundle version, build on a branch, read the log, merge, and have the person test on the
phone. Note the tested app version and device in the decisions doc.

## 5. Keep it updated
When the source bundle or the app updates: diff the source repo from your recorded commit to its
new one, re-apply your listed edits, re-check anchors on the new app version, and update the docs.

## Licensing
Most Morphe/ReVanced bundles are GPL-3.0 (some with section 7 terms: keep notices, don't use the
Morphe name or logo for your fork). GPL code stays GPL in your bundle, with credit. If a repo has
no license, you may read it to learn the technique, but don't copy its code; write your own.
