"""Pinned publisher artifacts for Loom and generated models shared with the offline lab."""

import hashlib
import json
import string
import urllib.request
from pathlib import Path
from zipfile import ZipFile

from art.bedrock_mailbox import PROJECT_ICON, kit_icon

MODS = {
    "fabricmail.jar": (
        "https://cdn.modrinth.com/data/Z63eULDV/versions/MV1of8JC/fabricmail-2.2.2%2B26.4.jar",
        "4d56179ac8c8357bedd9c42f40fb665e0869caf94b19171109ea97915567d887",
    ),
    "polymer.jar": (
        "https://cdn.modrinth.com/data/xGdtZczs/versions/OquOpVc8/polymer-bundled-0.19.1%2B26.4.1.jar",
        "e651a6c055bac1ed8b12f3b8b4433ac09a75de75fe290ff3d98611261e7a971d",
    ),
    "geyser.jar": (
        "https://download.geysermc.org/v2/projects/geyser/versions/2.13.0/builds/1358/downloads/fabric",
        "5f9120f007787eca44b4aa83b7479de63ab43ce9b439973143a6a700190f29eb",
    ),
}


def fetch(path: Path, url: str, checksum: str) -> None:
    if path.is_file() and hashlib.sha256(path.read_bytes()).hexdigest() == checksum:
        return
    with urllib.request.urlopen(url, timeout=90) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise SystemExit(f"Publisher checksum mismatch for {path.name}")
    path.write_bytes(data)


def add_address_models(archive: ZipFile) -> None:
    """Each virtual slot shows three letters from the ink atlas, selected by item data."""
    root = "assets/overworld_post"
    layers = []
    for index in range(3):
        cases = []
        for char in string.ascii_letters + string.digits + "_.-?":
            row, col = divmod(ord(char), 16)
            if index == 2:
                row += 8  # The lower half of the atlas holds 4px variants.
            left = index * 6 - 1
            name = f"item/ink/{index}_{ord(char)}"
            face = {"uv": [col, row, col + 1, row + 1], "texture": "#ink"}
            model = {
                "gui_light": "front",
                "textures": {"ink": "overworld_post:item/ink", "particle": "#ink"},
                "elements": [
                    {"from": [left, 4, 8], "to": [left + 8, 12, 8], "faces": {"south": face}}
                ],
            }
            archive.writestr(f"{root}/models/{name}.json", json.dumps(model))
            cases.append(
                {
                    "when": char,
                    "model": {"type": "minecraft:model", "model": f"overworld_post:{name}"},
                }
            )
        layers.append(
            {
                "type": "minecraft:select",
                "property": "minecraft:custom_model_data",
                "index": index,
                "cases": cases,
                "fallback": {"type": "minecraft:empty"},
            }
        )
    archive.writestr(
        f"{root}/items/name.json",
        json.dumps(
            {
                "model": {"type": "minecraft:composite", "models": layers},
                "hand_animation_on_swap": False,
            }
        ),
    )


def add_assets(archive: ZipFile) -> None:
    add_address_models(archive)
    archive.writestr("assets/overworld_post/textures/item/mailbox_kit.png", kit_icon())
    archive.write(PROJECT_ICON, "assets/overworld_post/icon.png")


def main() -> None:
    build = Path("build")
    for name, (url, checksum) in MODS.items():
        destination = build / ("bridge" if name == "geyser.jar" else "mods")
        destination.mkdir(exist_ok=True, parents=True)
        path = destination / name
        fetch(path, url, checksum)
        # Loader discovers nested mods in production, but Loom needs them on the classpath.
        with ZipFile(path) as jar:
            for entry in jar.namelist():
                if not entry.startswith("META-INF/jars/") or not entry.endswith(".jar"):
                    continue
                nested = Path(entry).name
                if name == "fabricmail.jar" and nested.startswith("polymer-"):
                    continue  # The bundled release candidate is older than our pinned Polymer.
                (destination / nested).write_bytes(jar.read(entry))
    with ZipFile(build / "generated-assets.zip", "w") as archive:
        add_assets(archive)


if __name__ == "__main__":
    main()
