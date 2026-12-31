"""Regression cases for malformed archives and incomplete disposable labs."""

import json
import subprocess
import sys
import unittest
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import Mock, patch
from zipfile import ZipFile

import run_lab
import verify_jars as verify

import build
from art import bedrock_mailbox


class PackageTest(unittest.TestCase):
    def setUp(self) -> None:
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.classes = self.root / "classes"
        self.entries = dict.fromkeys(verify.resources(), b"")
        for name in ("LICENSE", "NOTICE"):
            self.entries[name] = (verify.ROOT / name).read_bytes()
        for name in ("fabric.mod.json", verify.MIXINS, verify.SHADER):
            self.entries[name] = (verify.ROOT / "src/main/resources" / name).read_bytes()
        mixins = json.loads(self.entries[verify.MIXINS])["mixins"]
        for kind in ["Post", *("mixin/" + name for name in mixins)]:
            relative = f"{verify.PACKAGE}/{kind}.class"
            target = self.classes / relative
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(b"class")
            self.entries[relative] = b"class"

    def check_variant(self, decorated: bool) -> dict[str, bytes]:
        path = self.root / ("standard.jar" if decorated else "plain.jar")
        with ZipFile(path, "w") as jar:
            for name, data in self.entries.items():
                if decorated or name not in verify.DECORATIONS:
                    jar.writestr(name, data)
        return verify.check(path, decorated, self.classes)

    def test_matching_variants(self) -> None:
        self.assertEqual(self.check_variant(True), self.check_variant(False))

    def test_rejects_an_unreviewed_shader_in_the_standard_jar(self) -> None:
        self.entries[verify.SHADER] = b"stale shader"
        with self.assertRaisesRegex(SystemExit, "text.vsh"):
            self.check_variant(True)
        self.check_variant(False)

    def test_each_variant_rejects_the_same_extra_files(self) -> None:
        for name in (
            f"{verify.PACKAGE}/PostTest$TestConnection.class",
            "overworld_post_qa.mixins.json",
            "world/playerdata/example.json",
            "META-INF/qa.log",
        ):
            self.entries[name] = b"unexpected"
            for decorated in (False, True):
                with (
                    self.subTest(name=name, standard=decorated),
                    self.assertRaisesRegex(SystemExit, "unexpected"),
                ):
                    self.check_variant(decorated)
            del self.entries[name]

    def test_missing_or_stale_registration(self) -> None:
        mod = json.loads(self.entries["fabric.mod.json"])
        for ref in (None, ["post.mixins.json"]):
            if ref is None:
                del mod["mixins"]
            else:
                mod["mixins"] = ref
            self.entries["fabric.mod.json"] = json.dumps(mod).encode()
            for decorated in (False, True):
                with (
                    self.subTest(ref=ref, standard=decorated),
                    self.assertRaisesRegex(SystemExit, "mixin registration"),
                ):
                    self.check_variant(decorated)

    def test_missing_class_and_notice(self) -> None:
        for name in (f"{verify.PACKAGE}/mixin/MailMessageAccessor.class", "LICENSE", "NOTICE"):
            value = self.entries.pop(name)
            with self.subTest(name=name), self.assertRaisesRegex(SystemExit, "missing"):
                self.check_variant(True)
            self.entries[name] = value

    def test_bedrock_uuid_must_match_the_bridge(self) -> None:
        pack = self.root / "mail.mcpack"
        bedrock_mailbox.build(pack)
        verify.check_pack(pack)
        with patch.object(bedrock_mailbox, "PACK_ID", "00000000-0000-0000-0000-000000000000"):
            bedrock_mailbox.build(pack)
        with self.assertRaisesRegex(SystemExit, "UUID"):
            verify.check_pack(pack)


class LabSetupTest(unittest.TestCase):
    def test_lab_requires_shutdown_and_each_dimension_after_the_test(self) -> None:
        startup = (
            "Bedrock mailbox pack loaded: true\n"
            "Built-in signaling started on http://127.0.0.1:28968\n"
        )
        done = "OVERWORLD_TEST_DONE PASS\n"
        shutdown = (
            "Geyser shutdown successfully.\n"
            "Saving chunks for level 'ServerLevel[world]'/minecraft:overworld\n"
            "Saving chunks for level 'ServerLevel[world]'/minecraft:the_nether\n"
            "Saving chunks for level 'ServerLevel[world]'/minecraft:the_end\n"
            "Saved 2 player data entries on server stop\n"
        )
        log = startup + done + shutdown
        self.assertTrue(run_lab.passed(log))
        self.assertFalse(run_lab.passed(startup + shutdown + done))
        for line in log.splitlines(keepends=True):
            with self.subTest(missing=line):
                self.assertFalse(run_lab.passed(log.replace(line, "")))
        self.assertFalse(run_lab.passed(log + "OVERWORLD_TEST_DONE FAIL\n"))

    def test_stuck_lab_cannot_pass_or_wait_forever_without_jcmd(self) -> None:
        child = Mock(spec=subprocess.Popen)
        child.pid = 1234
        child.poll.return_value = None
        child.communicate.side_effect = subprocess.TimeoutExpired(["java"], 60)
        with (
            TemporaryDirectory() as folder,
            patch.object(subprocess, "run", side_effect=FileNotFoundError("jcmd")),
            patch.object(sys, "stderr", new_callable=StringIO) as stderr,
        ):
            with self.assertRaisesRegex(SystemExit, "shutdown timed out"):
                run_lab.stop_lab(child, Path(folder) / "test.log")
            self.assertIn("jcmd", stderr.getvalue())
        child.communicate.assert_called_once_with(b"stop\n", timeout=60)
        child.kill.assert_called_once_with()

    def test_normal_shutdown_does_not_collect_threads_or_kill(self) -> None:
        child = Mock(spec=subprocess.Popen)
        child.poll.return_value = None
        with patch.object(subprocess, "run") as diagnostic:
            run_lab.stop_lab(child, Path("test.log"))
        child.communicate.assert_called_once_with(b"stop\n", timeout=60)
        diagnostic.assert_not_called()
        child.kill.assert_not_called()

    def test_lab_reports_missing_files_and_ambiguous_launchers(self) -> None:
        with TemporaryDirectory() as folder, patch.object(run_lab, "LAB", Path(folder)):
            lab = Path(folder)
            with self.assertRaisesRegex(SystemExit, "server.properties"):
                run_lab.check_lab()
            (lab / "server.properties").touch()
            with self.assertRaisesRegex(SystemExit, "one fabric-server"):
                run_lab.check_lab()
            for name in ("old", "new"):
                (lab / f"fabric-server-mc-{name}.jar").touch()
            with self.assertRaisesRegex(SystemExit, "one fabric-server"):
                run_lab.check_lab()

    def test_lab_only_runs_the_staged_build(self) -> None:
        with TemporaryDirectory() as folder:
            root = Path(folder)
            lab = root / "lab"
            (lab / "mods").mkdir(parents=True)
            (root / "dist").mkdir()
            staged = lab / "mods/overworld-post-1.0.0.jar"
            staged.write_bytes(b"old")
            with patch.object(run_lab, "LAB", lab), patch.object(run_lab, "ROOT", root):
                built = root / "dist" / staged.name
                built.write_bytes(b"new")
                with self.assertRaisesRegex(SystemExit, "differs from dist"):
                    run_lab.check_mod()
                staged.write_bytes(built.read_bytes())
                run_lab.check_mod()
                (lab / "mods/overworld-post-1.0.0-plain.jar").touch()
                with self.assertRaisesRegex(SystemExit, "one standard"):
                    run_lab.check_mod()

    def test_staging_rejects_old_or_plain_variants(self) -> None:
        with TemporaryDirectory() as folder:
            mods = Path(folder)
            output = mods / "overworld-post-1.0.0.jar"
            output.touch()
            build.check_staged_mod(mods, output)
            for name in ("0.9.0", "1.0.0-plain"):
                other = mods / f"overworld-post-{name}.jar"
                other.touch()
                with self.assertRaisesRegex(SystemExit, "Move"):
                    build.check_staged_mod(mods, output)
                other.unlink()
