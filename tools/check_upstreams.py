#!/usr/bin/env python3
"""Check pinned upstream repos in docs/UPSTREAM_SYNC.md against GitHub.

Zero third-party dependencies. Reads the markdown table in docs/UPSTREAM_SYNC.md as the
single source of truth, compares each pinned SHA against GitHub's latest default-branch
commit and latest release tag, and emits a compact markdown report.

Usage:
  python3 tools/check_upstreams.py --dry-run         # parse pins only (offline)
  python3 tools/check_upstreams.py                   # query GitHub API, print markdown
  python3 tools/check_upstreams.py --out report.md   # write markdown report to file
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SYNC_DOC = ROOT / "docs" / "UPSTREAM_SYNC.md"
REPO_LINK_RE = re.compile(r"https://github\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)")
SHA_RE = re.compile(r"`([0-9a-f]{7,40})`")
TAG_RE = re.compile(r"\((v[0-9A-Za-z._+-]+)")


@dataclass(frozen=True)
class Pin:
    label: str
    repo: str
    sha: str
    tag: str


def parse_pins(doc_path: Path = SYNC_DOC) -> list[Pin]:
    pins: list[Pin] = []
    seen: set[tuple[str, str]] = set()
    for line in doc_path.read_text(encoding="utf-8").splitlines():
        if not line.startswith("|"):
            continue
        parts = [p.strip() for p in line.strip().strip("|").split("|")]
        if len(parts) < 3 or parts[0] in ("App", "---") or parts[0].startswith("---"):
            continue
        repo_m = REPO_LINK_RE.search(parts[1])
        sha_m = SHA_RE.search(parts[2])
        if not repo_m or not sha_m:
            continue
        repo = repo_m.group(1).removesuffix(".git")
        sha = sha_m.group(1)
        if (repo, sha) in seen:
            continue
        seen.add((repo, sha))
        tag_m = TAG_RE.search(parts[2])
        pins.append(Pin(label=parts[0], repo=repo, sha=sha, tag=tag_m.group(1) if tag_m else ""))
    return pins


def gh_get(path: str) -> dict | list | None:
    url = f"https://api.github.com/{path.lstrip('/')}"
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "flyboy-patches-upstream-watch",
    }
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        raise


def check_pin(pin: Pin) -> tuple[str, str, str]:
    """Return (status, latest_summary, compare_url)."""
    repo_info = gh_get(f"repos/{pin.repo}")
    if not isinstance(repo_info, dict):
        return ("error", "repo not found", f"https://github.com/{pin.repo}")
    default_branch = repo_info.get("default_branch", "main")
    latest_commit = gh_get(f"repos/{pin.repo}/commits/{default_branch}")
    if not isinstance(latest_commit, dict):
        return ("error", "commit lookup failed", f"https://github.com/{pin.repo}")
    head_sha = str(latest_commit.get("sha", ""))
    head_date = (
        latest_commit.get("commit", {}).get("committer", {}).get("date", "")[:10]
    )
    rel = gh_get(f"repos/{pin.repo}/releases/latest")
    rel_tag = rel.get("tag_name", "") if isinstance(rel, dict) else ""

    if head_sha.startswith(pin.sha):
        return ("up to date", f"`{head_sha[:7]}` ({head_date})", "")

    compare_ref = rel_tag or head_sha[:9]
    compare_url = f"https://github.com/{pin.repo}/compare/{pin.sha}...{compare_ref}"
    # If there's a release tag matching our pin, still show newer head commits separately.
    if rel_tag and rel_tag != pin.tag:
        status = f"new release `{rel_tag}`"
    else:
        status = "behind HEAD"
    latest = f"`{head_sha[:7]}` ({head_date})"
    if rel_tag:
        latest += f", latest release `{rel_tag}`"
    return (status, latest, compare_url)


def render_report(pins: list[Pin], dry_run: bool) -> tuple[str, int]:
    lines = [
        "### Upstream sync status",
        "",
        "| Upstream | Pinned | Status | Latest | Diff |",
        "|---|---|---|---|---|",
    ]
    behind = 0
    for pin in pins:
        pinned = f"`{pin.sha}`" + (f" ({pin.tag})" if pin.tag else "")
        if dry_run:
            lines.append(f"| [{pin.repo}](https://github.com/{pin.repo}) | {pinned} | dry-run | — | — |")
            continue
        try:
            status, latest, url = check_pin(pin)
        except Exception as e:  # noqa: BLE001
            status, latest, url = ("error", str(e)[:60], f"https://github.com/{pin.repo}")
        if status.startswith(("new release", "behind")):
            behind += 1
        diff = f"[compare]({url})" if url else "—"
        lines.append(
            f"| [{pin.repo}](https://github.com/{pin.repo}) | {pinned} | {status} | {latest} | {diff} |"
        )
    lines.append("")
    if not dry_run:
        lines.append(f"Source: `docs/UPSTREAM_SYNC.md` ({len(pins)} pins, {behind} behind).")
    return "\n".join(lines) + "\n", behind


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--dry-run", action="store_true", help="Parse UPSTREAM_SYNC.md without network.")
    ap.add_argument("--out", type=Path, help="Optional path to write markdown report.")
    args = ap.parse_args()

    pins = parse_pins()
    if not pins:
        print("ERROR: no upstream pins found in docs/UPSTREAM_SYNC.md", file=sys.stderr)
        return 1

    report, _ = render_report(pins, dry_run=args.dry_run)
    if args.out:
        args.out.write_text(report, encoding="utf-8")
    sys.stdout.write(report)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
