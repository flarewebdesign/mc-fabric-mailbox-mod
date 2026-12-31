"""Check that contributors and agents can discover every repository practice."""

import re
import unittest
from pathlib import Path

STANDARDS = Path(__file__).resolve().parents[2] / "standards"


class StandardsTest(unittest.TestCase):
    def test_practices_follow_the_authoring_guide(self) -> None:
        index = (STANDARDS / "README.md").read_text(encoding="utf-8")
        paths = list(STANDARDS.glob("*/*.md"))
        self.assertTrue(paths)
        for path in paths:
            with self.subTest(path=path):
                folder = path.parent.name
                self.assertIn(f"({folder}/README.md)", index)
                if path.name == "README.md":
                    continue
                entries = path.with_name("README.md").read_text(encoding="utf-8")
                self.assertIn(f"({path.name})", entries)
                text = path.read_text(encoding="utf-8")
                self.assertTrue(
                    text.startswith(f"---\nname: {folder}-{path.stem}\ndescription: Use when ")
                )
                self.assertEqual(
                    re.findall(r"^## (Bad|Good|Check)$", text, re.MULTILINE),
                    ["Bad", "Good", "Check"],
                )
                for sample in re.findall(r"^```[^\n]*\n(.*?)^```", text, re.MULTILINE | re.DOTALL):
                    self.assertLess(len(sample.splitlines()), 15)
