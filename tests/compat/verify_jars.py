"""Validate each release archive independently before comparing the two Java variants."""

import argparse
import json
import string
from pathlib import Path
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[2]
PACKAGE = "com/flarewebdesign/overworldpost"
MIXINS = "overworld_post.mixins.json"
SHADER = "assets/minecraft/shaders/core/text.vsh"
DECORATIONS = {SHADER, "overworld-post-stationery", "NOTICE"}


def resources() -> set[str]:
    """List approved static and generated files independently of the packaged directory."""
    manifest = Path(__file__).with_name("release-resources.txt")
    return {
        *manifest.read_text(encoding="utf-8").splitlines(),
        "LICENSE",
        "NOTICE",
        "assets/overworld_post/icon.png",
        "assets/overworld_post/items/name.json",
        "assets/overworld_post/textures/item/mailbox_kit.png",
        *(
            f"assets/overworld_post/models/item/ink/{index}_{ord(char)}.json"
            for index in range(3)
            for char in string.ascii_letters + string.digits + "_.-?"
        ),
    }


def check(path: Path, decorated: bool, classes: Path) -> dict[str, bytes]:
    """Reject unexpected files even if the same error occurs in both variants."""
    compiled = {p.relative_to(classes).as_posix() for p in classes.rglob("*.class")}
    expected = compiled | resources()
    if not decorated:
        expected -= DECORATIONS
    with ZipFile(path) as jar:
        files = [entry.filename for entry in jar.infolist() if not entry.is_dir()]
        if len(files) != len(set(files)):
            raise SystemExit(f"{path}: remove duplicate entries.")
        names = set(files) - {"META-INF/MANIFEST.MF"}
        if names != expected:
            raise SystemExit(
                f"{path}: check missing {sorted(expected - names)} and unexpected {sorted(names - expected)} files."
            )
        for notice in ("LICENSE", "NOTICE") if decorated else ("LICENSE",):
            if jar.read(notice) != (ROOT / notice).read_bytes():
                raise SystemExit(f"{path}: include the complete {notice} file.")
        if decorated and jar.read(SHADER) != (ROOT / "src/main/resources" / SHADER).read_bytes():
            raise SystemExit(f"{path}: rebuild with the project's text.vsh.")
        metadata = json.loads(jar.read("fabric.mod.json"))
        if metadata.get("id") != "overworld_post" or metadata.get("mixins") != [MIXINS]:
            raise SystemExit(f"{path}: check the mod ID and mixin registration.")
        config = json.loads(jar.read(metadata["mixins"][0]))
        entrypoint = PACKAGE.replace("/", ".") + ".Post"
        if (
            metadata.get("entrypoints", {}).get("main") != [entrypoint]
            or f"{PACKAGE}/Post.class" not in compiled
        ):
            raise SystemExit(f"{path}: restore the Post entry point.")
        prefix = f"{PACKAGE}/mixin/"
        implementations = {
            name[len(prefix) : -6]
            for name in compiled
            if name.startswith(prefix) and "$" not in name
        }
        if (
            not implementations
            or config.get("package") != prefix.rstrip("/").replace("/", ".")
            or sorted(config.get("mixins", [])) != sorted(implementations)
        ):
            raise SystemExit(f"{path}: register every compiled production mixin exactly once.")
        return {name: jar.read(name) for name in names - DECORATIONS}


def check_pack(path: Path) -> None:
    """Check the actual Bedrock file that the workflow will upload."""
    with ZipFile(path) as pack:
        header = json.loads(pack.read("manifest.json"))["header"]
        bridge = (ROOT / f"src/main/java/{PACKAGE}/Bedrock.java").read_text(encoding="utf-8")
        if pack.testzip() or f'UUID.fromString("{header["uuid"]}")' not in bridge:
            raise SystemExit(f"{path}: rebuild the Bedrock pack with the bridge UUID.")
        if pack.read("LICENSE") != (ROOT / "LICENSE").read_bytes():
            raise SystemExit(f"{path}: include the complete LICENSE file.")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jars", nargs="*", type=Path)
    parser.add_argument("--classes", type=Path, default=ROOT / "build/classes/java/main")
    parser.add_argument("--pack", type=Path)
    args = parser.parse_args()
    if len(args.jars) not in (0, 2) or not (args.jars or args.pack):
        parser.error("Supply the standard and plain JARs or a Bedrock --pack.")
    try:
        if args.jars:
            normal, plain = args.jars
            if check(normal, True, args.classes) != check(plain, False, args.classes):
                raise SystemExit("Check unexpected packaging differences between the two variants.")
            print("Verified standard and plain mailbox packages")
        if args.pack:
            check_pack(args.pack)
            print("Verified Bedrock pack")
    except (BadZipFile, OSError, KeyError, ValueError, TypeError, AttributeError) as error:
        raise SystemExit(f"Check the archive files and their metadata ({error}).") from error


if __name__ == "__main__":
    main()
