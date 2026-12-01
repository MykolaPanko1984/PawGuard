#!/usr/bin/env python3
"""Generate structured Markdown release notes from git commits between tags."""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from pathlib import Path


RELEASE_BUMP_RE = re.compile(r"^chore\(release\):", re.IGNORECASE)
MERGE_COMMIT_RE = re.compile(r"^Merge (branch|pull request|remote-tracking branch)\b", re.IGNORECASE)

FIX_RE = re.compile(
    r"^(fix|bugfix|hotfix)(\(.+\))?!?:\s*|\b(fix|fixed|fixes|bug|crash|hotfix|patch|resolve|resolved)\b",
    re.IGNORECASE,
)
TEST_CI_RE = re.compile(
    r"^(test|tests|ci|build)(\(.+\))?!?:\s*|\b(test|tests|robolectric|junit|workflow|github actions|ci)\b",
    re.IGNORECASE,
)
FEAT_RE = re.compile(
    r"^(feat|feature)(\(.+\))?!?:\s*|\b(add|added|implement|implemented|introduce|support|enable|new)\b",
    re.IGNORECASE,
)
CONVENTIONAL_PREFIX_RE = re.compile(
    r"^(feat|feature|fix|bugfix|hotfix|test|tests|ci|build|chore|docs|refactor|perf|style)(\([^)]+\))?!?:\s*",
    re.IGNORECASE,
)


def run_git(*args: str) -> str:
    result = subprocess.run(
        ["git", *args],
        capture_output=True,
        text=True,
        check=False,
    )
    if result.returncode != 0:
        return ""
    return result.stdout.strip()


def find_previous_tag(current_tag: str) -> str:
    tags = [t.strip() for t in run_git("tag", "--sort=-v:refname").splitlines() if t.strip()]
    for tag in tags:
        if tag != current_tag:
            return tag
    return ""


def parse_commits(commit_range: str) -> list[dict[str, str]]:
    fmt = "%H%x1f%h%x1f%s%x1f%an"
    args = ["log", "--no-merges", f"--pretty=format:{fmt}"]
    if commit_range:
        args.append(commit_range)
    raw = run_git(*args)
    commits: list[dict[str, str]] = []
    for line in raw.splitlines():
        if not line.strip():
            continue
        parts = line.split("\x1f")
        if len(parts) != 4:
            continue
        full_sha, short_sha, subject, author = (p.strip() for p in parts)
        if not subject or RELEASE_BUMP_RE.match(subject) or MERGE_COMMIT_RE.match(subject):
            continue
        commits.append(
            {
                "sha": full_sha,
                "short": short_sha,
                "subject": subject,
                "author": author,
            }
        )
    return commits


def categorize_commit(subject: str) -> str:
    if FIX_RE.search(subject):
        return "fixes"
    if TEST_CI_RE.search(subject):
        return "tests_ci"
    if FEAT_RE.search(subject):
        return "features"
    return "other"


def clean_subject(subject: str) -> str:
    cleaned = CONVENTIONAL_PREFIX_RE.sub("", subject).strip()
    if not cleaned:
        cleaned = subject.strip()
    return cleaned[0].upper() + cleaned[1:] if len(cleaned) > 1 else cleaned.upper()


def format_commit_line(commit: dict[str, str], repo_url: str) -> str:
    title = clean_subject(commit["subject"])
    if repo_url:
        sha_ref = f"[`{commit['short']}`]({repo_url}/commit/{commit['sha']})"
    else:
        sha_ref = f"`{commit['short']}`"
    return f"- {title} ({sha_ref})"


def build_release_notes(
    tag: str,
    version: str,
    version_code: str,
    repo: str,
    prev_tag: str,
    commits: list[dict[str, str]],
    extra_notes: str = "",
    assets: list[str] | None = None,
) -> str:
    repo_url = f"https://github.com/{repo}" if repo else ""
    buckets: dict[str, list[dict[str, str]]] = {
        "features": [],
        "fixes": [],
        "tests_ci": [],
        "other": [],
    }
    for commit in commits:
        buckets[categorize_commit(commit["subject"])].append(commit)

    lines: list[str] = []
    if extra_notes.strip():
        lines.append(extra_notes.strip())
        lines.append("")

    lines.append(f"**Build:** PawGuard `v{version}` (versionCode `{version_code}`)")
    if prev_tag:
        lines.append(f"**Previous release:** `{prev_tag}`")
    lines.append("")

    sections = [
        ("✨ New Features", buckets["features"]),
        ("🐛 Bug Fixes", buckets["fixes"]),
        ("🧪 Tests & CI", buckets["tests_ci"]),
        ("🔧 Other Changes", buckets["other"]),
    ]

    has_any_commit = any(items for _, items in sections)
    if has_any_commit:
        for heading, items in sections:
            if not items:
                continue
            lines.append(f"### {heading}")
            for item in items:
                lines.append(format_commit_line(item, repo_url))
            lines.append("")
    else:
        lines.append("### What's Changed")
        lines.append("- Maintenance and build updates.")
        lines.append("")

    if assets:
        lines.append("### 📦 Release Artifacts")
        for asset in assets:
            lines.append(f"- `{asset}`")
        lines.append("")

    if repo_url and prev_tag:
        lines.append(f"**Full Changelog**: {repo_url}/compare/{prev_tag}...{tag}")
    elif repo_url:
        lines.append(f"**Commits**: {repo_url}/commits/{tag}")

    return "\n".join(lines).strip() + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate automatic PawGuard release notes.")
    parser.add_argument("--tag", required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--version-code", required=True)
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    parser.add_argument("--extra-notes", default="")
    parser.add_argument("--assets-dir", default="release-assets")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    prev_tag = find_previous_tag(args.tag)
    commit_range = f"{prev_tag}..HEAD" if prev_tag else "HEAD"
    commits = parse_commits(commit_range)

    assets: list[str] = []
    assets_path = Path(args.assets_dir)
    if assets_path.is_dir():
        assets = sorted(p.name for p in assets_path.iterdir() if p.is_file())

    notes = build_release_notes(
        tag=args.tag,
        version=args.version,
        version_code=args.version_code,
        repo=args.repo,
        prev_tag=prev_tag,
        commits=commits,
        extra_notes=args.extra_notes,
        assets=assets,
    )
    Path(args.output).write_text(notes, encoding="utf-8")
    sys.stdout.write(notes)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
