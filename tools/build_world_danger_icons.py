"""Generates the World Danger HUD icons (run from the project root: python tools/build_world_danger_icons.py).

One 16 x 16 pixel-art icon per 10 % of World Danger: level_00.png (0-9 %) ... level_09.png (90-99 %) and
level_10.png (100 %). Each is a skull on a medallion; the colour runs green -> yellow -> red -> violet and the
details escalate: glowing eyes (20 %), horns (40 %), cracks (60 %), flames (80 %), crown of void fire (100 %).
WorldThreatHud mirrors COLORS for its bar: change both.

  textures/gui/sprites/world_danger/level_XX.png
"""

import os
import sys

from PIL import Image

OUT = os.path.join("src", "main", "resources", "assets", "simpleskills", "textures", "gui", "sprites",
                   "world_danger")

# Medallion colour and glow colour (eyes, flames, HUD bar) per level.
COLORS = [
    ((0x4E, 0x9A, 0x5A), (0x8D, 0xE8, 0x9A)),
    ((0x6F, 0xAE, 0x45), (0xB2, 0xEC, 0x7A)),
    ((0x9D, 0xBA, 0x3A), (0xDD, 0xF0, 0x6A)),
    ((0xC9, 0xB9, 0x35), (0xFF, 0xEE, 0x6A)),
    ((0xE0, 0xA0, 0x30), (0xFF, 0xD2, 0x5E)),
    ((0xE5, 0x83, 0x2B), (0xFF, 0xB8, 0x52)),
    ((0xDE, 0x61, 0x27), (0xFF, 0x96, 0x48)),
    ((0xCF, 0x41, 0x26), (0xFF, 0x74, 0x3E)),
    ((0xB5, 0x2A, 0x2E), (0xFF, 0x55, 0x48)),
    ((0x8E, 0x1C, 0x3C), (0xFF, 0x3D, 0x6E)),
    ((0x4A, 0x14, 0x66), (0xD8, 0x6B, 0xFF)),
]

SKULL = [  # 8 x 8, placed at columns 4-11, rows 5-12
    "..####..",
    ".######.",
    "########",
    "#ee##ee#",
    "#ee##ee#",
    "###nn###",
    ".######.",
    ".#.##.#.",
]
BONE = (0xEE, 0xE7, 0xD6)
BONE_SHADE = (0xB9, 0xAE, 0x97)
SOCKET = (0x1B, 0x14, 0x18)
HORN = (0xD9, 0xCF, 0xB8)
HORN_SHADE = (0x8C, 0x7F, 0x6A)
CX, CY, R = 7.5, 9.0, 6.6


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def icon(level):
    base, bright = COLORS[level]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()

    def put(x, y, rgb, a=255):
        if 0 <= x < 16 and 0 <= y < 16:
            px[x, y] = (*rgb, a)

    def inside(x, y, r=R):
        return (x - CX) ** 2 + (y - CY) ** 2 <= r * r

    outline = mix(base, (0x0C, 0x08, 0x0C), 0.82)

    # Outer glow at 100 %.
    if level == 10:
        for y in range(16):
            for x in range(16):
                if inside(x, y, R + 1.6) and not inside(x, y, R + 0.9):
                    put(x, y, bright, 110)

    # Medallion: dark rim, radial gradient from a lit upper-left to a shaded lower-right.
    for y in range(16):
        for x in range(16):
            if inside(x, y, R + 0.9) and not inside(x, y):
                put(x, y, outline)
            elif inside(x, y):
                d = ((x - CX + 1.5) ** 2 + (y - CY + 1.5) ** 2) ** 0.5 / (R + 1.5)
                put(x, y, mix(mix(base, (255, 255, 255), 0.22), mix(base, (0, 0, 0), 0.38), min(1.0, d)))

    # Cracks across the medallion.
    if level >= 6:
        crack = mix(base, (0, 0, 0), 0.6)
        for x, y in [(2, 8), (3, 9), (3, 10), (2, 11), (13, 6), (12, 7), (13, 8), (12, 13), (11, 14)]:
            put(x, y, crack)

    # Horns rising from the rim.
    if level >= 4:
        left = [(3, 5, True), (4, 4, False), (3, 4, False), (4, 3, True), (2, 3, False), (3, 3, False),
                (2, 2, False), (1, 2, True), (1, 1, True)]
        for x, y, shade in left:
            put(x, y, HORN_SHADE if shade else HORN)
            put(15 - x, y, HORN_SHADE if shade else HORN)  # mirrored right horn

    # Flames on top of the medallion.
    if level >= 8:
        hot = (0xFF, 0xF0, 0xB0) if level < 10 else (0xFF, 0xE8, 0xFF)
        flames = [(6, 1), (9, 1), (5, 2), (6, 2), (7, 2), (8, 2), (9, 2), (10, 2)]
        if level >= 9:
            flames += [(7, 0), (4, 1), (11, 1)]
        if level == 10:
            flames += [(8, 0), (5, 0), (10, 0), (3, 1), (12, 1)]
        for x, y in flames:
            put(x, y, bright)
        for x, y in [(7, 2), (8, 2)] + ([(7, 1), (8, 1)] if level >= 9 else []):
            put(x, y, hot)

    # Skull.
    eyes = SOCKET if level < 2 else bright
    if level == 10:
        eyes = (0xFF, 0xE3, 0x6B)
    for row, line in enumerate(SKULL):
        for col, ch in enumerate(line):
            x, y = 4 + col, 5 + row
            if ch == "#":
                lower_right = col >= 6 or row >= 6
                put(x, y, BONE_SHADE if lower_right else BONE)
            elif ch == "e":
                put(x, y, eyes)
            elif ch == "n":
                put(x, y, SOCKET)
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    icons = [icon(level) for level in range(11)]
    for level, img in enumerate(icons):
        img.save(os.path.join(OUT, "level_%02d.png" % level))
    if len(sys.argv) > 1:  # optional preview sheet: python tools/build_world_danger_icons.py preview.png
        sheet = Image.new("RGBA", (11 * 18 * 8, 18 * 8), (0x18, 0x20, 0x2A, 255))
        for level, img in enumerate(icons):
            sheet.alpha_composite(img.resize((128, 128), Image.NEAREST), (level * 144 + 8, 8))
        sheet.save(sys.argv[1])
    print("wrote %d icons to %s" % (len(icons), OUT))


if __name__ == "__main__":
    main()
