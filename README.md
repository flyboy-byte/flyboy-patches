# Morphe community patch catalog (mirror)

Mirrored from https://morphe-patches.software/data/bundles.json on 2027-01-02 16:16 UTC by
`.github/workflows/catalog-sync.yml` on `main`. This branch is rebuilt from scratch on every run;
do not commit to it by hand.

1011 bundles, 23906 patches, 2642 app packages
(a package of `*` means a patch that applies to any app).

| File | What it holds |
|---|---|
| `apps.tsv` | one row per app package: name, bundle count, patch count, top repos by stars |
| `bundles.tsv` | one row per bundle: repo, source URL, stars, patch count, last update, target apps |
| `patches.tsv` | one row per patch: repo, packages, versions, name, on-by-default, description |
| `by-app/<package>.json` | every bundle and patch for one app, most-starred first |
| `bundles.json` | the catalog exactly as downloaded |

The catalog lists what patches exist and what they claim to do. It has no source code: read the
bundle's repo (the `url` column) before porting anything, and check its license.
