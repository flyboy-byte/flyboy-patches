#!/usr/bin/env python3
"""Search the Morphe community patch catalog (morphe-patches.software): every public bundle and patch.

  python3 catalog.py app <package or name>   every bundle and patch for an app
  python3 catalog.py search <words...>       patches whose name/description match all words
  python3 catalog.py bundle <owner/repo>     one bundle and all its patches
  python3 catalog.py apps [N]                the N apps with the most patches
  python3 catalog.py stack <stack>           bundles whose patches mention an app stack
                                                             (react-native, flutter, webview, unity, xamarin,
                                                             compose, native-lib, pairip, ...), as worked examples
  python3 catalog.py update                  re-download the mirror

Options: --app <package> narrows `search` to one app; --json prints raw rows.
Data is downloaded on first use into ~/.cache/morphe-catalog (override with CATALOG_DIR) from the
daily mirror on flyboy-byte/flyboy-patches' `catalog` branch, or, if that host is blocked, straight
from morphe-patches.software and indexed locally. `update` refreshes it; it is a day old at most.
"""

import csv
import re
import json
import os
import signal
import subprocess
import sys
import tempfile
import textwrap
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.environ.get("CATALOG_DIR") or os.path.join(os.path.expanduser("~"), ".cache", "morphe-catalog")
# Prebuilt index, refreshed daily by flyboy-byte/flyboy-patches (.github/workflows/catalog-sync.yml).
MIRROR = "https://raw.githubusercontent.com/flyboy-byte/flyboy-patches/catalog/"
# The catalog itself; used if the mirror can't be reached, and indexed locally.
ORIGIN = "https://morphe-patches.software/data/bundles.json"
FILES = ("apps.tsv", "bundles.tsv", "patches.tsv", "README.md")
csv.field_size_limit(10_000_000)


def fetch(url, dest):
    req = urllib.request.Request(url, headers={"User-Agent": "morphe-patch-builder-skill"})
    with urllib.request.urlopen(req, timeout=120) as r, open(dest, "wb") as f:
        f.write(r.read())


def update():
    os.makedirs(DATA, exist_ok=True)
    errors = []
    try:
        for name in FILES:
            fetch(MIRROR + name, os.path.join(DATA, name))
    except Exception as e:  # noqa: BLE001 - any network failure means "try the other source"
        errors.append(f"mirror: {e}")
        try:
            raw = os.path.join(tempfile.gettempdir(), "morphe-bundles.json")
            fetch(ORIGIN, raw)
            subprocess.run([sys.executable, "-I", os.path.join(HERE, "build_index.py"), raw, DATA], check=True)
        except Exception as e2:  # noqa: BLE001
            errors.append(f"origin: {e2}")
            sys.exit("Could not download the catalog (" + "; ".join(errors) + ").\n"
                     "This sandbox may block those hosts. Allow raw.githubusercontent.com or "
                     "morphe-patches.software, or download bundles.json in a browser and run:\n"
                     f"  python3 {os.path.join(HERE, 'build_index.py')} bundles.json {DATA}")
    print(open(os.path.join(DATA, "README.md"), encoding="utf-8").read().split("\n\n")[1], file=sys.stderr)


def rows(name):
    path = os.path.join(DATA, name)
    if not os.path.exists(path):
        update()
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE))


def show_patches(prs, as_json):
    if as_json:
        print(json.dumps(prs, indent=1, ensure_ascii=False))
        return
    for r in prs:
        flags = ("on" if r["default"] == "yes" else "off") + (", pre-release" if r["prerelease"] == "yes" else "")
        print(f"- [{r['repo']} ★{r['stars']}] {r['patch']} ({flags})")
        if r["description"]:
            print(textwrap.fill(r["description"], 86, initial_indent="    ", subsequent_indent="    "))
        if r["versions"]:
            print(textwrap.fill("versions: " + r["versions"].replace(";", ", ")[:300], 86,
                                initial_indent="    ", subsequent_indent="      "))
        else:
            print(f"    apps: {r['packages'].replace(',', ', ')}")


# Words that show up in patch names/descriptions when a bundle deals with a given app stack.
STACKS = {
    "react-native": ["react native", "react-native", "hermes", "index.android.bundle", "jsbundle", "js bundle"],
    "flutter": ["flutter", "dart", "libapp.so", "blutter", "reflutter"],
    "webview": ["cordova", "capacitor", "webview", "ionic", "assets/www", "injects javascript", "inject js", "userscript"],
    "unity": ["unity", "il2cpp", "libil2cpp", "assembly-csharp", "unityplayer"],
    "xamarin": ["xamarin", "maui", "dotnet", ".net assembly", "mono runtime"],
    "compose": ["composable", "jetpack compose", "compose ui", "lazycolumn"],
    "native-lib": ["libc.so", "native code", "native library", "jni", "arm64", "libc", "frida", "hex patch"],
    "pairip": ["pairip", "license check", "licensecheck", "integrity", "play integrity"],
    "obfuscated": ["obfuscat", "redex", "proguard", "r8", "dexguard"],
    "kotlin": ["kotlin", "coroutine"],
    "gms": ["gmscore", "microg", "google sign-in", "play services"],
}


def resolve_app(q):
    q = q.lower()
    apps = rows("apps.tsv")
    exact = [a for a in apps if a["package"].lower() == q or a["name"].lower() == q]
    return exact or [a for a in apps if q in a["package"].lower() or q in a["name"].lower()]


def main(argv):
    as_json = "--json" in argv
    argv = [a for a in argv if a != "--json"]
    app_filter = None
    if "--app" in argv:
        i = argv.index("--app")
        app_filter = argv[i + 1].lower()
        del argv[i:i + 2]
    if not argv or argv[0] in ("-h", "--help", "help"):
        sys.exit(__doc__)
    cmd, args = argv[0], argv[1:]

    if cmd == "update":
        update()
    elif cmd == "apps":
        n = int(args[0]) if args else 40
        for a in rows("apps.tsv")[:n]:
            print(f"{a['patches']:>5} patches {a['bundles']:>3} bundles  {a['package']}  {a['name']}")
    elif cmd == "app":
        matches = resolve_app(" ".join(args))
        if not matches:
            sys.exit("No app matches. Try: catalog.py apps 200 | grep -i <word>")
        if len(matches) > 1 and not any(m["package"].lower() == " ".join(args).lower() for m in matches):
            for a in matches[:30]:
                print(f"{a['package']}  {a['name']}  ({a['patches']} patches, {a['bundles']} bundles)")
            sys.exit("Several apps match; pass the package name.")
        pkg = matches[0]["package"]
        print(f"# {matches[0]['name']} ({pkg}): {matches[0]['patches']} patches in {matches[0]['bundles']} bundles\n")
        show_patches([r for r in rows("patches.tsv") if pkg in r["packages"].split(",")], as_json)
    elif cmd == "search":
        words = [w.lower() for w in args]
        hits = []
        for r in rows("patches.tsv"):
            if app_filter and not any(app_filter in p.lower() for p in r["packages"].split(",")):
                continue
            text = (r["patch"] + " " + r["description"] + " " + r["category"]).lower()
            if all(w in text for w in words):
                hits.append(r)
        hits.sort(key=lambda r: -int(r["stars"] or 0))
        print(f"# {len(hits)} patches match\n")
        show_patches(hits[:200], as_json)
    elif cmd == "stack":
        if not args or args[0] not in STACKS:
            sys.exit("Stacks: " + ", ".join(STACKS) + "\nOr use: search <words> for any other keyword.")
        # Whole-word match, so "unity" doesn't hit "community" or ".so" hit "also".
        pat = re.compile("|".join(r"(?<![a-z0-9])" + re.escape(w) + r"(?![a-z0-9])" for w in STACKS[args[0]]))
        per_repo = {}
        for r in rows("patches.tsv"):
            if pat.search((r["patch"] + " " + r["description"]).lower()):
                per_repo.setdefault(r["repo"], []).append(r)
        for b in rows("bundles.tsv"):
            if pat.search(b["description"].lower()):
                per_repo.setdefault(b["repo"], [])
        stars = {b["repo"]: int(b["stars"] or 0) for b in rows("bundles.tsv")}
        order = sorted(per_repo, key=lambda k: -stars.get(k, 0))
        print(f"# {len(order)} bundles mention {args[0]} (keyword match: check the repo before trusting it)\n")
        for repo in order[:60]:
            hits = per_repo[repo]
            pk = sorted({p for h in hits for p in h["packages"].split(",")})
            print(f"- {repo} ★{stars.get(repo, 0)}  apps: {', '.join(pk) or 'see bundle'}")
            for h in hits[:3]:
                print(f"    {h['patch']}: {h['description'][:160]}")
    elif cmd == "bundle":
        repo = args[0].lower()
        b = [r for r in rows("bundles.tsv") if r["repo"].lower() == repo]
        if not b:
            sys.exit("No bundle with that repo. Repos are owner/name, as in bundles.tsv.")
        b = b[0]
        print(f"# {b['repo']} ★{b['stars']}  {b['url']}\n{b['description']}\nupdated {b['updated']}, "
              f"targets {b['target_apps']}\n")
        show_patches([r for r in rows("patches.tsv") if r["repo"].lower() == repo], as_json)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    if hasattr(signal, "SIGPIPE"):
        signal.signal(signal.SIGPIPE, signal.SIG_DFL)  # quiet when piped into head
    main(sys.argv[1:])
