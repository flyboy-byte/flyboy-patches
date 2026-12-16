#!/usr/bin/env python3
"""Turn the morphe-patches.software catalog (bundles.json) into files an AI or a person can grep.

Usage: build_index.py <bundles.json> <out dir>

Writes into <out dir>:
  bundles.json        the catalog exactly as downloaded
  bundles.tsv         one row per bundle (repo, stars, patch count, target apps, ...)
  patches.tsv         one row per patch (repo, packages, versions, name, default, description)
  apps.tsv            one row per app package (name, bundle count, patch count, top repos)
  by-app/<pkg>.json   every bundle and patch for one app package, sorted by stars
  README.md           what these files are and when they were made

Only the standard library is used, so it runs on a bare GitHub runner and in any sandbox.
"""

import datetime as dt
import json
import os
import re
import sys
from collections import defaultdict

ANY = "*"  # a patch with no compatibility key applies to any app


def clean(text):
    """One line, no tabs, so TSV rows stay one per line."""
    if text is None:
        return ""
    return re.sub(r"\s+", " ", str(text)).strip()


def iso(ms):
    if not ms:
        return ""
    return dt.datetime.fromtimestamp(ms / 1000, dt.timezone.utc).strftime("%Y-%m-%d")


def find_compat_table(catalog):
    """The catalog stores each distinct compatibility list once, in a top-level list of lists, and
    patches point at it by index (compatiblePackagesKey or compatibilityKey). The key name of that
    table is not documented, so find it by shape."""
    best = None
    for key, value in catalog.items():
        if key == "bundles" or not isinstance(value, list) or not value:
            continue
        sample = value[0]
        if isinstance(sample, list) and (not sample or isinstance(sample[0], dict)):
            if any(isinstance(e, list) and e and "packageName" in e[0] for e in value[:50]):
                if best is None or len(value) > len(catalog[best]):
                    best = key
    return catalog.get(best, []) if best else []


def compat_for(patch, table):
    key = patch.get("compatiblePackagesKey", patch.get("compatibilityKey"))
    if key is None:
        inline = patch.get("compatiblePackages")
        return inline if isinstance(inline, list) else None
    if isinstance(key, int) and 0 <= key < len(table):
        return table[key]
    return None


def versions_of(entry):
    out = []
    for t in entry.get("targets") or []:
        if not isinstance(t, dict):
            continue
        v = t.get("version")
        if v:
            out.append(v + (" (experimental)" if t.get("isExperimental") else ""))
        elif t.get("isExperimental"):
            out.append("any (experimental)")
    return out


def main(src, out):
    with open(src, encoding="utf-8") as f:
        raw = f.read()
    catalog = json.loads(raw)
    bundles = catalog.get("bundles", [])
    table = find_compat_table(catalog)

    os.makedirs(os.path.join(out, "by-app"), exist_ok=True)
    with open(os.path.join(out, "bundles.json"), "w", encoding="utf-8") as f:
        f.write(raw)

    app_names = {}
    per_app = defaultdict(list)  # package -> list of bundle dicts (patches filtered to that app)
    patch_rows = []
    bundle_rows = []

    for b in bundles:
        repo = b.get("repo", "")
        source = b.get("source", "github")
        url = {"github": "https://github.com/", "codeberg": "https://codeberg.org/",
               "gitlab": "https://gitlab.com/"}.get(source, f"{source}:") + repo
        stars = b.get("stars") or 0
        bundle_rows.append([
            repo, source, url, clean(b.get("name")), clean(b.get("author")), str(stars),
            str(b.get("patchCount", len(b.get("patches") or []))), iso(b.get("updatedAt")),
            ",".join(b.get("targetApps") or []), clean(b.get("repoDescription")),
            b.get("deepLink", ""),
        ])
        app_patches = defaultdict(list)
        for p in b.get("patches") or []:
            compat = compat_for(p, table)
            pkgs, versions = [], []
            if compat:
                for entry in compat:
                    if not isinstance(entry, dict) or not entry.get("packageName"):
                        continue
                    pkg = entry["packageName"]
                    pkgs.append(pkg)
                    if entry.get("name"):
                        app_names.setdefault(pkg, entry["name"])
                    versions += [f"{pkg}@{v}" for v in versions_of(entry)]
            if not pkgs:
                pkgs = [ANY]
            patch_rows.append([
                repo, ",".join(pkgs), ";".join(versions), clean(p.get("name")),
                "yes" if p.get("default") else "no", "yes" if p.get("preRelease") else "no",
                clean(p.get("category")), clean(p.get("description")), str(stars),
            ])
            slim = {k: p[k] for k in ("name", "description", "default", "category", "preRelease", "options") if k in p}
            slim["versions"] = versions
            for pkg in pkgs:
                app_patches[pkg].append(slim)
        for pkg, plist in app_patches.items():
            per_app[pkg].append({
                "repo": repo, "url": url, "stars": stars, "updated": iso(b.get("updatedAt")),
                "author": b.get("author"), "description": b.get("repoDescription"),
                "changelogUrl": b.get("changelogUrl"), "deepLink": b.get("deepLink"),
                "patches": plist,
            })

    def write_tsv(name, header, rows):
        with open(os.path.join(out, name), "w", encoding="utf-8") as f:
            f.write("\t".join(header) + "\n")
            for r in rows:
                f.write("\t".join(r) + "\n")

    write_tsv("bundles.tsv", ["repo", "source", "url", "name", "author", "stars", "patches",
                              "updated", "target_apps", "description", "add_link"],
              sorted(bundle_rows, key=lambda r: -int(r[5])))
    write_tsv("patches.tsv", ["repo", "packages", "versions", "patch", "default", "prerelease",
                              "category", "description", "stars"],
              sorted(patch_rows, key=lambda r: (r[1], -int(r[8]), r[0], r[3])))

    app_rows = []
    for pkg, blist in per_app.items():
        blist.sort(key=lambda x: -x["stars"])
        n = sum(len(x["patches"]) for x in blist)
        app_rows.append([pkg, clean(app_names.get(pkg, "")), str(len(blist)), str(n),
                         ",".join(x["repo"] for x in blist[:8])])
        fname = "_any" if pkg == ANY else re.sub(r"[^A-Za-z0-9._-]", "_", pkg)
        with open(os.path.join(out, "by-app", fname + ".json"), "w", encoding="utf-8") as f:
            json.dump({"package": pkg, "name": app_names.get(pkg), "bundles": blist}, f,
                      indent=1, ensure_ascii=False)
    write_tsv("apps.tsv", ["package", "name", "bundles", "patches", "top_repos_by_stars"],
              sorted(app_rows, key=lambda r: -int(r[3])))

    now = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    with open(os.path.join(out, "README.md"), "w", encoding="utf-8") as f:
        f.write(f"""# Morphe community patch catalog (mirror)

Mirrored from https://morphe-patches.software/data/bundles.json on {now} by
`.github/workflows/catalog-sync.yml` on `main`. This branch is rebuilt from scratch on every run;
do not commit to it by hand.

{len(bundles)} bundles, {len(patch_rows)} patches, {len(per_app)} app packages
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
""")
    print(f"{len(bundles)} bundles, {len(patch_rows)} patches, {len(per_app)} packages, "
          f"compat table: {len(table)} entries")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
