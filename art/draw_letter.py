"""Draw the original, pack-only address sheet and matching pixel lettering."""

import json
from pathlib import Path
from typing import TYPE_CHECKING

if TYPE_CHECKING or __package__:
    from .png_writer import png
else:
    # Preserve direct invocations such as python -B art/draw_letter.py.
    from png_writer import png

ROOT = Path("src/main/resources/assets/overworld_post")
INK = "493328"
ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_.-? "
# Rows are hexadecimal bit masks in alphabet order. Each glyph is five pixels wide.
FONT = dict(
    zip(
        ALPHABET,
        """
0e11111f111111 1e11111e11111e 0f10101010100f 1e11111111111e 1f10101e10101f 1f10101e101010
0f10101711110f 1111111f111111 0e04040404040e 0702020212120c 11121418141211 1010101010101f
111b1515111111 11191513111111 0e11111111110e 1e11111e101010 0e11111115120d 1e11111e141211
0f10100e01011e 1f040404040404 1111111111110e 11111111110a04 1111111515150a 11110a040a1111
11110a04040404 1f01020408101f 00000e010f110f 10101e1111111e 00000f1010100f 01010f1111110f
00000e111f100f 0609081e080808 00000f11110f010e 10101e11111111 04000c0404040e
020006020202120c 101011121c1211 0c04040404040e 00001a15151515 00001e11111111
00000e1111110e 00001e11111e1010 00000f11110f0101 00001619101010 00000f100e011e
08081e08080906 0000111111110f 00001111110a04 0000111115150a 0000110a040a11
00001111110f010e 00001f0204081f 0e11131519110e 040c040404040e 0e11010204081f
1e01010e01011e 02060a121f0202 1f101e0101011e 0e10101e11110e 1f010204080808 0e11110e11110e
0e11110f01010e 0000000000001f 00000000000606 0000001f000000 0e110102040004 00
""".split(),
        strict=True,
    )
)

# The last glyph in a 16px name slot has room for four pixels (5 + 1 + 5 + 1 + 4).
NARROW = dict(
    zip(
        ALPHABET,
        """
699f999 e99e99e 7888887 e99999e f88e88f f88e888 788b997 999f999 e44444e 72222a4 99aca99
888888f 9ff9999 9ddbb99 6999996 e99e888 69999a5 e99ea99 788611e f444444 9999996 9999966
9999ff9 9966699 9964444 f11248f 0061797 88e999e 0078887 1179997 0069f87 34e4444 00799716
88e9999 40c444e 203222a4 889aca9 c44444e 00ef999 00e9999 0069996 00e99e88 00799711 00bc888
007861e 44e4443 0099997 0099996 00999f6 0096699 00999716 00f124f 6999996 4c4444e 691248f
e11611e 99f1111 f88e11e 688e996 f112444 6996996 6997116 000000f 0000033 000f000 6912404 0
""".split(),
        strict=True,
    )
)

Rows = list[list[bytes]]


def write_png(path: Path, rows: Rows) -> None:
    scanlines = b"".join(b"\0" + b"".join(row) for row in rows)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png(len(rows[0]), len(rows), scanlines, alpha=True, level=9))


class Canvas:
    """RGBA drawing surface with an origin relative to the client interface."""

    def __init__(self, width: int, height: int, dx: int = 0, dy: int = 0) -> None:
        self.rows = [[bytes(4)] * width for _ in range(height)]
        self.dx = dx
        self.dy = dy

    def rect(self, x: int, y: int, w: int, h: int, color: str) -> None:
        pixel = bytes.fromhex(color + "ff") if color else bytes(4)
        left = x + self.dx
        for row in range(y + self.dy, y + self.dy + h):
            self.rows[row][left : left + w] = [pixel] * w

    def text(self, x: int, y: int, s: str, color: str = INK) -> None:
        for ch in s:
            rows = bytes.fromhex(FONT[ch])
            cols = [i for i in range(5) if any(r & (16 >> i) for r in rows)]
            if not cols:
                x += 4
                continue
            for j, r in enumerate(rows):
                for i in cols:
                    if r & (16 >> i):
                        self.rect(x + i - cols[0], y + j, 1, 1, color)
            x += cols[-1] - cols[0] + 2

    def arrows(self, left: int, top: int) -> None:
        for x, sign in ((left, 1), (left + 9, -1)):
            self.rect(x, top, 1, 7, INK)
            tip = top if sign == 1 else top + 6
            for n in (1, 2):
                for side in (-1, 1):
                    self.rect(x + side * n, tip + n * sign, 1, 1, INK)

    def panel(self, x: int, y: int, w: int, h: int, c: str) -> None:
        self.rect(x + 2, y, w - 4, h, c)
        self.rect(x, y + 2, w, h - 4, c)
        self.rect(x + 1, y + 1, w - 2, h - 2, c)

    def letter(self, x: int, y: int) -> None:
        self.panel(x, y, 18, 13, "45291e")
        self.rect(x + 1, y + 1, 16, 11, "e6bb7f")
        self.rect(x + 1, y + 2, 16, 9, "fff3ce")
        for i in range(7):
            for xx in (x + i + 1, x + 16 - i):
                self.rect(xx, y + 2 + i // 2, 1, 2, "ad7848")
                self.rect(xx, y + 1 + i // 2, 1, 1, "fff9e8")
        self.panel(x + 6, y + 5, 6, 6, "8f2318")
        self.rect(x + 7, y + 6, 4, 3, "d94122")
        self.rect(x + 7, y + 6, 2, 1, "ff9961")


def stationery(root: Path) -> list[Rows]:
    """Draw the address sheet and extract backgrounds for the non-interactive slots."""
    sheet = Canvas(200, 192, dx=12, dy=14)
    # Folded stationery with the input aperture aligned to Java 26.4.1.
    sheet.panel(-11, -12, 198, 189, "261b17")
    sheet.panel(-10, -11, 196, 186, "885934")
    sheet.panel(-8, -10, 192, 183, "ce9857")
    sheet.panel(-7, -10, 190, 180, "fff9dd")
    sheet.panel(-5, -8, 186, 176, "f4deb1")
    sheet.rect(-3, -6, 182, 170, "faeac6")
    for x in [-5, 179]:
        sheet.rect(x, -1, 1, 160, "dcb57d")
    for y in (-7, 165):
        sheet.rect(2, y, 172, 1, "dcb57d")
    for x in (0, 172):
        for y in (-3, 160):
            sheet.rect(x, y, 3, 3, "ca9f61")
    sheet.letter(43, 3)
    sheet.rect(7, 17, 162, 1, "c29967")
    sheet.rect(7, 18, 162, 1, "fffbe1")
    sheet.text(12, 25, "To")
    sheet.rect(58, 19, 112, 18, "70492b")
    sheet.rect(59, 20, 110, 16, "c19b66")
    sheet.rect(60, 21, 108, 14, "")
    sheet.text(12, 44, "Type a name or pick one", "725137")
    # Quill and ink bottle.
    sheet.rect(148, 53, 11, 7, "3f3028")
    sheet.rect(149, 51, 9, 3, "513b31")
    sheet.rect(149, 54, 9, 4, "31605f")
    sheet.rect(150, 54, 2, 3, "63a79b")
    for i in range(14):
        x, y = 153 + i, 52 - i
        if 4 <= i < 14:
            sheet.rect(x - 3, y - 2, 5, 5, "7b6040")
    for i in range(14):
        x, y = 153 + i, 52 - i
        if 5 <= i < 13:
            sheet.rect(x - 2, y - 2, 3, 4, "fffdf4")
    for i in range(14):
        sheet.rect(153 + i, 52 - i, 1, 1, "7b6040")
    sheet.rect(157, 44, 2, 1, "c19964")
    sheet.rect(161, 40, 2, 1, "c19964")
    sheet.rect(8, 59, 133, 1, "d2b17e")
    sheet.rect(8, 60, 133, 1, "fffcdf")
    # Vanilla draws its inventory label in #404040 after the title.
    sheet.rect(6, 68, 164, 14, "2d2724")
    sheet.rect(7, 69, 162, 12, "404040")
    sheet.text(68, 71, "Players", "fff1ca")
    for i in range(3):
        sheet.rect(6, 82 + 18 * i, 164, 18, "cda976")
        sheet.rect(7, 83 + 18 * i, 162, 17, "ffefcb" if i != 1 else "f6e1b8")
    sheet.rect(6, 136, 164, 1, "cda976")
    for x, label in [(7, "List"), (97, "Back")]:
        sheet.rect(x, 141, 72, 18, "472f24")
        sheet.rect(x + 1, 142, 70, 16, "875537")
        sheet.rect(x + 1, 142, 70, 14, "fcebc5")
        sheet.rect(x + 2, 143, 68, 13, "dcbb83")
        sheet.text(x + (14 if x == 7 else 24), 146, label)
    sheet.arrows(48, 146)

    write_png(root / "textures/font/stationery.png", sheet.rows)
    return [
        [
            row[sheet.dx + x : sheet.dx + x + width]
            for row in sheet.rows[sheet.dy + y : sheet.dy + y + 18]
        ]
        for x, y, width in ((79, 141, 18), (7, 46, 162), (7, 100, 162), (7, 118, 162))
    ]


def ink_atlas(root: Path) -> None:
    ink = Canvas(128, 128)
    for ch in FONT:
        idx = ord(ch)
        x, y = (idx % 16) * 8, (idx // 16) * 8
        ink.text(x + 1, y, ch)
        for j, row in enumerate(NARROW[ch]):
            for i in range(4):
                if int(row, 16) & (8 >> i):
                    ink.rect(x + 1 + i, y + 64 + j, 1, 1, INK)

    write_png(root / "textures/item/ink.png", ink.rows)


def letter_sheets(root: Path) -> None:
    """Split the sheet to respect the client bitmap size limit."""
    height = 159
    sheet = Canvas(320, height)
    sheet.panel(0, 0, 320, height, "261b17")
    sheet.panel(1, 1, 318, height - 3, "885934")
    sheet.panel(3, 2, 314, height - 6, "ce9857")
    sheet.panel(4, 2, 312, height - 8, "fff9dd")
    sheet.panel(6, 4, 308, height - 12, "f4deb1")
    sheet.rect(8, 6, 304, height - 16, "faeac6")
    for x in [6, 310]:
        sheet.rect(x, 9, 1, height - 24, "dcb57d")
    for y in (5, height - 10):
        sheet.rect(10, y, 300, 1, "dcb57d")
    for x in (11, 306):
        for y in (9, height - 16):
            sheet.rect(x, y, 3, 3, "ca9f61")
    sheet.letter(18, 11)
    sheet.rect(15, 29, 290, 1, "c29967")
    sheet.rect(15, 30, 290, 1, "fffbe1")

    for i in (0, 1):
        write_png(
            root / f"textures/font/sheet{i}.png",
            [line[i * 160 : (i + 1) * 160] for line in sheet.rows],
        )


def focus_art(root: Path, plain_strips: list[Rows]) -> None:
    """Match the address book's clickable slots and the separator between buttons."""
    tooltip = root / "textures/gui/sprites/tooltip"
    for suffix in ("frame", "background"):
        write_png(tooltip / f"address_{suffix}.png", [[bytes(4)]])

    providers: list[dict[str, object]] = [dict(type="space", advances=dict.fromkeys(FONT, 0))]

    def bitmap(name: str, chars: list[str]) -> None:
        providers.append(
            dict(
                type="bitmap",
                file=f"overworld_post:{name}.png",
                height=1,
                ascent=-8192,
                chars=chars,
            )
        )

    def strip(index: int, rows: Rows) -> None:
        name = f"font/focus_{index}"
        write_png(root / f"textures/{name}.png", rows)
        bitmap(name, [chr(0xE100 + index)])

    # One shared selection, then List and Back. Match the default text baselines.
    for index, width in enumerate((162, 72, 72)):
        highlight = Canvas(width, 18)
        highlight.rect(0, 0, width, 18, "482c1a")
        highlight.rect(1, 1, width - 2, 16, "fffbe8")
        highlight.rect(2, 2, width - 4, 14, "ffda88")
        if index == 0:
            for n in range(4):
                highlight.rect(9 + n, 5 + n, 2, 8 - 2 * n, "8f3422")
        else:
            highlight.rect(2, 14, width - 4, 2, "ac7441")
            if index == 1:
                highlight.text(14, 5, "List")
                highlight.arrows(41, 5)
            else:
                highlight.text(24, 5, "Back")
        strip(index, highlight.rows)
    for index, rows in enumerate(plain_strips, start=3):
        strip(index, rows)

    # Use the exact same atlas as the item models, including narrow letters.
    bitmap("item/ink", ["".join(chr(0xE200 + r * 16 + c) for c in range(16)) for r in range(16)])

    font = root / "font/focus.json"
    font.parent.mkdir(parents=True, exist_ok=True)
    font.write_text(
        json.dumps({"providers": providers}, indent=2) + "\n", encoding="utf-8", newline="\n"
    )


def main() -> None:
    plain = stationery(ROOT)
    envelope = Canvas(18, 18)
    envelope.letter(0, 2)
    write_png(ROOT / "textures/font/letter.png", envelope.rows)
    ink_atlas(ROOT)
    letter_sheets(ROOT)
    focus_art(ROOT, plain)


if __name__ == "__main__":
    main()
