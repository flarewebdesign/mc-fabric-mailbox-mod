"""Check the commit message rules and the release note extraction."""

import json
import subprocess
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

from tools import check_commit, release_notes

ROOT = Path(__file__).resolve().parents[2]

GOOD = """fix(mail): keep typed text when a letter has formatting codes

- Strip the symbols instead of rejecting the whole letter.
- Show a warning so the player can check the text.

Refs: #12
Co-Authored-By: Example Person <person@example.com>
"""


class CommitMessageTest(unittest.TestCase):
    def assert_problem(self, message: str, fragment: str) -> None:
        found = check_commit.problems(message)
        self.assertTrue(any(fragment in problem for problem in found), found)

    def test_accepts_a_typed_subject_with_bullets_and_trailers(self) -> None:
        self.assertEqual(check_commit.problems(GOOD), [])
        self.assertEqual(check_commit.problems("feat!: drop the legacy parcel format\n\n- x"), [])

    def test_ignores_comment_lines_from_the_git_editor(self) -> None:
        self.assertEqual(check_commit.problems(GOOD + "# Please enter the commit message\n"), [])

    def test_rejects_an_untyped_or_unknown_subject(self) -> None:
        self.assert_problem("Updated stuff\n\n- x", "type(scope): summary")
        self.assert_problem("feature: add search\n\n- x", "one of these types")

    def test_rejects_a_capitalised_or_punctuated_summary(self) -> None:
        self.assert_problem("fix: Keep the draft\n\n- x", "lower-case verb")
        self.assert_problem("fix: keep the draft.\n\n- x", "full stop")

    def test_limits_the_subject_length(self) -> None:
        self.assert_problem("fix: " + "a" * 70 + "\n\n- x", "72 characters")

    def test_requires_one_to_six_short_bullets(self) -> None:
        self.assert_problem("fix: keep the draft", "blank line")
        self.assert_problem("fix: keep the draft\n\nIt was lost before.", "not 0")
        self.assert_problem("fix: keep the draft\n\n" + "- x\n" * 7, "not 7")
        self.assert_problem("fix: keep the draft\n\n- " + "a" * 80, "80 characters")

    def test_rejects_prose_after_the_bullets(self) -> None:
        self.assert_problem("fix: keep the draft\n\n- x\n\nMore detail here.", "Only trailers")
        self.assert_problem("fix: keep the draft\n\n- x\nRefs: #1", "blank line before")

    def test_new_branch_uses_the_common_ancestor(self) -> None:
        with (
            patch.object(check_commit, "exists", return_value=True),
            patch.object(check_commit, "git", side_effect=["base", "one\ntwo\n"]) as git,
        ):
            self.assertEqual(check_commit.commits("0" * 40, "tip"), ["one", "two"])
            git.assert_any_call("merge-base", "origin/main", "tip")
            git.assert_called_with("rev-list", "--reverse", "--no-merges", "base..tip")

    def test_unresolved_ranges_fail(self) -> None:
        with (
            patch.object(check_commit, "exists", side_effect=[True, False]),
            self.assertRaisesRegex(SystemExit, "--base"),
        ):
            check_commit.commits("unknown", "tip")
        with (
            patch.object(check_commit, "exists", return_value=True),
            patch.object(check_commit, "git", side_effect=subprocess.CalledProcessError(1, "git")),
            self.assertRaisesRegex(SystemExit, "origin/main"),
        ):
            check_commit.commits("0" * 40, "tip")


class ReleaseNotesTest(unittest.TestCase):
    def test_rejects_missing_or_invalid_versions(self) -> None:
        with TemporaryDirectory() as folder:
            root = Path(folder)
            source = root / "src/main/resources/fabric.mod.json"
            source.parent.mkdir(parents=True)
            for data in (
                "{",
                "{}",
                "[]",
                *(json.dumps({"version": v}) for v in (None, 12, "", "  ", "../1.2.3")),
            ):
                source.write_text(data, encoding="utf-8")
                with self.subTest(data=data), self.assertRaisesRegex(SystemExit, "fabric.mod.json"):
                    release_notes.mod_version(root)

    CHANGELOG = (
        "# Changelog\n\n## [Unreleased]\n\n### Added\n\n- A new thing.\n\n"
        "## [1.0.0] - 2027-01-01\n\n### Fixed\n\n- An old thing.\n\n"
        "[Unreleased]: https://example.com/compare\n"
    )

    def test_returns_only_the_requested_version(self) -> None:
        self.assertEqual(
            release_notes.notes(self.CHANGELOG, "1.0.0"), "### Fixed\n\n- An old thing."
        )
        self.assertEqual(
            release_notes.notes(self.CHANGELOG, "Unreleased"), "### Added\n\n- A new thing."
        )

    def test_fails_for_a_version_without_an_entry(self) -> None:
        with self.assertRaises(SystemExit):
            release_notes.notes(self.CHANGELOG, "2.0.0")

    def test_project_changelog_keeps_an_unreleased_section(self) -> None:
        changelog = (ROOT / "CHANGELOG.md").read_text(encoding="utf-8")
        self.assertIn("\n## [Unreleased]\n", changelog)
        self.assertRegex(release_notes.mod_version(ROOT), r"^\d+\.\d+\.\d+$")


if __name__ == "__main__":
    unittest.main()
