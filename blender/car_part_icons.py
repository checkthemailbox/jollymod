"""Draws the 16x16 item icons for the car parts (wheel, engine, turbo engine, V12 engine).

    python blender/car_part_icons.py src/main/resources/assets/jollymod/textures/item

Each icon is pixel art written out below, one character per pixel ('.' is see-through).
"""
import os
import struct
import sys
import zlib

ICONS = {
    "wheel": ({
        "k": 0x1C1C20, "t": 0x34343B, "T": 0x4A4A54, "s": 0x8E949E, "S": 0xC9CED6, "h": 0x5A5F68, "r": 0xD23A2E,
    }, [
        ".....kkkkkk.....",
        "...kkTTTTTTkk...",
        "..kTtttttttttk..",
        ".kTttkkkkkkttTk.",
        ".kttksSSSSsktTk.",
        "kTtksSssssSsktTk",
        "kTtkSshhhhsSktTk",
        "kTtkSshrrhsSktTk",
        "kTtkSshrrhsSktTk",
        "kTtkSshhhhsSktTk",
        "kTtksSssssSskttk",
        ".kttksSSSSskttk.",
        ".kTttkkkkkktttk.",
        "..kTttttttttTk..",
        "...kkTTTTTTkk...",
        ".....kkkkkk.....",
    ]),
    "engine": ({
        "k": 0x24262A, "d": 0x4A4E55, "g": 0x6E737C, "G": 0x9AA0AA, "w": 0xC8CDD4, "r": 0xC0392B, "b": 0x111111, "y": 0xE0B030,
    }, [
        "................",
        "..kkkkkkkkkkkk..",
        "..kwGwGwGwGwGk..",
        "..kGrGrGrGrGrk..",
        "..kkkkkkkkkkkk..",
        ".kgggggggggggdk.",
        ".kGGGGGGGGGGgdk.",
        "kbkgdgdgdgdgdkbk",
        "kbkgggggggggdkbk",
        "kbkGGGGGGGGGdkbk",
        ".kgdgdgdgdgdgdk.",
        ".kgggggggggggdk.",
        ".kddddddddddddk.",
        "..kkkyykkyykkk..",
        "...kk......kk...",
        "................",
    ]),
    "turbo_engine": ({
        "k": 0x24262A, "d": 0x4A4E55, "g": 0x6E737C, "G": 0x9AA0AA, "o": 0xB8860B, "O": 0xF2C440, "c": 0x3F6E9E,
        "C": 0x6FA8DC, "b": 0x111111, "r": 0xD9342B,
    }, [
        "................",
        "..kkkkkkkkkkkk..",
        "..kOoOoOoOoOok..",
        "..koOrOrOrOrOk..",
        "..kkkkkkkkkkkk..",
        ".kgggggggggggdk.",
        ".kGGGGGGGGGGgdkk",
        "kbkgdgdgdgdgdkCk",
        "kbkgggggggggdkcCk",
        "kbkGGGGGGGGGdkcCk",
        ".kgdgdgdgdgdgkCk",
        ".kgggggggggggdkk",
        ".kddddddddddddk.",
        "..kkkookkookkk..",
        "...kk......kk...",
        "................",
    ]),
    "v12_engine": ({
        "k": 0x101114, "d": 0x23262C, "g": 0x363A42, "G": 0x50555F, "a": 0x2BB5AE, "A": 0x7FF5EE, "r": 0xE0342A,
        "w": 0xE6E9EE, "b": 0x050505,
    }, [
        ".kkkkkk..kkkkkk.",
        ".kAaAak..kaAaAk.",
        ".kaAaAkkkkAaAak.",
        ".kkkkkkrrkkkkkk.",
        "kggggggrrggggggk",
        "kGwGwGwGGwGwGwGk",
        "kgggggggggggggdk",
        "kbdgdgdgdgdgdgbk",
        "kbggggggggggggbk",
        "kbGGGGGGGGGGGGbk",
        "kgdgdgdgdgdgdgdk",
        "kggggggggggggggk",
        "kddddddddddddddk",
        ".kkkaakkkkaakkk.",
        "..kk........kk..",
        "................",
    ]),
}


def png(path, rows, palette):
    w, h = 16, 16
    raw = b""
    for row in rows:
        raw += b"\x00"
        for ch in row.ljust(w, ".")[:w]:
            if ch == ".":
                raw += b"\x00\x00\x00\x00"
            else:
                c = palette[ch]
                raw += bytes([(c >> 16) & 255, (c >> 8) & 255, c & 255, 255])

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    with open(path, "wb") as fh:
        fh.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                 + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


if __name__ == "__main__":
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    for name, (palette, rows) in ICONS.items():
        assert len(rows) == 16, name
        png(os.path.join(out, name + ".png"), rows, palette)
        print("wrote", name)
