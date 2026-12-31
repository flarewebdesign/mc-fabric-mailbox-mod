"""Compile against the isolated Fabric lab. No game files are packaged."""

import argparse
import os
import sys
import tempfile
from pathlib import Path
from subprocess import run
from zipfile import ZIP_DEFLATED, ZipFile

from build_support import add_assets
from quality import JAVAC_FLAGS, JDK
from tools.release_notes import mod_version

ROOT = Path(__file__).resolve().parent
LAB = ROOT / "lab"
MODS = LAB / "mods"


def check_staged_mod(mods: Path, output: Path) -> None:
    """Refuse to put two builds of the mod in a disposable lab."""
    for existing in mods.glob("overworld-post-*.jar"):
        if existing.name != output.name:
            raise SystemExit(f"Move {existing.name} out of lab/mods before staging {output.name}.")


def lab_classpath(tmp: Path) -> list[Path]:
    """Unpack nested mod dependencies once per build, preserving classpath order."""
    server = LAB / "versions/26.4.1/server-26.4.1.jar"
    if not server.is_file():
        raise SystemExit(
            f"Missing {server}. Start the isolated Fabric lab once as described in docs/testing.md."
        )
    deps = [server, *sorted((LAB / "libraries").rglob("*.jar"))]
    names: set[str] = set()

    def add_library(path: Path) -> None:
        if path.name in names:
            return
        names.add(path.name)
        deps.append(path)
        with ZipFile(path) as archive:
            for entry in archive.namelist():
                if entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                    child = tmp / Path(entry).name
                    if child.name not in names:
                        child.write_bytes(archive.read(entry))
                        add_library(child)

    for pattern in (
        "Geyser-Fabric-2.13.0-b1358.jar",
        "polymer-bundled-0.19.1+26.4.1.jar",
        "fabric-api-0.170.1+26.4.1.jar",
        "*[Mm]ail*.jar",
    ):
        matches = list(MODS.glob(pattern))
        if len(matches) != 1:
            raise SystemExit(f"Expected one {pattern} in {MODS}, found {len(matches)}")
        add_library(matches[0])
    return deps


def compile_jar(
    source_set: str, jar: Path, temp: Path, deps: list[Path], *, plain: bool = False
) -> None:
    """Compile one source set and package its classes and resources."""
    source = ROOT / "src" / source_set
    classes = temp / source_set
    result = run(
        [
            JDK / "javac",
            *JAVAC_FLAGS,
            # JOML and Geyser reference annotations absent from the game classpath.
            "-Xlint:-classfile",
            "-d",
            classes,
            "-classpath",
            os.pathsep.join(map(str, deps)),
            *sorted((source / "java").rglob("*.java")),
        ]
    )
    if result.returncode:
        raise SystemExit(result.returncode)
    with ZipFile(jar, "w", ZIP_DEFLATED) as archive:
        for folder in (classes, source / "resources"):
            for path in sorted(folder.rglob("*")):
                if plain and path.name in {"overworld-post-stationery", "text.vsh"}:
                    continue
                if path.is_file():
                    archive.write(path, path.relative_to(folder).as_posix())
        if source_set == "main":
            add_assets(archive)
            archive.write(ROOT / "LICENSE", "LICENSE")
            if not plain:
                archive.write(ROOT / "NOTICE", "NOTICE")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--test", action="store_true", help="Run quality checks and stage the QA build in lab/mods"
    )
    parser.add_argument(
        "--no-shader",
        action="store_true",
        help="Build with native recipient controls and no core shader",
    )
    args = parser.parse_args()
    if args.no_shader and args.test:
        parser.error("Stage a single variant in a dedicated lab. Use --test without --no-shader.")
    if args.test:
        run([sys.executable, "-B", "quality.py"], cwd=ROOT, check=True)

    suffix = "-plain" if args.no_shader else ""
    output = ROOT / "dist" / f"overworld-post-{mod_version(ROOT)}{suffix}.jar"
    if args.test:
        check_staged_mod(MODS, output)
    output.parent.mkdir(exist_ok=True)
    (ROOT / "dev").mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT / "dev") as folder:
        temp = Path(folder)
        deps = lab_classpath(temp)
        compile_jar("main", output, temp, deps, plain=args.no_shader)
        if args.test:
            compile_jar("qa", MODS / "qa.jar", temp, [*deps, output])
            (MODS / output.name).write_bytes(output.read_bytes())
    print(output.relative_to(ROOT))


if __name__ == "__main__":
    main()
