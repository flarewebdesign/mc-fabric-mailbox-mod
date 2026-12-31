"""Exercise the command line tools without touching the project or a lab world."""

import shutil
import subprocess
import sys
import unittest
import zlib
from pathlib import Path
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[2]


class ToolTests(unittest.TestCase):
    def test_imports_leave_files_and_working_directory_unchanged(self) -> None:
        with TemporaryDirectory() as work:
            sandbox = Path(work)
            scripts = sandbox / "checkout"
            for folder in (Path("."), Path("art"), Path("tools"), Path("tests/compat")):
                (scripts / folder).mkdir(parents=True)
                for script in (ROOT / folder).glob("*.py"):
                    shutil.copy(script, scripts / folder)
            before = set(sandbox.rglob("*"))
            subprocess.run(
                [
                    sys.executable,
                    "-B",
                    "-c",
                    "import os,sys,runpy,pathlib; cwd = os.getcwd(); "
                    "sys.path[:0] = ['checkout','checkout/art']; "
                    "[runpy.run_path(str(p)) for p in pathlib.Path('checkout').rglob('*.py') "
                    "if not p.name.startswith(('test_', '__'))]; assert os.getcwd() == cwd",
                ],
                cwd=sandbox,
                check=True,
            )
            self.assertEqual(set(sandbox.rglob("*")), before)

    def test_stationery_regenerates_in_an_empty_directory(self) -> None:
        assets = Path("src/main/resources/assets/overworld_post")
        with TemporaryDirectory() as work:
            subprocess.run(
                [sys.executable, "-B", str(ROOT / "art/draw_letter.py")], cwd=work, check=True
            )
            actual = Path(work) / assets
            expected = ROOT / assets
            images = {path.relative_to(expected) for path in expected.rglob("*.png")}
            files = {path.relative_to(actual) for path in actual.rglob("*") if path.is_file()}
            font = Path("font/focus.json")
            self.assertEqual(files, images | {font})
            self.assertEqual((actual / font).read_bytes(), (expected / font).read_bytes())
            for relative in images:
                with self.subTest(image=relative):
                    rendered = (actual / relative).read_bytes()
                    saved = (expected / relative).read_bytes()
                    # Both encoders use one IDAT chunk. Compression may vary across zlib versions.
                    self.assertEqual(rendered[:33], saved[:33])
                    self.assertEqual(
                        zlib.decompress(rendered[41:-16]), zlib.decompress(saved[41:-16])
                    )
