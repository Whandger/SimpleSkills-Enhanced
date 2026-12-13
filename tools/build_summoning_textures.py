"""Generates the shared Summoning textures (run from the project root: python tools/build_summoning_textures.py).

Five tileable 64x64 overlay textures, one per shadow appearance. They are scrolled over the original mob
model by an additive energy-swirl pass, so black = invisible and bright pixels glow. Every mob reuses
the same five files. Plus the 256x256 summoning circle drawn under auras and summons, and the misty
ghost body used by Shadow Auras (tinted lavender in code, so every mob reads as the same pale ghost).
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join("src", "main", "resources", "assets", "simpleskills", "textures", "entity", "summoning")
SIZE = 64


def tileable_noise(size, cells, seed):
    """Value noise that wraps on both axes."""
    rng = np.random.default_rng(seed)
    grid = rng.random((cells, cells))
    xs = np.linspace(0, cells, size, endpoint=False)
    x0 = np.floor(xs).astype(int)
    t = xs - x0
    t = t * t * (3 - 2 * t)
    x1 = (x0 + 1) % cells
    a = grid[np.ix_(x0, x0)]
    b = grid[np.ix_(x0, x1)]
    c = grid[np.ix_(x1, x0)]
    d = grid[np.ix_(x1, x1)]
    ty = t[:, None]
    tx = t[None, :]
    return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty


def fbm(size, seed, octaves=4):
    total = np.zeros((size, size))
    amp = 1.0
    norm = 0.0
    for i in range(octaves):
        total += tileable_noise(size, 4 * 2 ** i, seed + i) * amp
        norm += amp
        amp *= 0.5
    return total / norm


def to_image(rgb):
    arr = np.clip(rgb * 255, 0, 255).astype(np.uint8)
    alpha = np.full(arr.shape[:2], 255, dtype=np.uint8)
    return Image.fromarray(np.dstack([arr, alpha]), "RGBA")


def colorize(mask, color):
    r, g, b = [c / 255.0 for c in color]
    return np.dstack([mask * r, mask * g, mask * b])


def void_texture():
    n = fbm(SIZE, 11)
    smoke = np.clip((n - 0.45) * 2.4, 0, 1) ** 1.6
    wisps = np.clip((fbm(SIZE, 37, 3) - 0.55) * 3.0, 0, 1)
    return to_image(colorize(smoke, (150, 60, 255)) + colorize(wisps, (90, 20, 160)))


def spectral_texture():
    y = np.arange(SIZE)[:, None]
    x = np.arange(SIZE)[None, :]
    n = fbm(SIZE, 5, 3)
    waves = 0.5 + 0.5 * np.sin((y / SIZE) * math.pi * 2 * 4 + n * 6 + (x / SIZE) * math.pi * 2)
    bands = np.clip((waves - 0.72) * 4.0, 0, 1)
    mist = np.clip((n - 0.5) * 2.0, 0, 1) * 0.5
    return to_image(colorize(bands, (110, 235, 255)) + colorize(mist, (60, 160, 220)))


def crimson_texture():
    img = Image.new("RGB", (SIZE * 3, SIZE * 3), (0, 0, 0))
    draw = ImageDraw.Draw(img)
    rnd = random.Random(7)
    for _ in range(9):
        x, y = rnd.uniform(0, SIZE), rnd.uniform(0, SIZE)
        angle = rnd.uniform(0, math.tau)
        for _ in range(40):
            nx = x + math.cos(angle) * 2.2
            ny = y + math.sin(angle) * 2.2
            for ox in (0, SIZE, 2 * SIZE):
                for oy in (0, SIZE, 2 * SIZE):
                    draw.line([(x + ox, y + oy), (nx + ox, ny + oy)], fill=(255, 40, 60), width=1)
            x, y = nx % SIZE, ny % SIZE
            angle += rnd.uniform(-0.6, 0.6)
            if rnd.random() < 0.08:
                angle += rnd.choice([-1.2, 1.2])
    tile = img.crop((SIZE, SIZE, SIZE * 2, SIZE * 2))
    glow = tile.filter(ImageFilter.GaussianBlur(1.2))
    arr = np.asarray(tile, dtype=float) / 255.0 + np.asarray(glow, dtype=float) / 255.0 * 0.8
    pulse = np.clip((fbm(SIZE, 21, 3) - 0.5) * 1.5, 0, 1)
    return to_image(arr + colorize(pulse, (120, 0, 20)))


def galactic_texture():
    nebula_a = np.clip((fbm(SIZE, 3) - 0.48) * 2.2, 0, 1)
    nebula_b = np.clip((fbm(SIZE, 17) - 0.52) * 2.2, 0, 1)
    rgb = colorize(nebula_a, (90, 70, 255)) * 0.8 + colorize(nebula_b, (255, 90, 220)) * 0.6
    rnd = random.Random(3)
    for _ in range(46):
        x, y = rnd.randrange(SIZE), rnd.randrange(SIZE)
        bright = rnd.uniform(0.6, 1.0)
        rgb[y, x] = [bright, bright, bright]
        if rnd.random() < 0.25:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                rgb[(y + dy) % SIZE, (x + dx) % SIZE] += bright * 0.35
    return to_image(rgb)


def astral_texture():
    img = Image.new("RGB", (SIZE, SIZE), (0, 0, 0))
    draw = ImageDraw.Draw(img)
    rnd = random.Random(42)
    step = 16
    for gy in range(0, SIZE, step):
        for gx in range(0, SIZE, step):
            cx, cy = gx + step / 2, gy + step / 2
            for _ in range(3):
                a = rnd.choice([0, math.pi / 4, math.pi / 2, 3 * math.pi / 4])
                length = rnd.uniform(3, 6)
                draw.line([(cx - math.cos(a) * length, cy - math.sin(a) * length),
                           (cx + math.cos(a) * length, cy + math.sin(a) * length)], fill=(255, 205, 90), width=1)
            if rnd.random() < 0.5:
                draw.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], outline=(255, 225, 140))
    glow = img.filter(ImageFilter.GaussianBlur(1.0))
    arr = np.asarray(img, dtype=float) / 255.0 * 0.9 + np.asarray(glow, dtype=float) / 255.0 * 0.7
    sky = np.clip((fbm(SIZE, 9, 3) - 0.5) * 1.8, 0, 1)
    rgb = arr + colorize(sky, (80, 150, 255)) * 0.6
    for _ in range(20):
        x, y = rnd.randrange(SIZE), rnd.randrange(SIZE)
        rgb[y, x] = [0.7, 0.85, 1.0]
    return to_image(rgb)


def ghost_texture():
    """Pale, softly mottled mist: the body of a Shadow Aura before the lavender tint."""
    n = fbm(SIZE, 71, 4)
    streaks = 0.5 + 0.5 * np.sin((np.arange(SIZE)[:, None] / SIZE) * math.pi * 2 * 3 + n * 5)
    v = 0.80 + 0.14 * n + 0.06 * streaks
    return to_image(np.dstack([np.clip(v, 0, 1)] * 3))


def circle_texture():
    size = 256
    scale = 4
    big = size * scale
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    c = big / 2
    white = (255, 255, 255, 255)

    def ring(radius, width, alpha=255):
        draw.ellipse([c - radius, c - radius, c + radius, c + radius], outline=(255, 255, 255, alpha), width=width)

    ring(c - 8, 14)
    ring(c - 40, 6)
    ring(c * 0.62, 10)
    ring(c * 0.55, 4, 200)
    ring(c * 0.22, 6)

    # Rune band between the two outer rings.
    rnd = random.Random(99)
    runes = 28
    band = c - 24
    for i in range(runes):
        a = i / runes * math.tau
        rx, ry = c + math.cos(a) * band, c + math.sin(a) * band
        tangent = a + math.pi / 2
        for _ in range(3):
            o = rnd.uniform(-10, 10)
            l = rnd.uniform(8, 14)
            ta = tangent + rnd.choice([0, math.pi / 2, math.pi / 4])
            sx = rx + math.cos(a) * o
            sy = ry + math.sin(a) * o
            draw.line([(sx - math.cos(ta) * l, sy - math.sin(ta) * l), (sx + math.cos(ta) * l, sy + math.sin(ta) * l)],
                      fill=white, width=5)

    # Star polygon inside.
    points = 7
    radius = c * 0.6
    verts = [(c + math.cos(i / points * math.tau - math.pi / 2) * radius,
              c + math.sin(i / points * math.tau - math.pi / 2) * radius) for i in range(points)]
    for i in range(points):
        draw.line([verts[i], verts[(i + 3) % points]], fill=(255, 255, 255, 230), width=6)

    # Small satellite circles.
    for i in range(4):
        a = i / 4 * math.tau + math.pi / 4
        sx, sy = c + math.cos(a) * c * 0.62, c + math.sin(a) * c * 0.62
        draw.ellipse([sx - 34, sy - 34, sx + 34, sy + 34], outline=white, width=6)
        draw.ellipse([sx - 10, sy - 10, sx + 10, sy + 10], fill=white)

    img = img.resize((size, size), Image.LANCZOS)
    glow = img.filter(ImageFilter.GaussianBlur(3))
    base = Image.alpha_composite(Image.new("RGBA", (size, size), (0, 0, 0, 0)), glow)
    return Image.alpha_composite(base, img)


def main():
    os.makedirs(OUT, exist_ok=True)
    void_texture().save(os.path.join(OUT, "overlay_void.png"))
    spectral_texture().save(os.path.join(OUT, "overlay_spectral.png"))
    crimson_texture().save(os.path.join(OUT, "overlay_crimson.png"))
    galactic_texture().save(os.path.join(OUT, "overlay_galactic.png"))
    astral_texture().save(os.path.join(OUT, "overlay_astral.png"))
    circle_texture().save(os.path.join(OUT, "summoning_circle.png"))
    ghost_texture().save(os.path.join(OUT, "ghost_body.png"))
    print("textures written to", OUT)


if __name__ == "__main__":
    main()
