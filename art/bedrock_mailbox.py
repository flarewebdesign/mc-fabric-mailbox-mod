"""Build the Bedrock models and shared icons in the 1/16 units used by Mailbox.java."""

import argparse
import json
from pathlib import Path
from typing import TYPE_CHECKING, BinaryIO, TypedDict
from zipfile import ZIP_DEFLATED, ZipFile

if TYPE_CHECKING or __package__:
    from .png_writer import png
else:
    # Preserve direct invocations such as python -B art/bedrock_mailbox.py.
    from png_writer import png

VERSION = [0, 1, 8]
PACK_ID = "00c9a8b8-8e19-44c1-9ea0-8336dff2cfa7"
PROJECT_ICON = Path(__file__).with_name("mailbox.png")
MATERIALS = {
    "spruce": ("6e482f", "815639", "8f6341", "9c7049"),
    "oak": ("b18451", "c6985c", "d6a870", "e1b77f"),
    "copper": ("317c6e", "398d7c", "48a28c", "5eb598"),
    "gold": ("c88c21", "f2b830", "ffd451", "ffe893"),
    "slot": ("1a1516", "251f21", "211a19", "241c1a"),
    "paper": ("e3dbca", "f7f1e6", "fff7ed", "fffef5"),
    "red": ("991e18", "bc2821", "d53525", "e3422b"),
}
TILES = tuple(MATERIALS)
# The lower half of the paper swatch holds the front at three texels per model unit.
ENVELOPE_UV = (33, 49)
ENVELOPE_SIZE = (24, 12)


class Face(TypedDict):
    uv: list[int]
    uv_size: list[float]


class Cube(TypedDict):
    origin: list[float]
    size: list[float]
    uv: dict[str, Face]


class Bone(TypedDict):
    name: str
    pivot: list[int]
    cubes: list[Cube]


class Geometry(TypedDict):
    description: dict[str, object]
    bones: list[Bone]


def texel(x: int, y: int) -> bytes:
    tile = x // 32 + y // 32 * 4
    kind = TILES[tile % len(TILES)]
    fold = False
    if kind == "paper" and y >= ENVELOPE_UV[1]:
        column, row = x - ENVELOPE_UV[0], y - ENVELOPE_UV[1]
        edge = min(column, ENVELOPE_SIZE[0] - 1 - column)
        fold = edge >= 0 and abs(3 * row - 2 * edge) <= 2
        # Keep the original 8-by-4 paper grain under the higher-resolution flap.
        x, y = 33 + column // 3, 33 + row // 3
    if kind in ("spruce", "oak"):
        shade = ((x * 19 ^ y // 5 * 7) + (x // 3) * 5) % 4
    elif kind == "copper":
        seam = y % 8
        shade = (0, 3)[seam] if seam < 2 else 1 + (x * 3 + y // 2) % 2
    else:
        shade = 1 + (x // 4 + y // 5) % 2
    color = bytes.fromhex(MATERIALS[kind][shade])
    if fold:
        ink = bytes.fromhex("a19483")
        return bytes(round(a + (b - a) * 0.7) for a, b in zip(ink, color, strict=True))
    return color


def atlas() -> bytes:
    """Small repeatable pixel-art swatches. UVs are inset to avoid color bleed."""
    pixels = bytearray()
    for y in range(64):
        pixels.append(0)
        for x in range(128):
            pixels.extend(texel(x, y))
    return png(128, 64, pixels)


def cube(
    material: str, x: float, y: float, z: float, width: float, height: float, depth: float
) -> Cube:
    tile = TILES.index(material)
    uv = [tile % 4 * 32 + 1, tile // 4 * 32 + 1]
    faces: dict[str, Face] = {}
    for side in ("north", "south", "west", "east", "up", "down"):
        w = depth if side in ("west", "east") else width
        h = depth if side in ("up", "down") else height
        faces[side] = {"uv": uv, "uv_size": [max(1, w), max(1, h)]}
    if material == "paper":
        faces["north"] = {"uv": list(ENVELOPE_UV), "uv_size": list(ENVELOPE_SIZE)}
    # Bedrock geometry faces north. Mailbox.java builds the front on +Z.
    return {"origin": [x, y, -z - depth], "size": [width, height, depth], "uv": faces}


def geometry(name: str) -> Geometry:
    parts = [
        cube("spruce", -8.125, 0, -8.125, 16.25, 13, 16.125),
        cube("copper", -9, 13, -9, 18, 3.125, 18),
        cube("spruce", -8, 0, 8, 16, 13, 0.25),
        cube("oak", -7, 1, 8.25, 14, 11, 0.25),
        cube("gold", -6, 7, 8.5, 12, 4, 0.5),
        cube("slot", -5.5, 7.5, 9, 11, 3, 0.25),
        cube("paper", -4, 5, 9.25, 8, 4, 0.25),
        cube("red", -1, 6, 9.5, 2, 1, 0.25),
        cube("gold", 8, 5.5, 4, 2.5, 2.5, 2.5),
        cube("gold", 11.5, 5.5, 4, 1, 2.5, 2.5),
    ]
    mounted = "barrel" in name
    if not mounted:
        parts.append(cube("spruce", -3, -6, -3, 6, 6, 6))
    if name.endswith("_unread"):
        parts.extend(
            [cube("red", 10.5, 6, 4.5, 1, 10, 1.5), cube("red", 10.5, 13.5, 0, 1, 3.5, 4.5)]
        )
    else:
        parts.extend([cube("red", 10.5, 6, -4, 1, 1.5, 10), cube("red", 10.5, 2.5, -4, 1, 3.5, 4)])
    if mounted:
        # Mailbox.bedrockModel places the carrier above the opaque barrel for daylight.
        for part in parts:
            part["origin"][1] -= 16
    return {
        "description": {
            "identifier": "geometry.overworld_post." + name,
            "texture_width": 128,
            "texture_height": 64,
            "visible_bounds_width": 3,
            "visible_bounds_height": 3,
            "visible_bounds_offset": [0, -0.5 if mounted else 0.5, 0],
        },
        "bones": [{"name": "root", "pivot": [0, 0, 0], "cubes": parts}],
    }


def icon_pixel(cubes: list[Cube], px: float, py: float) -> bytes:
    """Trace (px + t/2, py + t/5, -t) toward the front-right camera."""
    nearest = float("-inf")
    surface = None
    for part in cubes:
        x, y, z = part["origin"]
        w, h, d = part["size"]
        # The ray leaves the box at the first of its three camera-facing planes.
        right, top, front = 2 * (x + w - px), 5 * (y + h - py), -z
        hit = min(right, top, front)
        if hit <= nearest or hit < max(2 * (x - px), 5 * (y - py), -z - d):
            continue
        nearest = hit
        across, down, back = px + hit / 2 - x, y + h - py - hit / 5, front - hit
        if hit == front:
            face = part["uv"]["north"]
            uv_width, uv_height = face["uv_size"]
            surface = face, across * uv_width / w, down * uv_height / h, 1.0
        elif hit == right:
            surface = part["uv"]["east"], back, down, 0.74
        else:
            surface = part["uv"]["up"], across, back, 1.16
    if surface is None:
        return bytes(4)
    face, u, v, light = surface
    u0, v0 = face["uv"]
    rgb = texel(u0 + int(u), v0 + int(v))
    return bytes(min(255, round(channel * light)) for channel in rgb) + b"\xff"


def kit_icon(size: int = 64) -> bytes:
    """Render the standing, flag-up model for the recipe and project icons."""
    cubes = geometry("mailbox_unread")["bones"][0]["cubes"]
    pixels = bytearray()
    for row in range(size):
        pixels.append(0)
        for column in range(size):
            # Frame the post and roof with the front and the flag side in view.
            x = ((column + 0.5) / size - 0.5) * 30
            y = (0.5 - (row + 0.5) / size) * 27 + 5.75 + 0.08 * x
            pixels.extend(icon_pixel(cubes, x, y))
    return png(size, size, pixels, alpha=True)


def build(output: Path | BinaryIO) -> None:
    manifest = {
        "format_version": 2,
        "header": {
            "name": "Overworld Post",
            "description": "Mailbox and personal mail flag",
            "uuid": PACK_ID,
            "version": VERSION,
            "min_engine_version": [1, 21, 0],
        },
        "modules": [
            {
                "type": "resources",
                "uuid": "30820b09-22db-4b8c-b700-03578b352487",
                "version": VERSION,
            }
        ],
    }
    with ZipFile(output, "w", ZIP_DEFLATED) as archive:
        archive.writestr("manifest.json", json.dumps(manifest))
        archive.write(PROJECT_ICON.parents[1] / "LICENSE", "LICENSE")
        archive.write(PROJECT_ICON, "pack_icon.png")
        archive.writestr("textures/items/overworld_post_mailbox.png", kit_icon())
        archive.writestr(
            "textures/item_texture.json",
            json.dumps(
                {
                    "resource_pack_name": "overworld_post",
                    "texture_name": "atlas.items",
                    "texture_data": {
                        "overworld_post_mailbox": {
                            "textures": "textures/items/overworld_post_mailbox"
                        }
                    },
                }
            ),
        )
        archive.writestr("textures/entity/overworld_post.png", atlas())
        models = []
        for name in ("mailbox", "mailbox_unread", "mailbox_barrel", "mailbox_barrel_unread"):
            model = geometry(name)
            models.append(model)
            description = {
                "identifier": "overworld_post:" + name,
                "materials": {"default": "entity_alphatest"},
                "textures": {"default": "textures/entity/overworld_post"},
                "geometry": {"default": model["description"]["identifier"]},
                "render_controllers": ["controller.render.default"],
            }
            archive.writestr(
                f"entity/{name}.entity.json",
                json.dumps(
                    {
                        "format_version": "1.10.0",
                        "minecraft:client_entity": {"description": description},
                    }
                ),
            )
        archive.writestr(
            "models/entity/mailbox.geo.json",
            json.dumps(
                {
                    "format_version": "1.12.0",
                    "minecraft:geometry": models,
                }
            ),
        )


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--refresh-icon", action="store_true", help="Regenerate the tracked README and mod icon"
    )
    if parser.parse_args().refresh_icon:
        PROJECT_ICON.write_bytes(kit_icon(256))
    dist = Path(__file__).resolve().parents[1] / "dist"
    dist.mkdir(exist_ok=True)
    build(dist / "overworld-post-bedrock.mcpack")


if __name__ == "__main__":
    main()
