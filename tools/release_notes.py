"""Print the changelog entry for one version, after checking it matches the mod."""

import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
HEADING = re.compile(r"^## \[(?P<version>[^\]]+)\]")


def mod_version(root: Path) -> str:
    """Return the numeric release version shared by the lab and the release job."""
    path = root / "src/main/resources/fabric.mod.json"
    try:
        mod = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise SystemExit(f"Check that {path} is readable JSON ({error}).") from error
    version = mod.get("version") if isinstance(mod, dict) else None
    if not isinstance(version, str) or not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise SystemExit("Set version in fabric.mod.json to a string like 1.2.3.")
    return version


def notes(changelog: str, version: str) -> str:
    """Return the body under the version's heading, without the heading itself."""
    body: list[str] = []
    inside = False
    for line in changelog.splitlines():
        heading = HEADING.match(line)
        if heading or line.startswith("[") and "]: " in line:
            if inside:
                break
            inside = heading is not None and heading["version"] == version
        elif inside:
            body.append(line)
    text = "\n".join(body).strip()
    if not text:
        raise SystemExit(f"CHANGELOG.md has no entry for {version}")
    return text


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version", help="Version to release, without the leading v")
    args = parser.parse_args()
    built = mod_version(ROOT)
    if args.version != built:
        raise SystemExit(f"Tag {args.version} does not match fabric.mod.json version {built}")
    print(notes((ROOT / "CHANGELOG.md").read_text(encoding="utf-8"), args.version))


if __name__ == "__main__":
    main()
