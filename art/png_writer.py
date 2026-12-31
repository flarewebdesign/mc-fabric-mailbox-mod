"""Encode unfiltered 8-bit RGB and RGBA scanlines in a single PNG data chunk."""

from struct import pack
from zlib import compress, crc32


def _chunk(tag: bytes, data: bytes) -> bytes:
    return pack(">I", len(data)) + tag + data + pack(">I", crc32(tag + data))


def png(
    width: int, height: int, pixels: bytes | bytearray, *, alpha: bool = False, level: int = -1
) -> bytes:
    """Each row begins with the PNG filter byte, followed by its packed pixels."""
    stride = 1 + width * (4 if alpha else 3)
    if width <= 0 or height <= 0 or len(pixels) != stride * height:
        raise ValueError("PNG dimensions do not match the supplied rows")
    header = pack(">IIBBBBB", width, height, 8, 6 if alpha else 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + _chunk(b"IHDR", header)
        + _chunk(b"IDAT", compress(pixels, level))
        + _chunk(b"IEND", b"")
    )
