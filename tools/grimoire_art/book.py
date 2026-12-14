"""Grimoire item icons (32x32 pixel art), open-book cover/page textures, flame sheet and helpers."""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from paint import RUNE_STROKES, noise, rune_glyph

VARIANTS = {
    'base': dict(c0=(46, 48, 104), c1=(66, 62, 130), dark=(20, 18, 46), gem=(90, 235, 240), gem_dark=(20, 120, 140),
                 trim=(214, 170, 82), trim_dark=(130, 90, 40), trim_hi=(255, 228, 150), rune=(110, 240, 245), ribbon=(60, 175, 190)),
    'crimson': dict(c0=(30, 20, 20), c1=(48, 30, 28), dark=(10, 6, 6), gem=(255, 60, 60), gem_dark=(140, 10, 20),
                    trim=(180, 140, 80), trim_dark=(100, 70, 40), trim_hi=(240, 205, 140), rune=(255, 70, 60), ribbon=(185, 30, 40)),
    'celestial': dict(c0=(222, 222, 232), c1=(245, 244, 250), dark=(150, 150, 170), gem=(90, 160, 255), gem_dark=(30, 70, 170),
                      trim=(224, 182, 82), trim_dark=(150, 110, 45), trim_hi=(255, 236, 160), rune=(120, 190, 255), ribbon=(80, 150, 230)),
}
CRACK = (255, 50, 40)
CRACK_GLOW = (92, 16, 14)
SKY = (140, 200, 255)
OUTLINE = (14, 10, 20)
PAGE = (236, 222, 190)
PAGE_SH = (196, 176, 136)


# ------------------------------------------------------------------ icons
def icon(variant):
    W = 32
    im = np.zeros((W, W, 4), np.uint8)

    def px(x, y, col, a=255):
        if 0 <= x < W and 0 <= y < W:
            im[y, x] = (*col, a)

    def side_for(x):
        if variant == 'both':
            return VARIANTS['crimson'] if x < 16 else VARIANTS['celestial']
        return VARIANTS[variant]

    def vname(x):
        if variant == 'both':
            return 'crimson' if x < 16 else 'celestial'
        return variant

    rnd = random.Random(7)
    X0, X1, Y0, Y1 = 7, 25, 3, 25          # front cover
    # page block (right and bottom thickness)
    for y in range(Y0 + 2, Y1 + 3):
        for x in (X1 + 1, X1 + 2):
            px(x, y, PAGE if (y + x) % 2 else PAGE_SH)
    for x in range(X0 + 1, X1 + 3):
        for y in (Y1 + 1, Y1 + 2):
            px(x, y, PAGE if x % 2 else PAGE_SH)
    # back cover edge
    for y in range(Y0 + 3, Y1 + 4):
        px(X1 + 3, y, side_for(X1)['dark'])
    for x in range(X0 + 2, X1 + 4):
        px(x, Y1 + 3, side_for(x)['dark'])
    # spine
    for y in range(Y0 + 1, Y1 + 3):
        for x in range(X0 - 3, X0):
            v = side_for(x)
            shade = v['dark'] if x == X0 - 3 else v['c0']
            px(x, y, shade)
    # spine runes
    for i, y in enumerate(range(Y0 + 4, Y1 - 1, 4)):
        v = side_for(X0 - 2)
        px(X0 - 2, y, v['rune']); px(X0 - 2, y + 1, v['rune'] if i % 2 else v['c0'])
        px(X0 - 1, y + 1, v['rune'] if i % 2 == 0 else v['c0'])
    for y in (Y0 + 2, Y1):
        for x in range(X0 - 3, X0):
            px(x, y, side_for(x)['trim'])
    # cover fill
    n = noise(32, 6, 3)
    for y in range(Y0, Y1 + 1):
        for x in range(X0, X1 + 1):
            v = side_for(x)
            t = (y - Y0) / (Y1 - Y0)
            base = np.array(v['c1']) * (1 - t) + np.array(v['c0']) * t
            base = base * (0.9 + 0.2 * n[y, x])
            px(x, y, tuple(int(c) for c in np.clip(base, 0, 255)))
    # crimson cracks / celestial filigree
    for k, (sx, sy, dx, dy) in enumerate([(13, 10, -1, -1), (19, 18, 1, 1), (13, 18, -1, 1), (20, 10, 1, -1), (16, 21, 0, 1)]):
        name = vname(sx)
        if name == 'crimson':
            x, y = sx, sy
            for step in range(6):
                if X0 + 1 <= x <= X1 - 1 and Y0 + 1 <= y <= Y1 - 1:
                    px(x, y, CRACK if step < 4 else CRACK_GLOW)
                x += dx if dx else rnd.choice((-1, 1))
                y += dy if (step % 2 == 0 or dx == 0) else 0
        elif name == 'celestial':
            x, y = sx + dx * 2, sy + dy * 2
            for step in range(3):
                if X0 + 1 <= x <= X1 - 1 and Y0 + 1 <= y <= Y1 - 1:
                    px(x, y, SKY)
                x += dx if dx else 1
                y += dy if step % 2 == 0 else 0
    # corner brackets
    for (cx, cy, dx, dy) in [(X0, Y0, 1, 1), (X1, Y0, -1, 1), (X0, Y1, 1, -1), (X1, Y1, -1, -1)]:
        v = side_for(cx)
        for k in range(4):
            px(cx + dx * k, cy, v['trim'] if k else v['trim_hi'])
            px(cx, cy + dy * k, v['trim'])
        px(cx + dx, cy + dy, v['trim_dark'])
        px(cx + dx * 2, cy + dy * 2, v['gem'])
    # clasp
    v = side_for(X1)
    for y in range(12, 16):
        px(X1 + 1, y, v['trim']); px(X1 + 2, y, v['trim_dark'])
    px(X1 + 1, 13, v['trim_hi'])
    # emblem: 8-point compass star
    cx, cy = 16, 14
    big = Image.new('L', (256, 256), 0)
    star_pts = []
    for i in range(16):
        r = 7.6 if i % 4 == 0 else (5.2 if i % 2 == 0 else 3.3)
        a = -math.pi / 2 + i * math.pi / 8
        star_pts.append(((cx + 0.5 + r * math.cos(a)) * 8, (cy + 0.5 + r * math.sin(a)) * 8))
    ImageDraw.Draw(big).polygon(star_pts, fill=255)
    mask = np.asarray(big.resize((32, 32), Image.BOX)) > 100
    for y in range(32):
        for x in range(32):
            if mask[y, x]:
                v = side_for(x)
                edge = not (mask[y - 1, x] and mask[y + 1, x] and mask[y, x - 1] and mask[y, x + 1])
                lit = (x - cx) + (y - cy) < 0
                px(x, y, v['trim_dark'] if edge and not lit else (v['trim_hi'] if lit and not edge else v['trim']))
    # eye gem (split for both)
    for y in range(cy - 2, cy + 3):
        for x in range(cx - 2, cx + 3):
            d = ((x - cx) / 2.6) ** 2 + ((y - cy) / 2.2) ** 2
            if d <= 1.0:
                v = side_for(x)
                col = v['gem'] if d < 0.55 else v['gem_dark']
                px(x, y, col)
    v = side_for(cx)
    if variant in ('base',):
        px(cx, cy - 1, (10, 30, 40)); px(cx, cy, (10, 30, 40)); px(cx, cy + 1, (10, 30, 40))
        px(cx - 1, cy - 1, (230, 255, 255))
    else:
        px(cx - 1, cy - 1, (255, 255, 255))
    # ribbon
    rib = side_for(X0 + 3)['ribbon']
    for y in range(Y1 + 1, 31):
        px(X0 + 3, y, rib); px(X0 + 4, y, tuple(int(c * 0.7) for c in rib))
    px(X0 + 3, 31, rib)
    # outline: any transparent pixel adjacent to opaque gets outline
    alpha = im[..., 3].copy()
    for y in range(32):
        for x in range(32):
            if alpha[y, x] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    xx, yy = x + dx, y + dy
                    if 0 <= xx < 32 and 0 <= yy < 32 and alpha[yy, xx] > 0:
                        im[y, x] = (*OUTLINE, 255)
                        break
    return Image.fromarray(im, 'RGBA')


# ------------------------------------------------------- open-book covers
def cover(variant, w=288, h=352, margin=16):
    """Right-half cover, spine at x=0. Pages sit inside [0, w-margin] x [margin, h-margin]."""
    v = VARIANTS[variant]
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    n = noise(max(w, h), 20, 11)[:h, :w] * 0.6 + noise(max(w, h), 5, 12)[:h, :w] * 0.4
    t = yy / h
    base = np.array(v['c1'], np.float32) * (1 - t[..., None]) + np.array(v['c0'], np.float32) * t[..., None]
    base *= (0.86 + 0.24 * n)[..., None]
    gutter = np.clip(1 - xx / 26.0, 0, 1)
    base *= (1 - 0.55 * gutter)[..., None]
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), 'RGB').convert('RGBA')
    d = ImageDraw.Draw(img)
    # rounded outer silhouette
    m = Image.new('L', (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle([-20, 0, w - 1, h - 1], radius=14, fill=255)
    img.putalpha(m)
    d = ImageDraw.Draw(img)
    # gold tooled border
    d.rounded_rectangle([-10, 5, w - 6, h - 6], radius=10, outline=v['trim_dark'] + (255,), width=3)
    d.rounded_rectangle([-10, 8, w - 9, h - 9], radius=8, outline=v['trim'] + (255,), width=2)
    if variant == 'crimson':
        glow = Image.new('L', (w, h), 0)
        gd = ImageDraw.Draw(glow)
        rnd = random.Random(5)
        for _ in range(9):
            x, y = rnd.uniform(0, w), rnd.choice([rnd.uniform(0, 16), rnd.uniform(h - 16, h), rnd.uniform(0, h)])
            pts = [(x, y)]
            ang = rnd.uniform(0, 2 * math.pi)
            for _ in range(14):
                ang += rnd.uniform(-0.6, 0.6)
                x += math.cos(ang) * 9; y += math.sin(ang) * 9
                pts.append((x, y))
            gd.line(pts, fill=255, width=3)
        layer = Image.new('RGBA', (w, h), CRACK + (0,))
        layer.putalpha(glow.filter(ImageFilter.GaussianBlur(4)).point(lambda p: int(p * 0.8)))
        img = Image.alpha_composite(img, layer)
        layer = Image.new('RGBA', (w, h), (255, 150, 120, 0))
        layer.putalpha(glow)
        img = Image.alpha_composite(img, layer)
        img.putalpha(m)
    elif variant == 'celestial':
        d = ImageDraw.Draw(img)
        for (x0, y0, s) in [(w - 30, 30, 1), (w - 30, h - 30, -1)]:
            for k in range(3):
                r = 12 + k * 7
                d.arc([x0 - r, y0 - r, x0 + r, y0 + r], 90 if s > 0 else 180, 270 if s > 0 else 360, fill=SKY + (255,), width=2)
    d = ImageDraw.Draw(img)
    # metal corner plates with gems at the outer corners
    for (cx, cy, sx, sy) in [(w - 1, 0, -1, 1), (w - 1, h - 1, -1, -1)]:
        plate = [(cx, cy), (cx + sx * 44, cy), (cx + sx * 30, cy + sy * 10), (cx + sx * 10, cy + sy * 30), (cx, cy + sy * 44)]
        d.polygon(plate, fill=v['trim'] + (255,), outline=v['trim_dark'] + (255,))
        d.line([(cx + sx * 6, cy + sy * 6), (cx + sx * 34, cy + sy * 6)], fill=v['trim_hi'] + (255,), width=2)
        gx, gy = cx + sx * 15, cy + sy * 15
        d.polygon([(gx, gy - 6), (gx + 6, gy), (gx, gy + 6), (gx - 6, gy)], fill=v['gem'] + (255,), outline=v['gem_dark'] + (255,))
        d.point((gx - 1, gy - 2), fill=(255, 255, 255, 255))
    # side studs along the spine edge
    for y in (h // 3, 2 * h // 3):
        d.ellipse([6, y - 5, 16, y + 5], fill=v['trim'] + (255,), outline=v['trim_dark'] + (255,))
    return img


# ----------------------------------------------------------------- pages
INK = (62, 48, 31)
RUNE_INK = (110, 84, 52)


def parchment(w=256, h=320, seed=3):
    n = noise(max(w, h), 22, seed)[:h, :w] * 0.6 + noise(max(w, h), 6, seed + 1)[:h, :w] * 0.4
    fine = np.random.default_rng(seed + 9).random((h, w)).astype(np.float32)
    base = np.ones((h, w, 3), np.float32) * np.array((236, 222, 189), np.float32)
    base *= (0.92 + 0.1 * n + 0.03 * fine)[..., None]
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    base *= (0.86 + 0.14 * np.clip(edge / 18.0, 0, 1))[..., None]
    return Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), 'RGB').convert('RGBA')


def rune_band(d, x0, y0, x1, y1, step=14, h=9, color=RUNE_INK):
    """Rectangular frame of runes between two border lines."""
    d.rectangle([x0, y0, x1, y1], outline=color + (255,), width=2)
    d.rectangle([x0 + 14, y0 + 14, x1 - 14, y1 - 14], outline=color + (255,), width=2)
    k = 0
    for x in range(x0 + 18, x1 - 18, step):
        rune_glyph(d, x, y0 + 3, h, k, fill=color + (255,), width=2); k += 3
        rune_glyph(d, x, y1 - 12, h, k, fill=color + (255,), width=2); k += 5
    for y in range(y0 + 18, y1 - 18, step):
        rune_glyph(d, x0 + 3, y, h, k, fill=color + (255,), width=2); k += 2
        rune_glyph(d, x1 - 10, y, h, k, fill=color + (255,), width=2); k += 7


def flourish(d, cx, y, half, color=RUNE_INK):
    d.line([(cx - half, y), (cx - 8, y)], fill=color + (255,), width=2)
    d.line([(cx + 8, y), (cx + half, y)], fill=color + (255,), width=2)
    d.polygon([(cx, y - 5), (cx + 6, y), (cx, y + 5), (cx - 6, y)], outline=color + (255,), fill=(200, 160, 80, 255))
    for s in (-1, 1):
        d.arc([cx + s * half - 8, y - 8, cx + s * half + 8, y + 8], 0, 360, fill=color + (255,), width=1)


def corner_box(d, x, y, s, idx, color=RUNE_INK):
    d.rectangle([x, y, x + s, y + s], outline=color + (255,), width=2)
    d.rectangle([x + 3, y + 3, x + s - 3, y + s - 3], outline=color + (160,), width=1)
    rune_glyph(d, x + s * 0.32, y + s * 0.22, s * 0.56, idx, fill=color + (255,), width=2)


def page_left():
    """Concept left page: a rune band frame (double rule with runes between, boxed corners) around
    the illustration; the spell name sits at the bottom inside the frame (drawn by the client)."""
    img = parchment(seed=21)
    d = ImageDraw.Draw(img)
    x0, y0, x1, y1, band = 12, 12, 243, 307, 17
    d.rectangle([x0, y0, x1, y1], outline=RUNE_INK + (255,), width=2)
    d.rectangle([x0 + band, y0 + band, x1 - band, y1 - band], outline=RUNE_INK + (255,), width=2)
    k = 0
    for x in range(x0 + band + 5, x1 - band - 6, 13):
        rune_glyph(d, x, y0 + 4, 9, k, fill=RUNE_INK + (255,), width=2); k += 3
        rune_glyph(d, x, y1 - 13, 9, k + 1, fill=RUNE_INK + (255,), width=2); k += 5
    for y in range(y0 + band + 5, y1 - band - 6, 14):
        rune_glyph(d, x0 + 5, y, 9, k, fill=RUNE_INK + (255,), width=2); k += 2
        rune_glyph(d, x1 - 11, y, 9, k + 3, fill=RUNE_INK + (255,), width=2); k += 7
    for i, (x, y) in enumerate([(x0, y0), (x1 - band, y0), (x0, y1 - band), (x1 - band, y1 - band)]):
        d.rectangle([x, y, x + band, y + band], fill=(236, 222, 189, 255))
        corner_box(d, x + 1, y + 1, band - 2, 9 + i * 3)
    return img


def scroll_corner(d, x, y, sx, sy, color=RUNE_INK):
    """Filigree corner ornament like the concept's right page: an L of thin rules ending in curls,
    a small boxed glyph at the corner."""
    c = color + (255,)
    L = 62
    d.line([(x, y), (x + sx * L, y)], fill=c, width=2)
    d.line([(x, y), (x, y + sy * L)], fill=c, width=2)
    d.line([(x + sx * 5, y + sy * 5), (x + sx * (L - 14), y + sy * 5)], fill=color + (170,), width=1)
    d.line([(x + sx * 5, y + sy * 5), (x + sx * 5, y + sy * (L - 14))], fill=color + (170,), width=1)
    for (ex, ey) in [(x + sx * L, y), (x, y + sy * L)]:
        d.arc([ex - 6, ey - 6, ex + 6, ey + 6], 0, 360, fill=c, width=2)
        d.arc([ex - 3, ey - 3, ex + 3, ey + 3], 0, 360, fill=color + (200,), width=1)
    for k in range(3):
        rr = 9 + k * 6
        cx, cy = x + sx * 20, y + sy * 20
        start = {(1, 1): 180, (-1, 1): 270, (1, -1): 90, (-1, -1): 0}[(sx, sy)]
        d.arc([cx - rr, cy - rr, cx + rr, cy + rr], start, start + 90, fill=color + (200 - k * 40,), width=1)
    bx = x + (sx * 8 if sx > 0 else sx * 20)
    by = y + (sy * 8 if sy > 0 else sy * 20)
    corner_box(d, bx, by, 12, 4)


def page_right():
    """Concept right page: filigree corners and an underline flourish under the title. Title, text and
    the rune line (per spell, colored by element, lighting up as the cooldown recharges) are drawn by
    the client."""
    img = parchment(seed=22)
    d = ImageDraw.Draw(img)
    for (x, y, sx, sy) in [(14, 14, 1, 1), (241, 14, -1, 1), (14, 305, 1, -1), (241, 305, -1, -1)]:
        scroll_corner(d, x, y, sx, sy)
    # title underline flourish (y=66)
    y = 66
    d.line([(46, y), (116, y)], fill=RUNE_INK + (255,), width=2)
    d.line([(140, y), (210, y)], fill=RUNE_INK + (255,), width=2)
    d.line([(60, y + 4), (110, y + 4)], fill=RUNE_INK + (140,), width=1)
    d.line([(146, y + 4), (196, y + 4)], fill=RUNE_INK + (140,), width=1)
    for s in (-1, 1):
        d.arc([128 + s * 9 - 6, y - 6, 128 + s * 9 + 6, y + 6], 0, 360, fill=RUNE_INK + (255,), width=2)
    d.polygon([(128, y - 4), (132, y), (128, y + 4), (124, y)], fill=RUNE_INK + (255,))
    return img


def glyph_atlas():
    """The 14 runes in a row (cells 32x48), white strokes with a soft halo: the client tints them
    per spell (fire red, electricity blue, ice light blue, divine gold, unholy purple)."""
    cw, ch, n = 32, 48, len(RUNE_STROKES)
    big = Image.new('L', (cw * n * 4, ch * 4), 0)
    d = ImageDraw.Draw(big)
    for i in range(n):
        rune_glyph(d, i * cw * 4 + 30, 36, 120, i, fill=255, width=16)
    core = big.resize((cw * n, ch), Image.LANCZOS)
    halo = core.filter(ImageFilter.GaussianBlur(3.5)).point(lambda p: min(255, int(p * 1.6)))
    alpha = Image.fromarray(np.maximum(np.asarray(core, np.float32), np.asarray(halo, np.float32) * 0.55).astype(np.uint8))
    img = Image.new('RGBA', core.size, (255, 255, 255, 0))
    img.putalpha(alpha)
    return img


def page_blank():
    img = parchment(seed=23)
    return img


def page_edge():
    w, h = 64, 16
    im = Image.new('RGBA', (w, h), (0, 0, 0, 255))
    d = ImageDraw.Draw(im)
    for y in range(h):
        col = (230, 214, 178) if y % 2 == 0 else (196, 175, 134)
        d.line([(0, y), (w, y)], fill=col + (255,))
    return im


def flame_sheet():
    fw, fh, frames = 32, 64, 4
    sheet = Image.new('RGBA', (fw * frames, fh), (0, 0, 0, 0))
    for f in range(frames):
        layer = Image.new('RGBA', (fw * 4, fh * 4), (0, 0, 0, 0))
        rnd = random.Random(40 + f)
        for i, (col, s) in enumerate([((230, 80, 20), 1.0), ((255, 150, 40), 0.72), ((255, 230, 140), 0.42)]):
            m = Image.new('L', layer.size, 0)
            md = ImageDraw.Draw(m)
            cx, base, W, H = 64 + rnd.uniform(-6, 6), 250, 46 * s, 220 * s
            left, right = [], []
            for k in range(25):
                u = k / 24
                width = W * (math.sin(math.pi * min(1, u * 1.15 + 0.08)) ** 0.8) * (1 - u) ** 0.4
                wob = math.sin(u * 7 + f * 1.6 + i) * 8 * u
                y = base - u * H
                left.append((cx - width + wob, y)); right.append((cx + width + wob, y))
            md.polygon(left + right[::-1], fill=255)
            m = m.filter(ImageFilter.GaussianBlur(4 + i * 2))
            l2 = Image.new('RGBA', layer.size, col + (0,)); l2.putalpha(m)
            layer = Image.alpha_composite(layer, l2)
        sheet.paste(layer.resize((fw, fh), Image.LANCZOS), (f * fw, 0))
    return sheet


def glow_tex():
    s = 64
    yy, xx = np.mgrid[0:s, 0:s].astype(np.float32)
    r = np.hypot(xx - s / 2 + 0.5, yy - s / 2 + 0.5) / (s / 2)
    a = np.clip(1 - r, 0, 1) ** 2
    im = np.zeros((s, s, 4), np.uint8)
    im[..., :3] = 255
    im[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(im, 'RGBA')


def main(item_dir, gui_dir):
    os.makedirs(item_dir, exist_ok=True)
    os.makedirs(gui_dir, exist_ok=True)
    names = {'base': 'spell_grimoire', 'crimson': 'spell_grimoire_crimson', 'celestial': 'spell_grimoire_celestial',
             'both': 'spell_grimoire_both'}
    for k, n in names.items():
        icon(k).save(os.path.join(item_dir, n + '.png'))
    for k in ('base', 'crimson', 'celestial'):
        cover(k).save(os.path.join(gui_dir, 'cover_' + k + '.png'))
    page_left().save(os.path.join(gui_dir, 'page_left.png'))
    page_right().save(os.path.join(gui_dir, 'page_right.png'))
    page_blank().save(os.path.join(gui_dir, 'page_blank.png'))
    glyph_atlas().save(os.path.join(gui_dir, 'glyphs.png'))
    page_edge().save(os.path.join(gui_dir, 'page_edge.png'))
    Image.new('RGBA', (4, 4), (255, 255, 255, 255)).save(os.path.join(gui_dir, 'white.png'))
    print('ok')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
