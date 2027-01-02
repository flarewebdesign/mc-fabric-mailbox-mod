"""Run from the project root with python -B -m unittest discover -s tests/compat."""

import json
import struct
import unittest
import zlib
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile

from art import bedrock_mailbox
from build_support import add_assets


class MailboxPackTest(unittest.TestCase):
    def test_java_mailbox_recipe_selects_only_the_kit_icon(self) -> None:
        recipe = json.loads(
            Path("src/main/resources/data/overworld_post/recipe/mailbox.json").read_text(
                encoding="utf-8"
            )
        )
        result = recipe["result"]
        marker = result["components"]["minecraft:custom_model_data"]["strings"][0]
        assets = Path("src/main/resources/assets")
        selector = json.loads((assets / "minecraft/items/barrel.json").read_text(encoding="utf-8"))[
            "model"
        ]
        self.assertEqual(selector["type"], "minecraft:select")
        self.assertEqual(selector["property"], "minecraft:custom_model_data")
        self.assertEqual(selector["index"], 0)
        self.assertEqual(
            selector["cases"],
            [
                {
                    "when": marker,
                    "model": {
                        "type": "minecraft:model",
                        "model": "overworld_post:item/mailbox_kit",
                    },
                }
            ],
        )
        self.assertEqual(
            selector["fallback"], {"type": "minecraft:model", "model": "minecraft:block/barrel"}
        )
        model = json.loads(
            (assets / "overworld_post/models/item/mailbox_kit.json").read_text(encoding="utf-8")
        )
        self.assertEqual(model["parent"], "minecraft:item/generated")
        self.assertEqual(model["textures"]["layer0"], "overworld_post:item/mailbox_kit")

    def test_kit_icon_and_recipe_match_geyser(self) -> None:
        recipe = json.loads(
            Path("src/main/resources/data/overworld_post/recipe/mailbox.json").read_text(
                encoding="utf-8"
            )
        )
        result = recipe["result"]
        self.assertEqual(result["id"], "minecraft:barrel")
        model = result["components"]["minecraft:custom_model_data"]["strings"][0]
        bridge = Path("src/main/java/com/flarewebdesign/overworldpost/Bedrock.java").read_text(
            encoding="utf-8"
        )
        self.assertIn(f'ItemMatchPredicate.customModelData(0,"{model}")', "".join(bridge.split()))
        output = BytesIO()
        bedrock_mailbox.build(output)
        with ZipFile(output) as pack:
            atlas = json.loads(pack.read("textures/item_texture.json"))["texture_data"]
            icon = "overworld_post_mailbox"
            self.assertIn(f'.icon("{icon}")', bridge)
            image = pack.read(atlas[icon]["textures"] + ".png")
            self.assertEqual(struct.unpack(">II", image[16:24]), (64, 64))
            pixels = zlib.decompress(image[41:-16])
            stride = 1 + 64 * 4  # One filter byte before each RGBA row.
            self.assertEqual(len(pixels), 64 * stride)
            # Across the middle of the post, six model units project to 20 centered pixels.
            row = pixels[54 * stride : 55 * stride]
            self.assertEqual(row[4::4], bytes(22) + b"\xff" * 20 + bytes(22))

    def test_project_and_recipe_icons_match_across_editions(self) -> None:
        java, bedrock = BytesIO(), BytesIO()
        with ZipFile(java, "w") as jar:
            add_assets(jar)
        bedrock_mailbox.build(bedrock)
        with ZipFile(java) as jar, ZipFile(bedrock) as pack:
            recipe = jar.read("assets/overworld_post/textures/item/mailbox_kit.png")
            self.assertEqual(recipe, pack.read("textures/items/overworld_post_mailbox.png"))
            project = Path("art/mailbox.png").read_bytes()
            self.assertEqual(project, jar.read("assets/overworld_post/icon.png"))
            self.assertEqual(project, pack.read("pack_icon.png"))
            # Different zlib versions can encode the same pixels differently.
            expected = bedrock_mailbox.kit_icon(256)
            self.assertEqual(project[:33], expected[:33])
            self.assertTrue(
                zlib.decompress(project[41:-16]) == zlib.decompress(expected[41:-16]),
                "Run python -B art/bedrock_mailbox.py --refresh-icon after model changes",
            )

    def test_pack_matches_geyser_bridge(self) -> None:
        bridge = Path("src/main/java/com/flarewebdesign/overworldpost/Bedrock.java").read_text(
            encoding="utf-8"
        )
        output = BytesIO()
        bedrock_mailbox.build(output)
        with ZipFile(output) as pack:
            self.assertIsNone(pack.testzip())
            self.assertEqual(pack.read("LICENSE"), Path("LICENSE").read_bytes())
            manifest = json.loads(pack.read("manifest.json"))
            self.assertIn(manifest["header"]["uuid"], bridge)
            self.assertEqual(manifest["header"]["version"], manifest["modules"][0]["version"])
            models = json.loads(pack.read("models/entity/mailbox.geo.json"))["minecraft:geometry"]
            identifiers = {model["description"]["identifier"] for model in models}
            names = ("mailbox", "mailbox_unread", "mailbox_barrel", "mailbox_barrel_unread")
            self.assertEqual(len(identifiers), len(names))
            for name in names:
                entity = json.loads(pack.read(f"entity/{name}.entity.json"))
                desc = entity["minecraft:client_entity"]["description"]
                self.assertEqual(desc["identifier"], "overworld_post:" + name)
                self.assertIn('"' + desc["identifier"] + '"', bridge)
                self.assertEqual(desc["geometry"]["default"], "geometry.overworld_post." + name)
                self.assertIn(desc["geometry"]["default"], identifiers)
                self.assertTrue(
                    pack.read(desc["textures"]["default"] + ".png").startswith(b"\x89PNG\r\n\x1a\n")
                )

    def test_fence_carrier_keeps_the_box_at_the_same_height_without_a_post(self) -> None:
        for suffix in ("", "_unread"):
            with self.subTest(suffix=suffix):
                standing = bedrock_mailbox.geometry("mailbox" + suffix)["bones"][0]["cubes"]
                fence = bedrock_mailbox.geometry("mailbox_barrel" + suffix)
                body = fence["bones"][0]["cubes"]
                # The fence carrier samples light one block above the solid barrel.
                self.assertEqual(fence["description"]["visible_bounds_offset"], [0, -0.5, 0])
                for part in body:
                    part["origin"][1] += 16
                (post,) = [part for part in standing if part["origin"][1] < 0]
                self.assertEqual((post["origin"], post["size"]), ([-3, -6, -3], [6, 6, 6]))
                self.assertEqual(body, [part for part in standing if part != post])

    def test_envelope_has_one_soft_flap_and_plain_lower_corners(self) -> None:
        for name in ("mailbox", "mailbox_unread", "mailbox_barrel", "mailbox_barrel_unread"):
            with self.subTest(name=name):
                cubes = bedrock_mailbox.geometry(name)["bones"][0]["cubes"]
                paper = next(cube for cube in cubes if cube["size"] == [8, 4, 0.25])
                front = paper["uv"]["north"]
                u, v = front["uv"]
                self.assertEqual(front["uv_size"], [24, 12])
                # The flap blends into both paper shades. Nothing crosses the bottom corners.
                for x, y in ((0, 0), (3, 2), (6, 4), (9, 6)):
                    for column in (x, 23 - x):
                        fold = bedrock_mailbox.texel(u + column, v + y)
                        self.assertIn(fold.hex(), ("ddd5c8", "e3d9cd"))
                for row in range(9, 12):
                    for column in range(24):
                        color = bedrock_mailbox.texel(u + column, v + row)
                        self.assertIn(color.hex(), ("f7f1e6", "fff7ed"))

    def test_standing_roof_covers_collision_in_both_flag_states(self) -> None:
        for suffix in ("", "_unread"):
            cubes = bedrock_mailbox.geometry("mailbox" + suffix)["bones"][0]["cubes"]
            roof = max(cubes, key=lambda part: part["size"][0])
            surface = 6 + roof["origin"][1] + roof["size"][1]
            self.assertGreaterEqual(surface, 22)
            self.assertLessEqual(surface, 22.125)

    def test_right_hand_flag_clears_roof_in_both_states(self) -> None:
        for raised in (False, True):
            with self.subTest(raised=raised):
                name = "mailbox_unread" if raised else "mailbox"
                cubes = bedrock_mailbox.geometry(name)["bones"][0]["cubes"]
                roof = max(cubes, key=lambda c: c["size"][0])
                edge = roof["origin"][0] + roof["size"][0]
                arm, flag = cubes[-2:]
                for part in (arm, flag):
                    self.assertGreater(part["origin"][0], edge)
                self.assertEqual(arm["size"][1] > arm["size"][2], raised)
                self.assertEqual(flag["origin"][1] > roof["origin"][1], raised)
