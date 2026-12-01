#!/usr/bin/env python3
"""Unit tests for automatic release notes generation."""

import unittest

from generate_release_notes import build_release_notes, categorize_commit, clean_subject


class GenerateReleaseNotesTest(unittest.TestCase):
    def test_categorizes_conventional_and_plain_commits(self):
        self.assertEqual(categorize_commit("feat: add continuous voice intake"), "features")
        self.assertEqual(categorize_commit("Add full-screen PDF zoom viewer"), "features")
        self.assertEqual(categorize_commit("fix(voice): stop false unavailable banner"), "fixes")
        self.assertEqual(categorize_commit("Resolve App Check token error on debug APK"), "fixes")
        self.assertEqual(categorize_commit("ci: run Robolectric unit tests on push"), "tests_ci")
        self.assertEqual(categorize_commit("Add regression tests for voice dictation"), "tests_ci")
        self.assertEqual(categorize_commit("Update README screenshots"), "other")

    def test_cleans_conventional_prefix_and_capitalizes(self):
        self.assertEqual(clean_subject("feat(voice): continuous dictation"), "Continuous dictation")
        self.assertEqual(clean_subject("fix!: handle empty transcript"), "Handle empty transcript")

    def test_builds_structured_markdown_with_compare_link_and_artifacts(self):
        commits = [
            {"sha": "1111111abcdef", "short": "1111111", "subject": "feat: add voice mode", "author": "Dev"},
            {"sha": "2222222abcdef", "short": "2222222", "subject": "fix: voice 3-5s cutoff", "author": "Dev"},
            {"sha": "3333333abcdef", "short": "3333333", "subject": "test: add dictation regression tests", "author": "Dev"},
        ]
        notes = build_release_notes(
            tag="v2.0.0",
            version="2.0.0",
            version_code="20000",
            repo="owner/pawguard",
            prev_tag="v1.0.1",
            commits=commits,
            extra_notes="Major release with Voice Mode!",
            assets=["SHA256SUMS.txt", "pawguard-v2.0.0-debug.apk"],
        )
        self.assertIn("Major release with Voice Mode!", notes)
        self.assertIn("**Build:** PawGuard `v2.0.0` (versionCode `20000`)", notes)
        self.assertIn("### ✨ New Features", notes)
        self.assertIn("- Add voice mode ([`1111111`](https://github.com/owner/pawguard/commit/1111111abcdef))", notes)
        self.assertIn("### 🐛 Bug Fixes", notes)
        self.assertIn("### 🧪 Tests & CI", notes)
        self.assertIn("### 📦 Release Artifacts", notes)
        self.assertIn("`pawguard-v2.0.0-debug.apk`", notes)
        self.assertIn("**Full Changelog**: https://github.com/owner/pawguard/compare/v1.0.1...v2.0.0", notes)

    def test_handles_empty_commit_list_gracefully(self):
        notes = build_release_notes(
            tag="v2.0.1",
            version="2.0.1",
            version_code="20001",
            repo="owner/pawguard",
            prev_tag="",
            commits=[],
        )
        self.assertIn("Maintenance and build updates.", notes)
        self.assertIn("**Commits**: https://github.com/owner/pawguard/commits/v2.0.1", notes)


if __name__ == "__main__":
    unittest.main()
