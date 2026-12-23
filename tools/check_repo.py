#!/usr/bin/env python3
"""Fast repo guardrails for flyboy-patches (zero third-party dependencies).

Checks:
1. patches-bundle.json is valid, has no public_key field, and matches gradle.properties.
2. tools/cloud/morphe-setup.sh pins match gradle/libs.versions.toml and settings.gradle.kts.
3. Static lint on custom patches for high-register invoke-static bugs (v16+ in 35c form).
4. Optional --strict check for hardcoded obfuscated `LX/...` references in custom patches.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CUSTOM_PATCH_DIRS = (
    "patches/src/main/kotlin/app/morphe/patches/facebook",
    "patches/src/main/kotlin/app/morphe/patches/gboard",
    "patches/src/main/kotlin/app/morphe/patches/pixelcamera",
    "patches/src/main/kotlin/app/morphe/patches/whatsapp",
    "patches/src/main/kotlin/app/morphe/patches/youtube/custom",
)


def read_text(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")


def parse_gradle_version() -> str:
    m = re.search(r"^version\s*=\s*(\S+)\s*$", read_text("gradle.properties"), re.M)
    if not m:
        raise ValueError("Missing `version = ...` in gradle.properties")
    return m.group(1)


def parse_toml_versions() -> dict[str, str]:
    text = read_text("gradle/libs.versions.toml")
    out: dict[str, str] = {}
    in_versions = False
    for line in text.splitlines():
        s = line.strip()
        if s == "[versions]":
            in_versions = True
            continue
        if in_versions and s.startswith("["):
            break
        if in_versions:
            m = re.match(r'^([A-Za-z0-9._-]+)\s*=\s*"([^"]+)"', s)
            if m:
                out[m.group(1)] = m.group(2)
    return out


def parse_plugin_version() -> str:
    m = re.search(
        r'id\("software\.morphe\.patches"\)\s+version\s+"([^"]+)"',
        read_text("settings.gradle.kts"),
    )
    if not m:
        raise ValueError("Missing software.morphe.patches version in settings.gradle.kts")
    return m.group(1)


def check_bundle_metadata(errors: list[str]) -> None:
    gradle_ver = parse_gradle_version()
    raw = read_text("patches-bundle.json")
    try:
        data = json.loads(raw)
    except json.JSONDecodeError as e:
        errors.append(f"patches-bundle.json: invalid JSON: {e}")
        return

    if "public_key" in data:
        errors.append(
            "patches-bundle.json: must NOT contain `public_key` (unsigned releases fail in Manager)"
        )
    if data.get("version") != gradle_ver:
        errors.append(
            f"patches-bundle.json: version {data.get('version')!r} != gradle.properties {gradle_ver!r}"
        )
    expected_mpp = f"patches-{gradle_ver}.mpp"
    url = str(data.get("download_url", ""))
    if not url.endswith(f"/{expected_mpp}"):
        errors.append(
            f"patches-bundle.json: download_url {url!r} does not end with '/{expected_mpp}'"
        )
    for field in ("created_at", "description"):
        if not str(data.get(field, "")).strip():
            errors.append(f"patches-bundle.json: missing or empty `{field}`")


def check_setup_script_drift(errors: list[str]) -> None:
    setup = read_text("tools/cloud/morphe-setup.sh")
    toml = parse_toml_versions()
    expected = {
        "PLUGIN": parse_plugin_version(),
        "PATCHER": toml.get("morphe-patcher", ""),
        "LIBRARY": toml.get("morphe-patches-library", ""),
        "QUACKJS": toml.get("quackjs-java", ""),
    }
    for var, exp in expected.items():
        if not exp:
            errors.append(f"gradle/libs.versions.toml: missing version needed for {var}")
            continue
        m = re.search(rf"\b{var}=([^\s]+)", setup)
        if not m:
            errors.append(f"tools/cloud/morphe-setup.sh: missing {var}=...")
        elif m.group(1) != exp:
            errors.append(
                f"tools/cloud/morphe-setup.sh: {var}={m.group(1)} != repo version {exp}"
            )


def check_custom_patches(errors: list[str], warnings: list[str], strict_obf: bool) -> None:
    # Literal v16+ inside non-range invoke-static / invoke-virtual / etc.
    high_reg_re = re.compile(
        r"\binvoke-(?:static|virtual|direct|interface|super)\s*\{[^}]*\bv(1[6-9]|[2-9]\d|\d{3,})\b"
    )
    obf_re = re.compile(r"\bLX/[A-Za-z0-9_$]+;")
    # Dynamic register passed to non-range invoke-static/virtual: often safe if parameter
    # reg is known <16, so warn only when formatted with Kotlin interpolation like {v$reg}.
    dyn_reg_re = re.compile(
        r"\binvoke-(?:static|virtual|direct|interface|super)\s*\{[^}]*\bv\$\{?[A-Za-z_]"
    )

    for rel_dir in CUSTOM_PATCH_DIRS:
        base = ROOT / rel_dir
        if not base.exists():
            continue
        for path in sorted(base.rglob("*.kt")):
            rel = path.relative_to(ROOT)
            text = path.read_text(encoding="utf-8", errors="replace")
            for idx, line in enumerate(text.splitlines(), 1):
                if line.strip().startswith("//"):
                    continue
                if high_reg_re.search(line):
                    errors.append(
                        f"{rel}:{idx}: non-range invoke uses register >= v16 (use /range): {line.strip()}"
                    )
                if dyn_reg_re.search(line):
                    warnings.append(
                        f"{rel}:{idx}: dynamic register in non-range invoke (verify < v16 or use /range): {line.strip()}"
                    )
                if strict_obf and obf_re.search(line):
                    warnings.append(
                        f"{rel}:{idx}: hardcoded obfuscated descriptor `LX/...;` (fragile across app updates)"
                    )


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument(
        "--strict-obf",
        action="store_true",
        help="Warn on hardcoded `LX/...;` descriptors inside custom patches.",
    )
    args = ap.parse_args()

    errors: list[str] = []
    warnings: list[str] = []

    check_bundle_metadata(errors)
    check_setup_script_drift(errors)
    check_custom_patches(errors, warnings, strict_obf=args.strict_obf)

    for w in warnings:
        print(f"WARN: {w}")
    for e in errors:
        print(f"ERROR: {e}", file=sys.stderr)

    if errors:
        print(f"\nFAILED: {len(errors)} error(s), {len(warnings)} warning(s).", file=sys.stderr)
        return 1
    print(f"OK: repo checks passed ({len(warnings)} warning(s)).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
