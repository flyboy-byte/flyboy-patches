#!/usr/bin/env python3
"""Pre-patch APK X-ray for Morphe patch work.

Gives you the key facts about an APK (or split APKs / .apkm) in seconds before writing a patch:
- Stack fingerprint (Kotlin, Compose, Redex/R8, React Native plain/Hermes, Flutter, WebView, Unity, Xamarin)
- Re-sign / integrity / push-break risks (PairIP, Play Integrity, Firebase Messaging/Installations)
- Package & manifest summary (via aapt2 if installed)
- Optional DEX health check via SDK d8 (--check-d8) to catch stock-DEX compiler bugs upfront
- Optional anchor string scan across DEX files (--search <term>, repeatable)

Usage:
  python3 tools/apk_xray.py path/to/base.apk
  python3 tools/apk_xray.py path/to/base.apk --search share/media --search sendComposing
  python3 tools/apk_xray.py path/to/base.apk --check-d8 --json
"""

from __future__ import annotations

import argparse
import gc
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

HERMES_MAGIC = b"\xc6\x1f\xbc\x03\xc1\x03\x19\x1f"

RISK_MARKERS = {
    "pairip": (b"com/pairip/", "PairIP license/integrity check — re-signed APKs may exit"),
    "play_integrity": (
        b"StandardIntegrity",
        "Play Integrity warm-up found — server-checked features can reject re-signed builds",
    ),
    "firebase_installations": (
        b"FirebaseInstallations",
        "Firebase Installations found — restricted Google API keys can 403 on re-sign (breaks FCM push)",
    ),
    "fcm": (
        b"FirebaseMessaging",
        "FCM push messaging found — verify push survives re-signing",
    ),
    "gms_signin": (
        b"GoogleSignIn",
        "Google Sign-In found — re-signed APK usually needs GmsCore/microG support",
    ),
}

STACK_DEX_MARKERS = {
    "compose": b"Landroidx/compose/",
    "kotlin": b"Lkotlin/Metadata;",
    "redex_meta": b"LX/",
    "react_native": b"Lcom/facebook/react/",
    "flutter": b"Lio/flutter/",
    "webview_cordova": b"Lorg/apache/cordova/",
    "webview_capacitor": b"Lcom/getcapacitor/",
    "unity": b"Lcom/unity3d/player/",
    "xamarin": b"Lmono/android/",
}


def find_sdk_tool(name: str) -> str | None:
    found = shutil.which(name)
    if found:
        return found
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    candidates = [Path(sdk)] if sdk else []
    candidates += [Path.home() / "Android" / "Sdk", Path("/opt/morphe/android-sdk")]
    for root in candidates:
        bt = root / "build-tools"
        if not bt.is_dir():
            continue
        versions = sorted(bt.iterdir(), key=lambda p: p.name, reverse=True)
        for v in versions:
            exe = v / name
            if exe.is_file() and os.access(exe, os.X_OK):
                return str(exe)
    return None


def inspect_aapt2(apk_path: Path) -> dict[str, object]:
    aapt2 = find_sdk_tool("aapt2")
    if not aapt2:
        return {"available": False}
    info: dict[str, object] = {"available": True}
    proc = subprocess.run(
        [aapt2, "dump", "badging", str(apk_path)],
        capture_output=True,
        text=True,
        check=False,
    )
    if proc.returncode == 0:
        out = proc.stdout
        m = re.search(
            r"package:\s+name='([^']+)'\s+versionCode='([^']+)'\s+versionName='([^']+)'",
            out,
        )
        if m:
            info["package"] = m.group(1)
            info["version_code"] = m.group(2)
            info["version_name"] = m.group(3)
        for key, pat in (
            ("min_sdk", r"(?:minSdkVersion|sdkVersion):'([^']+)'"),
            ("target_sdk", r"targetSdkVersion:'([^']+)'"),
        ):
            km = re.search(pat, out)
            if km:
                info[key] = km.group(1)
        info["debuggable"] = "application-debuggable" in out
        info["permissions"] = sorted(
            set(re.findall(r"uses-permission:\s+name='([^']+)'", out))
        )
    else:
        info["badging_error"] = (proc.stderr or proc.stdout).strip()[:200]
    return info


def check_d8_dexes(apk_path: Path, dex_names: list[str]) -> dict[str, object]:
    d8 = find_sdk_tool("d8")
    if not d8:
        return {"available": False}
    results: dict[str, str] = {}
    failing: list[str] = []
    with tempfile.TemporaryDirectory(prefix="apk-xray-d8-") as tmp:
        tmp_path = Path(tmp)
        with zipfile.ZipFile(apk_path) as z:
            for dex in dex_names:
                src = tmp_path / dex
                out_dir = tmp_path / f"out_{dex}"
                out_dir.mkdir(parents=True, exist_ok=True)
                src.write_bytes(z.read(dex))
                cmd = [d8, "--min-api", "26", "--output", str(out_dir), str(src)]
                proc = subprocess.run(
                    cmd,
                    capture_output=True,
                    text=True,
                    timeout=120,
                    check=False,
                )
                if proc.returncode == 0:
                    results[dex] = "ok"
                else:
                    tail = (proc.stderr or proc.stdout).strip().splitlines()
                    summary = tail[-1][:140] if tail else f"rc={proc.returncode}"
                    results[dex] = f"FAIL: {summary}"
                    failing.append(dex)
    return {"available": True, "d8": d8, "failing": failing, "dex": results}


def scan_anchors_androguard(
    apk_path: Path, dex_names: list[str], terms: list[str], max_hits: int
) -> list[dict[str, object]] | None:
    try:
        from androguard.core.dex import DEX
    except ImportError:
        return None
    try:
        from loguru import logger

        logger.remove()
    except ImportError:
        pass

    lower_terms = [t.lower() for t in terms]
    hits: list[dict[str, object]] = []
    with zipfile.ZipFile(apk_path) as z:
        for dex_name in dex_names:
            dex = DEX(z.read(dex_name))
            for m in dex.get_encoded_methods():
                if not m.get_code():
                    continue
                matched: list[str] = []
                for ins in m.get_instructions():
                    if ins.get_name().startswith("const-string"):
                        out = ins.get_output()
                        low = out.lower()
                        if any(t in low for t in lower_terms):
                            matched.append(out)
                if matched:
                    hits.append(
                        {
                            "dex": dex_name,
                            "class": m.get_class_name(),
                            "method": m.get_name(),
                            "descriptor": m.get_descriptor(),
                            "strings": matched[:5],
                        }
                    )
                    if len(hits) >= max_hits:
                        del dex
                        gc.collect()
                        return hits
            del dex
            gc.collect()
    return hits


def scan_dex_raw(
    z: zipfile.ZipFile, dex_names: list[str], terms: list[str]
) -> dict[str, dict[str, object]]:
    """Single-pass scan over DEX bytes for stack markers, risk markers, and optional search terms."""
    stack_hits: set[str] = set()
    risk_hits: dict[str, dict[str, object]] = {}
    term_hits: dict[str, list[str]] = {t: [] for t in terms}
    lower_terms = [(t, t.lower().encode("utf-8", errors="ignore")) for t in terms]

    for dex_name in dex_names:
        data = z.read(dex_name)
        for stack, needle in STACK_DEX_MARKERS.items():
            if stack not in stack_hits and needle in data:
                stack_hits.add(stack)
        for key, (needle, note) in RISK_MARKERS.items():
            if needle in data:
                entry = risk_hits.setdefault(key, {"note": note, "dex": []})
                entry["dex"].append(dex_name)
        low_data = data.lower() if lower_terms else b""
        for orig, needle in lower_terms:
            if needle and needle in low_data:
                term_hits[orig].append(dex_name)

    return {
        "stack_hits": {"values": sorted(stack_hits)},
        "risk_hits": risk_hits,
        "term_dex_hits": term_hits,
    }


def analyze_apk(
    apk_path: Path,
    search_terms: list[str],
    run_d8: bool,
    deep_search: bool,
    max_hits: int,
) -> dict[str, object]:
    report: dict[str, object] = {
        "file": str(apk_path),
        "size_mb": round(apk_path.stat().st_size / (1024 * 1024), 2),
        "manifest": inspect_aapt2(apk_path),
    }

    with zipfile.ZipFile(apk_path) as z:
        names = z.namelist()
        dex_names = sorted(
            (n for n in names if re.fullmatch(r"classes\d*\.dex", n)),
            key=lambda n: (0 if n == "classes.dex" else int(n[7:-4])),
        )
        so_files = [n for n in names if n.startswith("lib/") and n.endswith(".so")]
        abis = sorted({n.split("/")[1] for n in so_files if len(n.split("/")) >= 3})
        largest_so = sorted(
            ((z.getinfo(n).file_size, n) for n in so_files),
            reverse=True,
        )[:8]

        stacks: set[str] = set()
        if any("libflutter.so" in n or "libapp.so" in n for n in so_files):
            stacks.add("flutter")
        if any("libhermes.so" in n for n in so_files):
            stacks.add("react_native_hermes")
        if "assets/index.android.bundle" in names:
            hdr = z.read("assets/index.android.bundle")[:8]
            stacks.add("react_native_hermes" if hdr == HERMES_MAGIC else "react_native_js")
        if any(n.startswith(("assets/www/", "assets/public/")) for n in names):
            stacks.add("webview")
        if any("libil2cpp.so" in n for n in so_files):
            stacks.add("unity_il2cpp")
        elif any(n.startswith("assets/bin/Data/Managed/") for n in names):
            stacks.add("unity_mono")
        if any("libmonodroid.so" in n or "libxamarin-app.so" in n for n in so_files) or any(
            n.startswith("assemblies/") for n in names
        ):
            stacks.add("xamarin")
        if any(n.startswith("com/pairip/") for n in names):
            stacks.add("pairip")

        raw_scan = scan_dex_raw(z, dex_names, search_terms)
        stacks.update(raw_scan["stack_hits"]["values"])  # type: ignore[index]

        report["dex_count"] = len(dex_names)
        report["dex_files"] = dex_names
        report["abis"] = abis
        report["native_lib_count"] = len(so_files)
        report["largest_native_libs"] = [
            {"path": p, "mb": round(sz / (1024 * 1024), 2)} for sz, p in largest_so
        ]
        report["stacks"] = sorted(stacks)
        report["risks"] = raw_scan["risk_hits"]
        if search_terms:
            report["search_dex_hits"] = raw_scan["term_dex_hits"]

    if search_terms and deep_search:
        # Only parse DEX files that actually matched raw bytes for speed.
        matched_dexes = sorted(
            {
                d
                for ds in report["search_dex_hits"].values()  # type: ignore[union-attr]
                for d in ds
            }
        )
        if matched_dexes:
            hits = scan_anchors_androguard(apk_path, matched_dexes, search_terms, max_hits)
            if hits is not None:
                report["search_method_hits"] = hits
            else:
                report["search_method_hits"] = "androguard not installed (raw DEX hits above)"

    if run_d8:
        report["d8_check"] = check_d8_dexes(apk_path, dex_names)

    return report


def print_human(report: dict[str, object]) -> None:
    print(f"File: {report['file']} ({report['size_mb']} MB)")
    m = report["manifest"]
    if isinstance(m, dict) and m.get("package"):
        print(
            f"App:  {m['package']} {m.get('version_name')} ({m.get('version_code')}) "
            f"| minSdk {m.get('min_sdk')} targetSdk {m.get('target_sdk')} "
            f"| debuggable={m.get('debuggable')}"
        )
    print(f"DEX:  {report['dex_count']} files | ABIs: {', '.join(report['abis']) or 'none (split?)'} | .so: {report['native_lib_count']}")
    print(f"Stack: {', '.join(report['stacks']) or 'unknown'}")

    risks = report["risks"]
    if isinstance(risks, dict) and risks:
        print("\nRe-sign / integrity risks:")
        for key, info in risks.items():
            dex_list = ", ".join(info["dex"][:4])
            more = f" (+{len(info['dex']) - 4})" if len(info["dex"]) > 4 else ""
            print(f"  - [{key}] {info['note']} ({dex_list}{more})")
    else:
        print("\nRe-sign / integrity risks: none detected in DEX markers")

    if "d8_check" in report:
        d8 = report["d8_check"]
        if isinstance(d8, dict) and d8.get("available"):
            failing = d8["failing"]
            if failing:
                print(f"\nD8 check: {len(failing)}/{report['dex_count']} FAIL -> {', '.join(failing)}")
                for f in failing:
                    print(f"  - {f}: {d8['dex'][f]}")
            else:
                print(f"\nD8 check: PASS ({report['dex_count']}/{report['dex_count']} stock DEX files)")
        else:
            print("\nD8 check: d8 not found")

    if "search_dex_hits" in report:
        print("\nAnchor hits:")
        for term, dexes in report["search_dex_hits"].items():  # type: ignore[union-attr]
            print(f"  - {term!r}: {', '.join(dexes) if dexes else 'no match'}")
    if "search_method_hits" in report:
        mh = report["search_method_hits"]
        if isinstance(mh, list):
            print(f"\nMethod hits ({len(mh)}):")
            for item in mh[:20]:
                print(f"  - {item['dex']} {item['class']}->{item['method']}{item['descriptor']}")
                for s in item["strings"][:2]:
                    print(f"      {s}")
            if len(mh) > 20:
                print(f"  ... ({len(mh) - 20} more; use --json for all)")
        else:
            print(f"\nMethod hits: {mh}")


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("apk", type=Path, help="Path to APK (use base.apk for split bundles)")
    ap.add_argument("--search", action="append", default=[], help="Case-insensitive string to locate (repeatable)")
    ap.add_argument("--no-deep", action="store_true", help="Skip androguard method-level resolution for --search")
    ap.add_argument("--max-hits", type=int, default=40, help="Max method hits to return (default: 40)")
    ap.add_argument("--check-d8", action="store_true", help="Run SDK d8 on every stock DEX file")
    ap.add_argument("--json", action="store_true", help="Output JSON instead of compact text")
    args = ap.parse_args()

    if not args.apk.is_file():
        print(f"ERROR: APK not found: {args.apk}", file=sys.stderr)
        return 1

    report = analyze_apk(
        apk_path=args.apk,
        search_terms=args.search,
        run_d8=args.check_d8,
        deep_search=not args.no_deep,
        max_hits=args.max_hits,
    )
    if args.json:
        print(json.dumps(report, indent=2))
    else:
        print_human(report)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
