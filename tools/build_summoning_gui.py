"""Generates the Summoning GUI art (run from the project root: python tools/build_summoning_gui.py).

Everything is drawn procedurally at 2 texels per GUI pixel (supersampled 2x more, then box-filtered), so the
screens stay crisp at GUI scale 2 and 4. Outputs:

  textures/gui/summoning/grimoire_bg.png     baked frame + panels of the Shadow Grimoire (576 x 324 GUI px)
  textures/gui/summoning/extraction_bg.png   baked frame + panels of the Shadow Extraction ritual (544 x 306)
  textures/gui/summoning/magic_circle.png    rotating floor circle under 3D previews (12 frames of 120 x 32)
  textures/gui/sprites/summoning/*.png        buttons, cards, tabs, orbs, icons, bars (GUI atlas sprites)
  textures/entity/summoning/aura_circle.png  cyan rune circle under Shadow Auras in the world
  textures/entity/summoning/crest.png        crest above a summon's name plate

The layout constants below are mirrored by GrimoireLayout/ExtractionLayout in the client code: change both.
"""
import json
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join("src", "main", "resources", "assets", "simpleskills", "textures")
GUI_DIR = os.path.join(ROOT, "gui", "summoning")
SPRITE_DIR = os.path.join(ROOT, "gui", "sprites", "summoning")
ENTITY_DIR = os.path.join(ROOT, "entity", "summoning")

P = 2          # output texels per GUI pixel
SS = 2         # supersampling
K = P * SS     # canvas pixels per GUI pixel

# ----------------------------------------------------------------------------------------------------------
# Palette
# ----------------------------------------------------------------------------------------------------------
STONE_DARK = np.array([16, 13, 23])
STONE_LIGHT = np.array([58, 50, 76])
METAL_DARK = np.array([30, 28, 40])
METAL_LIGHT = np.array([190, 184, 212])
PANEL_TOP = np.array([18, 14, 27])
PANEL_BOTTOM = np.array([10, 8, 15])
VIOLET = (150, 96, 255)
VIOLET_BRIGHT = (214, 184, 255)
VIOLET_DEEP = (52, 20, 104)
CYAN = (96, 236, 255)
CYAN_BRIGHT = (210, 252, 255)
GOLD = (232, 196, 110)

TIER_COLORS = {
    "common": (150, 146, 166),
    "uncommon": (110, 200, 124),
    "rare": (96, 150, 255),
    "elite": (178, 112, 255),
    "boss": (255, 132, 84),
}

# ----------------------------------------------------------------------------------------------------------
# Noise, masks and lighting
# ----------------------------------------------------------------------------------------------------------


def noise(w, h, cell, seed, octaves=4, persistence=0.55):
    """Smooth value noise in [0, 1] (bicubic-upsampled random grids)."""
    rng = np.random.default_rng(seed)
    total = np.zeros((h, w))
    amp, norm = 1.0, 0.0
    for o in range(octaves):
        size = cell / (2 ** o)
        gw, gh = max(2, int(w / size) + 2), max(2, int(h / size) + 2)
        grid = (rng.random((gh, gw)) * 255).astype(np.uint8)
        up = Image.fromarray(grid).resize((int(gw * size), int(gh * size)), Image.BICUBIC)
        total += np.asarray(up, dtype=float)[:h, :w] / 255.0 * amp
        norm += amp
        amp *= persistence
    return np.clip(total / norm, 0, 1)


def mask_from(w, h, painter):
    m = Image.new("L", (w, h), 0)
    painter(ImageDraw.Draw(m))
    return m


def arr(mask):
    return np.asarray(mask, dtype=float) / 255.0


def to_mask(a):
    return Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8))


def depth(mask, width):
    """0 at the shape edge, rising to 1 at `width` pixels inside (repeated erosion)."""
    acc = np.zeros(mask.size[::-1])
    cur = mask
    for _ in range(width):
        cur = cur.filter(ImageFilter.MinFilter(3))
        acc += arr(cur)
    return acc / max(1, width)


def bevel(mask, width, light=(-0.7, -0.7)):
    """Light (+) / shadow (-) of a rounded bevel, lit from the top-left."""
    d = depth(mask, width)
    d = np.sqrt(np.clip(d, 0, 1))
    gy, gx = np.gradient(d)
    shade = -(gx * light[0] + gy * light[1]) * width * 1.1
    return np.clip(shade, -1, 1) * arr(mask)


def shade_rgb(rgb, shade, hi=0.55, lo=0.6):
    rgb = rgb.astype(float)
    up = np.clip(shade, 0, 1)[..., None]
    down = np.clip(-shade, 0, 1)[..., None]
    rgb = rgb + (255 - rgb) * up * hi
    rgb = rgb * (1 - down * lo)
    return rgb


def rgba(rgb, alpha):
    out = np.zeros(alpha.shape + (4,), dtype=np.uint8)
    out[..., :3] = np.clip(rgb, 0, 255)
    out[..., 3] = np.clip(alpha * 255, 0, 255)
    return Image.fromarray(out, "RGBA")


def solid(size, color, alpha):
    rgb = np.empty(alpha.shape + (3,))
    rgb[...] = color
    return rgba(rgb, alpha)


def glow(mask, radius, color, strength=1.0):
    blurred = arr(mask.filter(ImageFilter.GaussianBlur(radius)))
    return solid(mask.size, color, np.clip(blurred * strength, 0, 1))


def comp(base, layer, offset=(0, 0)):
    tmp = Image.new("RGBA", base.size, (0, 0, 0, 0))
    tmp.paste(layer, offset)
    return Image.alpha_composite(base, tmp)


def add_glow(base, layer):
    """Additive blend (light) of an RGBA layer on top of base."""
    b = np.asarray(base, dtype=float)
    l = np.asarray(layer, dtype=float)
    a = l[..., 3:4] / 255.0
    out = b.copy()
    out[..., :3] = np.clip(b[..., :3] + l[..., :3] * a, 0, 255)
    out[..., 3] = np.clip(b[..., 3] + l[..., 3] * (1 - b[..., 3] / 255.0), 0, 255)
    return Image.fromarray(out.astype(np.uint8), "RGBA")


def finish(img):
    """Supersampled canvas -> final texture."""
    return img.resize((img.width // SS, img.height // SS), Image.BOX)


def g(v):
    """GUI pixels -> canvas pixels."""
    return int(round(v * K))


def crop_box(canvas, x0, y0, x1, y1, pad=0):
    return (max(0, int(x0 - pad)), max(0, int(y0 - pad)),
            min(canvas.width, int(x1 + pad) + 1), min(canvas.height, int(y1 + pad) + 1))


def local_rect(fn):
    """Runs a GUI-rectangle painter on a crop of the canvas only (much faster than full-canvas passes)."""
    def wrapper(canvas, x0, y0, x1, y1, *args, pad=14, **kw):
        box = crop_box(canvas, g(x0 - pad), g(y0 - pad), g(x1 + pad), g(y1 + pad))
        sub = canvas.crop(box)
        ox, oy = box[0] / K, box[1] / K
        sub = fn(sub, x0 - ox, y0 - oy, x1 - ox, y1 - oy, *args, **kw)
        canvas.paste(sub, box[:2])
        return canvas
    return wrapper


# ----------------------------------------------------------------------------------------------------------
# Materials
# ----------------------------------------------------------------------------------------------------------


def stone_rgb(w, h, seed, dark=STONE_DARK, light=STONE_LIGHT, cell=None):
    cell = cell or g(14)
    n = noise(w, h, cell, seed, 5)
    fine = noise(w, h, max(2, g(2)), seed + 7, 2)
    t = np.clip(n * 0.8 + fine * 0.35 - 0.18, 0, 1)
    rgb = dark[None, None, :] * (1 - t[..., None]) + light[None, None, :] * t[..., None]
    rng = np.random.default_rng(seed + 3)
    speck = rng.random((h, w))
    rgb[speck > 0.996] += 26
    rgb[speck < 0.004] *= 0.6
    return rgb


def metal_rgb(w, h, seed, dark=METAL_DARK, light=METAL_LIGHT, horizontal=True):
    if horizontal:
        t = np.linspace(0, 1, h)[:, None] * np.ones((1, w))
    else:
        t = np.linspace(0, 1, w)[None, :] * np.ones((h, 1))
    # bright band near the top, darker bottom: classic brushed steel
    band = 0.55 + 0.45 * np.cos((t - 0.28) * math.pi * 1.6)
    brushed = noise(w, h, max(2, g(1)), seed, 2) * 0.25
    v = np.clip(band * 0.75 + brushed, 0, 1) ** 1.4
    return dark[None, None, :] * (1 - v[..., None]) + light[None, None, :] * v[..., None]


def violet_tint(rgb, amount=0.12):
    tint = np.array([120, 70, 220])
    return rgb * (1 - amount) + tint * amount


# ----------------------------------------------------------------------------------------------------------
# Runes (Elder Futhark-like glyphs, unit box: x 0..0.6, y 0..1)
# ----------------------------------------------------------------------------------------------------------
RUNES = [
    [((0, 0), (0, 1)), ((0, .15), (.5, 0)), ((0, .42), (.5, .26))],
    [((0, 1), (0, 0)), ((0, 0), (.5, .3)), ((.5, .3), (.5, 1))],
    [((0, 0), (0, 1)), ((0, .25), (.42, .5)), ((.42, .5), (0, .75))],
    [((0, 0), (0, 1)), ((0, 0), (.45, .22)), ((0, .3), (.45, .52))],
    [((0, 0), (0, 1)), ((0, 0), (.42, .22)), ((.42, .22), (0, .45)), ((0, .45), (.45, 1))],
    [((.45, 0), (0, .32)), ((0, .32), (.45, .64))],
    [((0, 0), (.6, 1)), ((.6, 0), (0, 1))],
    [((0, 0), (0, 1)), ((.5, 0), (.5, 1)), ((0, .3), (.5, .62))],
    [((.25, 0), (.25, 1)), ((0, .36), (.5, .62))],
    [((.25, 0), (.25, 1)), ((.25, 0), (.52, .2)), ((.25, 1), (0, .8))],
    [((.3, 0), (.3, 1)), ((.3, .36), (0, 0)), ((.3, .36), (.6, 0))],
    [((.5, 0), (0, .38)), ((0, .38), (.5, .62)), ((.5, .62), (0, 1))],
    [((.3, 0), (.3, 1)), ((.3, 0), (0, .3)), ((.3, 0), (.6, .3))],
    [((0, 0), (0, 1)), ((0, 0), (.42, .25)), ((.42, .25), (0, .5)), ((0, .5), (.42, .75)), ((.42, .75), (0, 1))],
    [((0, 0), (0, 1)), ((.6, 0), (.6, 1)), ((0, 0), (.3, .3)), ((.3, .3), (.6, 0))],
    [((0, 0), (0, 1)), ((.6, 0), (.6, 1)), ((0, 0), (.6, .42)), ((.6, 0), (0, .42))],
    [((0, 0), (0, 1)), ((0, 0), (.42, .26))],
    [((.3, 0), (.6, .3)), ((.6, .3), (.3, .6)), ((.3, .6), (0, .3)), ((0, .3), (.3, 0))],
    [((0, 0), (0, 1)), ((.6, 0), (.6, 1)), ((0, 0), (.6, 1)), ((.6, 0), (0, 1))],
    [((.3, 0), (.6, .3)), ((.6, .3), (.3, .6)), ((.3, .6), (0, .3)), ((0, .3), (.3, 0)), ((.12, .48), (.6, 1)), ((.48, .48), (0, 1))],
    [((0, 0), (0, 1)), ((0, 0), (.4, .2)), ((.4, .2), (.4, .38)), ((0, 1), (.4, .8)), ((.4, .8), (.4, .62))],
    [((.1, .1), (.35, .35)), ((.35, .35), (.1, .6)), ((.5, .4), (.25, .65)), ((.25, .65), (.5, .9))],
]


def rune_mask(size, glyphs, height, line):
    """Draws glyph strokes into an L mask. glyphs: list of (x, y, index, rotation_deg)."""
    m = Image.new("L", size, 0)
    d = ImageDraw.Draw(m)
    for x, y, index, rot in glyphs:
        glyph = RUNES[index % len(RUNES)]
        c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))
        for (x0, y0), (x1, y1) in glyph:
            pts = []
            for px, py in ((x0, y0), (x1, y1)):
                lx, ly = (px - 0.3) * height, (py - 0.5) * height
                pts.append((x + lx * c - ly * s, y + lx * s + ly * c))
            d.line(pts, fill=255, width=line)
            for px, py in pts:
                d.ellipse([px - line / 2, py - line / 2, px + line / 2, py + line / 2], fill=255)
    return m


def glowing_runes(canvas, glyphs, height, line, color, bright, groove=True, glow_radius=None):
    m = rune_mask(canvas.size, glyphs, height, line)
    if groove:
        dark = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        dark.paste((6, 4, 10, 255), (0, 0), m.filter(ImageFilter.MaxFilter(3)))
        canvas = Image.alpha_composite(canvas, dark)
    canvas = add_glow(canvas, glow(m, glow_radius or line * 2.2, color, 1.6))
    core = solid(canvas.size, color, arr(m) * 0.95)
    canvas = Image.alpha_composite(canvas, core)
    thin = m.filter(ImageFilter.MinFilter(3))
    canvas = Image.alpha_composite(canvas, solid(canvas.size, bright, arr(thin) * 0.85))
    return canvas


# ----------------------------------------------------------------------------------------------------------
# Ornaments
# ----------------------------------------------------------------------------------------------------------


def gem(canvas, cx, cy, r, color=VIOLET, shape="round", setting=True):
    """A cut gem in a metal setting, centred at canvas coordinates."""
    box = crop_box(canvas, cx - r * 8, cy - r * 8, cx + r * 8, cy + r * 8)
    sub = canvas.crop(box)
    sub = _gem(sub, cx - box[0], cy - box[1], r, color, shape, setting)
    canvas.paste(sub, box[:2])
    return canvas


def _gem(canvas, cx, cy, r, color, shape, setting):
    size = canvas.size
    if setting:
        sm = mask_from(*size, lambda d: (
            d.ellipse([cx - r * 1.45, cy - r * 1.45, cx + r * 1.45, cy + r * 1.45], fill=255) if shape == "round"
            else d.polygon([(cx, cy - r * 1.65), (cx + r * 1.25, cy), (cx, cy + r * 1.65), (cx - r * 1.25, cy)], fill=255)))
        metal = metal_rgb(size[0], size[1], 41)
        canvas = Image.alpha_composite(canvas, rgba(shade_rgb(metal, bevel(sm, max(2, int(r * 0.35)))), arr(sm)))
    gm = mask_from(*size, lambda d: (
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=255) if shape == "round"
        else d.polygon([(cx, cy - r * 1.3), (cx + r * 0.9, cy), (cx, cy + r * 1.3), (cx - r * 0.9, cy)], fill=255)))
    canvas = add_glow(canvas, glow(gm, r * 1.6, color, 0.9))
    h, w = size[1], size[0]
    yy, xx = np.mgrid[0:h, 0:w]
    dist = np.sqrt(((xx - cx) / r) ** 2 + ((yy - cy) / r) ** 2)
    base = np.array(color, dtype=float)
    deep = base * 0.28
    t = np.clip(dist, 0, 1)[..., None]
    rgb = base * (1 - t) * 1.15 + deep * t
    # facets: darker lower-right half
    facet = ((xx - cx) + (yy - cy) > 0)[..., None]
    rgb = np.where(facet, rgb * 0.78, rgb)
    canvas = Image.alpha_composite(canvas, rgba(rgb, arr(gm)))
    hl = mask_from(*size, lambda d: d.ellipse([cx - r * 0.55, cy - r * 0.62, cx - r * 0.05, cy - r * 0.18], fill=255))
    canvas = Image.alpha_composite(canvas, solid(size, (255, 255, 255), arr(hl.filter(ImageFilter.GaussianBlur(r * 0.12))) * 0.85))
    return canvas


def metal_shape(canvas, painter, seed=5, bevel_width=None, light=METAL_LIGHT, dark=METAL_DARK):
    full = mask_from(*canvas.size, painter)
    bb = full.getbbox()
    if not bb:
        return canvas
    box = crop_box(canvas, *bb, pad=4)
    m = full.crop(box)
    sub = canvas.crop(box)
    rgb = metal_rgb(m.width, m.height, seed, dark=dark, light=light)
    rgb = violet_tint(rgb, 0.06)
    shaded = shade_rgb(rgb, bevel(m, bevel_width or g(1.5)), hi=0.5, lo=0.55)
    edge = m.filter(ImageFilter.MaxFilter(3))
    sub = Image.alpha_composite(sub, solid(m.size, (6, 5, 9), arr(edge)))
    sub = Image.alpha_composite(sub, rgba(shaded, arr(m)))
    canvas.paste(sub, box[:2])
    return canvas


def corner_ornament(canvas, x, y, fx, fy, size=36):
    """Metal L-bracket with a gem, for the corner at (x, y). fx/fy = +1/-1 point the arms inward."""
    L, T = g(size), g(8)

    def arm(d):
        pts = [
            (x, y), (x + fx * L, y), (x + fx * (L - T * 0.8), y + fy * T), (x + fx * T, y + fy * T),
            (x + fx * T, y + fy * (L - T * 0.8)), (x, y + fy * L),
        ]
        d.polygon(pts, fill=255)
        # spikes at the arm ends
        d.polygon([(x + fx * L, y), (x + fx * (L + T * 1.2), y + fy * T * 0.45), (x + fx * (L - T * 0.8), y + fy * T)], fill=255)
        d.polygon([(x, y + fy * L), (x + fy * 0 + fx * T * 0.45, y + fy * (L + T * 1.2)), (x + fx * T, y + fy * (L - T * 0.8))], fill=255)
        r = g(10.5)
        d.ellipse([x + fx * g(10) - r, y + fy * g(10) - r, x + fx * g(10) + r, y + fy * g(10) + r], fill=255)
        # inner filigree spike along the diagonal
        d.polygon([(x + fx * g(14), y + fy * g(17)), (x + fx * g(22), y + fy * g(22)), (x + fx * g(17), y + fy * g(14))], fill=255)

    canvas = metal_shape(canvas, arm, seed=11, bevel_width=g(2))
    # rivets
    for t in (0.62, 0.86):
        for (rx, ry) in ((x + fx * L * t, y + fy * T * 0.5), (x + fx * T * 0.5, y + fy * L * t)):
            canvas = metal_shape(canvas, lambda d, rx=rx, ry=ry: d.ellipse([rx - g(1.3), ry - g(1.3), rx + g(1.3), ry + g(1.3)], fill=255),
                                 seed=13, bevel_width=g(0.8))
    return gem(canvas, x + fx * g(10), y + fy * g(10), g(6), VIOLET, "round", setting=False)


@local_rect
def recessed_panel(canvas, x0, y0, x1, y1, radius=3, seed=21, fill_top=PANEL_TOP, fill_bottom=PANEL_BOTTOM,
                   border=(74, 66, 98), inner_noise=True):
    """Dark sunken panel with a thin metal lip, lit from the top-left."""
    X0, Y0, X1, Y1 = g(x0), g(y0), g(x1), g(y1)
    lip = mask_from(*canvas.size, lambda d: d.rounded_rectangle([X0, Y0, X1, Y1], g(radius), fill=255))
    inner = mask_from(*canvas.size, lambda d: d.rounded_rectangle([X0 + g(1.5), Y0 + g(1.5), X1 - g(1.5), Y1 - g(1.5)],
                                                                  g(max(1, radius - 1)), fill=255))
    w, h = canvas.size
    lip_rgb = metal_rgb(w, h, seed, dark=np.array([24, 21, 32]), light=np.array(border) * 1.6)
    canvas = Image.alpha_composite(canvas, solid(canvas.size, (4, 3, 7), arr(lip.filter(ImageFilter.MaxFilter(3)))))
    canvas = Image.alpha_composite(canvas, rgba(lip_rgb, arr(lip)))
    t = np.clip((np.mgrid[0:h, 0:w][0] - Y0) / max(1, (Y1 - Y0)), 0, 1)[..., None]
    rgb = fill_top[None, None, :] * (1 - t) + fill_bottom[None, None, :] * t
    if inner_noise:
        n = noise(w, h, g(18), seed + 1, 4)
        rgb = rgb * (0.82 + 0.36 * n[..., None])
    # inner shadow along the top-left edges (sunken)
    d = depth(inner, g(4))
    shadow = (1 - d) * 0.75
    rgb = rgb * (1 - shadow[..., None] * 0.6)
    return Image.alpha_composite(canvas, rgba(rgb, arr(inner)))


def divider(canvas, x0, x1, y, color=(120, 92, 180)):
    X0, X1, Y = g(x0), g(x1), g(y)
    m = mask_from(*canvas.size, lambda d: d.line([(X0, Y), (X1, Y)], fill=255, width=max(1, g(0.75))))
    canvas = add_glow(canvas, glow(m, g(1.2), color, 0.8))
    canvas = Image.alpha_composite(canvas, solid(canvas.size, color, arr(m)))
    cx = (X0 + X1) / 2
    return gem(canvas, cx, Y, g(2.0), VIOLET, "diamond", setting=False)


# ----------------------------------------------------------------------------------------------------------
# The shared stone frame
# ----------------------------------------------------------------------------------------------------------
BAND = 15


def stone_frame(W, H, seed, plaque=None, runes_bottom=False):
    w, h = g(W), g(H)
    canvas = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    outer = mask_from(w, h, lambda d: d.rounded_rectangle([0, 0, w - 1, h - 1], g(7), fill=255))
    inner_box = [g(BAND), g(BAND), w - g(BAND), h - g(BAND)]
    inner = mask_from(w, h, lambda d: d.rounded_rectangle(inner_box, g(3), fill=255))

    # background inside the frame: deep violet-black with fog and vignette
    yy, xx = np.mgrid[0:h, 0:w]
    vign = np.sqrt(((xx - w / 2) / (w / 2)) ** 2 + ((yy - h / 2) / (h / 2)) ** 2)
    fog = noise(w, h, g(60), seed + 5, 4)
    bg = np.array([22, 15, 34])[None, None, :] * (1.15 - 0.55 * vign[..., None])
    bg = bg + np.array([40, 18, 70])[None, None, :] * (fog[..., None] ** 2.2) * 0.45
    bg = bg * (0.9 + 0.2 * noise(w, h, g(4), seed + 6, 2)[..., None])
    canvas = Image.alpha_composite(canvas, rgba(bg, arr(inner)))

    # stone band
    band = to_mask(np.clip(arr(outer) - arr(inner), 0, 1))
    stone = violet_tint(stone_rgb(w, h, seed), 0.08)
    # block seams
    seams = Image.new("L", (w, h), 0)
    sd = ImageDraw.Draw(seams)
    rng = random.Random(seed)
    x = g(30)
    while x < w - g(30):
        sd.line([(x, 0), (x, g(BAND))], fill=255, width=g(0.6))
        sd.line([(x + g(rng.uniform(-8, 8)), h - g(BAND)), (x + g(rng.uniform(-8, 8)), h)], fill=255, width=g(0.6))
        x += g(rng.uniform(38, 58))
    y = g(30)
    while y < h - g(30):
        sd.line([(0, y), (g(BAND), y)], fill=255, width=g(0.6))
        sd.line([(w - g(BAND), y + g(rng.uniform(-6, 6))), (w, y + g(rng.uniform(-6, 6)))], fill=255, width=g(0.6))
        y += g(rng.uniform(34, 50))
    seam_a = arr(seams) * arr(band)
    stone = stone * (1 - seam_a[..., None] * 0.65)
    # cracks
    cracks = Image.new("L", (w, h), 0)
    cd = ImageDraw.Draw(cracks)
    for _ in range(int((W + H) / 18)):
        side = rng.choice("tblr")
        if side in "tb":
            cx0 = rng.uniform(g(20), w - g(20))
            cy0 = rng.uniform(g(1), g(BAND - 1)) if side == "t" else rng.uniform(h - g(BAND - 1), h - g(1))
        else:
            cy0 = rng.uniform(g(20), h - g(20))
            cx0 = rng.uniform(g(1), g(BAND - 1)) if side == "l" else rng.uniform(w - g(BAND - 1), w - g(1))
        pts = [(cx0, cy0)]
        for _ in range(rng.randint(2, 4)):
            pts.append((pts[-1][0] + rng.uniform(-g(4), g(4)), pts[-1][1] + rng.uniform(-g(3), g(3))))
        cd.line(pts, fill=255, width=max(1, g(0.4)))
    crack_a = arr(cracks) * arr(band)
    stone = stone * (1 - crack_a[..., None] * 0.55)
    shade = bevel(band, g(3))
    canvas = Image.alpha_composite(canvas, rgba(shade_rgb(stone, shade, hi=0.35, lo=0.5), arr(band)))

    # inner lip (thin bronze-steel line) and outer metal rim
    lip = to_mask(np.clip(arr(inner.filter(ImageFilter.MaxFilter(g(1.2) * 2 + 1))) - arr(inner), 0, 1))
    canvas = Image.alpha_composite(canvas, rgba(metal_rgb(w, h, seed + 9, light=np.array([150, 140, 176])), arr(lip)))
    rim = to_mask(np.clip(arr(outer) - arr(outer.filter(ImageFilter.MinFilter(g(2.6) * 2 + 1))), 0, 1))
    canvas = Image.alpha_composite(canvas, rgba(shade_rgb(metal_rgb(w, h, seed + 10), bevel(rim, g(1))), arr(rim)))

    # rune channels
    def channel(box):
        m = mask_from(w, h, lambda d: d.rounded_rectangle(box, g(1.5), fill=255))
        c = Image.alpha_composite(Image.new("RGBA", (w, h), (0, 0, 0, 0)), solid((w, h), (8, 6, 12), arr(m) * 0.92))
        return c, m

    glyphs = []
    rng2 = random.Random(seed + 1)
    cy = g(BAND / 2)
    top_ranges = []
    if plaque:
        top_ranges = [(40, plaque[0] - 8), (plaque[1] + 8, W - 40)]
    else:
        top_ranges = [(40, W - 40)]
    for a, b in top_ranges:
        if b - a < 20:
            continue
        ch, _ = channel([g(a), cy - g(4.2), g(b), cy + g(4.2)])
        canvas = Image.alpha_composite(canvas, ch)
        n = int((b - a - 6) / 9)
        for i in range(n):
            glyphs.append((g(a + 6 + i * (b - a - 10) / max(1, n - 1)), cy, rng2.randrange(len(RUNES)), 0))
    for side_x in (g(BAND / 2), w - g(BAND / 2)):
        a, b = 44, H - 44
        mid = H / 2
        for (ra, rb) in ((a, mid - 14), (mid + 14, b)):
            ch, _ = channel([side_x - g(4.2), g(ra), side_x + g(4.2), g(rb)])
            canvas = Image.alpha_composite(canvas, ch)
            n = int((rb - ra - 4) / 9)
            for i in range(n):
                glyphs.append((side_x, g(ra + 6 + i * (rb - ra - 12) / max(1, n - 1)), rng2.randrange(len(RUNES)), 0))
    if runes_bottom:
        cyb = h - g(BAND / 2)
        a, b = 44, W - 44
        ch, _ = channel([g(a), cyb - g(4.2), g(b), cyb + g(4.2)])
        canvas = Image.alpha_composite(canvas, ch)
        n = int((b - a - 6) / 9)
        for i in range(n):
            glyphs.append((g(a + 6 + i * (b - a - 10) / max(1, n - 1)), cyb, rng2.randrange(len(RUNES)), 0))
    canvas = glowing_runes(canvas, glyphs, g(5.6), max(2, g(0.85)), (138, 86, 240), (226, 204, 255), groove=False)

    # mid-side diamonds
    for sx in (g(BAND / 2), w - g(BAND / 2)):
        canvas = gem(canvas, sx, h / 2, g(4.2), VIOLET, "diamond")
    # corners
    canvas = corner_ornament(canvas, g(1.5), g(1.5), 1, 1)
    canvas = corner_ornament(canvas, w - g(1.5), g(1.5), -1, 1)
    canvas = corner_ornament(canvas, g(1.5), h - g(1.5), 1, -1)
    canvas = corner_ornament(canvas, w - g(1.5), h - g(1.5), -1, -1)
    return canvas


@local_rect
def title_plaque(canvas, x0, y0, x1, y1, seed=31):
    """Elongated hexagon plaque with a metal rim and gems on both points."""
    X0, X1, Y0, Y1 = g(x0), g(x1), g(y0), g(y1)
    point = (Y1 - Y0) * 0.6
    cy = (Y0 + Y1) / 2
    outer_pts = [(X0, cy), (X0 + point, Y0), (X1 - point, Y0), (X1, cy), (X1 - point, Y1), (X0 + point, Y1)]
    canvas = add_glow(canvas, glow(mask_from(*canvas.size, lambda d: d.polygon(outer_pts, fill=255)), g(3), VIOLET_DEEP, 0.9))
    canvas = metal_shape(canvas, lambda d: d.polygon(outer_pts, fill=255), seed=seed, bevel_width=g(1.6))
    ins = g(2.2)
    inner_pts = [(X0 + ins * 1.6, cy), (X0 + point + ins * 0.4, Y0 + ins), (X1 - point - ins * 0.4, Y0 + ins),
                 (X1 - ins * 1.6, cy), (X1 - point - ins * 0.4, Y1 - ins), (X0 + point + ins * 0.4, Y1 - ins)]
    im = mask_from(*canvas.size, lambda d: d.polygon(inner_pts, fill=255))
    w, h = canvas.size
    st = violet_tint(stone_rgb(w, h, seed + 2, dark=np.array([12, 9, 18]), light=np.array([40, 32, 58])), 0.1)
    d = depth(im, g(3))
    st = st * (0.55 + 0.45 * d[..., None])
    canvas = Image.alpha_composite(canvas, rgba(st, arr(im)))
    # thin inner glow line
    line = to_mask(np.clip(arr(im) - arr(im.filter(ImageFilter.MinFilter(3))), 0, 1))
    canvas = add_glow(canvas, glow(line, g(0.8), VIOLET, 0.9))
    canvas = gem(canvas, X0 + g(3.5), cy, g(2.6), VIOLET, "diamond", setting=False)
    canvas = gem(canvas, X1 - g(3.5), cy, g(2.6), VIOLET, "diamond", setting=False)
    return canvas


@local_rect
def bar_trough(canvas, x0, y0, x1, y1, seed=41, caps=True):
    """Ornate bar frame: metal rim around a dark trough, diamond end caps."""
    X0, Y0, X1, Y1 = g(x0), g(y0), g(x1), g(y1)
    r = (Y1 - Y0) / 2
    canvas = metal_shape(canvas, lambda d: d.rounded_rectangle([X0, Y0, X1, Y1], r, fill=255), seed=seed, bevel_width=g(1.2))
    im = mask_from(*canvas.size, lambda d: d.rounded_rectangle([X0 + g(2), Y0 + g(2), X1 - g(2), Y1 - g(2)], r - g(2), fill=255))
    w, h = canvas.size
    t = np.clip((np.mgrid[0:h, 0:w][0] - Y0) / max(1, Y1 - Y0), 0, 1)[..., None]
    rgb = np.array([5, 4, 8])[None, None, :] * (1 - t) + np.array([16, 12, 24])[None, None, :] * t
    canvas = Image.alpha_composite(canvas, rgba(rgb, arr(im)))
    if caps:
        cy = (Y0 + Y1) / 2
        canvas = gem(canvas, X0, cy, r * 0.85, VIOLET, "diamond")
        canvas = gem(canvas, X1, cy, r * 0.85, VIOLET, "diamond")
    return canvas


@local_rect
def preview_box(canvas, x0, y0, x1, y1, seed=51):
    """Stone niche behind 3D previews: lighter fogged stone in a metal frame with studs."""
    X0, Y0, X1, Y1 = g(x0), g(y0), g(x1), g(y1)
    canvas = metal_shape(canvas, lambda d: d.rounded_rectangle([X0, Y0, X1, Y1], g(3), fill=255), seed=seed, bevel_width=g(1.2))
    im = mask_from(*canvas.size, lambda d: d.rounded_rectangle([X0 + g(2), Y0 + g(2), X1 - g(2), Y1 - g(2)], g(2), fill=255))
    w, h = canvas.size
    st = violet_tint(stone_rgb(w, h, seed + 3, dark=np.array([20, 16, 30]), light=np.array([66, 56, 90]), cell=g(10)), 0.14)
    # stone brick wall pattern
    bricks = Image.new("L", (w, h), 0)
    bd = ImageDraw.Draw(bricks)
    row_h = g(12)
    for i, y in enumerate(range(Y0, Y1, row_h)):
        bd.line([(X0, y), (X1, y)], fill=255, width=g(0.6))
        off = (g(14) if i % 2 else 0)
        for x in range(X0 + off, X1, g(28)):
            bd.line([(x, y), (x, y + row_h)], fill=255, width=g(0.6))
    st = st * (1 - arr(bricks)[..., None] * 0.5)
    yy, xx = np.mgrid[0:h, 0:w]
    cx, cy = (X0 + X1) / 2, (Y0 + Y1) * 0.55
    vign = np.sqrt(((xx - cx) / ((X1 - X0) / 1.6)) ** 2 + ((yy - cy) / ((Y1 - Y0) / 1.3)) ** 2)
    st = st * np.clip(1.25 - vign[..., None] * 0.8, 0.25, 1.2)
    st = st + np.array([60, 24, 110])[None, None, :] * np.clip(0.9 - vign, 0, 1)[..., None] * 0.35
    canvas = Image.alpha_composite(canvas, rgba(st, arr(im)))
    for sx, sy in ((X0 + g(4), Y0 + g(4)), (X1 - g(4), Y0 + g(4)), (X0 + g(4), Y1 - g(4)), (X1 - g(4), Y1 - g(4))):
        canvas = metal_shape(canvas, lambda d, sx=sx, sy=sy: d.ellipse([sx - g(1.6), sy - g(1.6), sx + g(1.6), sy + g(1.6)], fill=255),
                             seed=seed + 7, bevel_width=g(0.8))
    return canvas


@local_rect
def plate(canvas, x0, y0, x1, y1, seed=61):
    """Small engraved plate (stats line, footers)."""
    X0, Y0, X1, Y1 = g(x0), g(y0), g(x1), g(y1)
    canvas = metal_shape(canvas, lambda d: d.rounded_rectangle([X0, Y0, X1, Y1], g(2), fill=255), seed=seed, bevel_width=g(1),
                         light=np.array([120, 112, 146]), dark=np.array([22, 20, 30]))
    im = mask_from(*canvas.size, lambda d: d.rounded_rectangle([X0 + g(1.5), Y0 + g(1.5), X1 - g(1.5), Y1 - g(1.5)], g(1.5), fill=255))
    w, h = canvas.size
    rgb = np.zeros((h, w, 3)) + np.array([14, 11, 21])
    rgb = rgb * (0.85 + 0.3 * noise(w, h, g(10), seed + 2, 3)[..., None])
    return Image.alpha_composite(canvas, rgba(rgb, arr(im)))


def decorative_medallion(canvas, cx, cy, r, seed=71):
    box = crop_box(canvas, cx - r * 3, cy - r * 3, cx + r * 3, cy + r * 3)
    sub = canvas.crop(box)
    sub = _medallion(sub, cx - box[0], cy - box[1], r, seed)
    canvas.paste(sub, box[:2])
    return canvas


def _medallion(canvas, cx, cy, r, seed):
    canvas = metal_shape(canvas, lambda d: d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=255), seed=seed, bevel_width=g(1.4))
    im = mask_from(*canvas.size, lambda d: d.ellipse([cx - r * 0.66, cy - r * 0.66, cx + r * 0.66, cy + r * 0.66], fill=255))
    canvas = Image.alpha_composite(canvas, solid(canvas.size, (10, 7, 16), arr(im)))
    canvas = glowing_runes(canvas, [(cx, cy, seed % len(RUNES), 0)], r * 0.9, max(2, g(0.8)), VIOLET, VIOLET_BRIGHT, groove=False)
    return canvas


def pedestal(canvas, cx, top_y, half_w, height, seed=81):
    """Stone pedestal seen slightly from above, with a glowing rune square on its top face."""
    box = crop_box(canvas, g(cx - half_w - 10), g(top_y - half_w), g(cx + half_w + 10), g(top_y + height + half_w))
    sub = canvas.crop(box)
    sub = _pedestal(sub, cx - box[0] / K, top_y - box[1] / K, half_w, height, seed)
    canvas.paste(sub, box[:2])
    return canvas


def _pedestal(canvas, cx, top_y, half_w, height, seed):
    CX, TY, HW, HT = g(cx), g(top_y), g(half_w), g(height)
    face_h = HW * 0.36
    top = [(CX - HW, TY), (CX, TY - face_h), (CX + HW, TY), (CX, TY + face_h)]
    left = [(CX - HW, TY), (CX, TY + face_h), (CX, TY + face_h + HT), (CX - HW * 0.92, TY + HT)]
    right = [(CX + HW, TY), (CX, TY + face_h), (CX, TY + face_h + HT), (CX + HW * 0.92, TY + HT)]
    w, h = canvas.size
    for pts, light in ((left, 0.75), (right, 0.5), (top, 1.0)):
        m = mask_from(w, h, lambda d, pts=pts: d.polygon(pts, fill=255))
        st = violet_tint(stone_rgb(w, h, seed, dark=np.array([20, 17, 28]), light=np.array([80, 70, 100]), cell=g(8)), 0.1)
        st = shade_rgb(st, bevel(m, g(1.2)), hi=0.3, lo=0.4) * light
        canvas = Image.alpha_composite(canvas, solid((w, h), (5, 4, 8), arr(m.filter(ImageFilter.MaxFilter(3)))))
        canvas = Image.alpha_composite(canvas, rgba(st, arr(m)))
    # glowing rune square on the top face (an inset rhombus with runes)
    inset = 0.72
    sq = [(CX - HW * inset, TY), (CX, TY - face_h * inset), (CX + HW * inset, TY), (CX, TY + face_h * inset)]
    sm = mask_from(w, h, lambda d: d.polygon(sq, outline=255, width=g(0.9)))
    canvas = add_glow(canvas, glow(mask_from(w, h, lambda d: d.polygon(sq, fill=255)), g(3), VIOLET, 0.55))
    canvas = add_glow(canvas, glow(sm, g(1.5), VIOLET, 1.4))
    canvas = Image.alpha_composite(canvas, solid((w, h), VIOLET_BRIGHT, arr(sm)))
    inset2 = 0.42
    sq2 = [(CX - HW * inset2, TY), (CX, TY - face_h * inset2), (CX + HW * inset2, TY), (CX, TY + face_h * inset2)]
    sm2 = mask_from(w, h, lambda d: d.polygon(sq2, outline=255, width=g(0.7)))
    canvas = add_glow(canvas, glow(sm2, g(1.2), VIOLET, 1.2))
    canvas = Image.alpha_composite(canvas, solid((w, h), VIOLET_BRIGHT, arr(sm2) * 0.9))
    # runes squashed onto the face: small glyph marks between the squares
    glyphs = []
    for i in range(8):
        a = i / 8 * 2 * math.pi + 0.4
        glyphs.append((CX + math.cos(a) * HW * 0.57, TY + math.sin(a) * face_h * 0.57, i * 3 + 1, 0))
    canvas = glowing_runes(canvas, glyphs, g(3.2), max(1, g(0.55)), VIOLET, VIOLET_BRIGHT, groove=False, glow_radius=g(1))
    return canvas


@local_rect
def rune_frame(canvas, x0, y0, x1, y1, seed=91):
    """Center frame of the extraction ritual: a rune-carved border with inward chevrons in the corners."""
    X0, Y0, X1, Y1 = g(x0), g(y0), g(x1), g(y1)
    bw = g(8)
    outer = mask_from(*canvas.size, lambda d: d.rectangle([X0, Y0, X1, Y1], fill=255))
    inner = mask_from(*canvas.size, lambda d: d.rectangle([X0 + bw, Y0 + bw, X1 - bw, Y1 - bw], fill=255))
    w, h = canvas.size
    # dark misty interior
    yy, xx = np.mgrid[0:h, 0:w]
    cx, cy = (X0 + X1) / 2, (Y0 + Y1) * 0.5
    vign = np.sqrt(((xx - cx) / ((X1 - X0) / 2)) ** 2 + ((yy - cy) / ((Y1 - Y0) / 2)) ** 2)
    fog = noise(w, h, g(30), seed + 4, 4)
    rgb = np.array([14, 9, 24])[None, None, :] + np.array([70, 30, 130])[None, None, :] * np.clip(1 - vign, 0, 1)[..., None] ** 1.5 * 0.55
    rgb = rgb + np.array([50, 22, 90])[None, None, :] * (fog[..., None] ** 2.5) * 0.5
    canvas = Image.alpha_composite(canvas, rgba(rgb, arr(inner)))
    band = to_mask(np.clip(arr(outer) - arr(inner), 0, 1))
    st = violet_tint(stone_rgb(w, h, seed, dark=np.array([16, 13, 22]), light=np.array([54, 46, 70])), 0.1)
    canvas = Image.alpha_composite(canvas, rgba(shade_rgb(st, bevel(band, g(1.5)), hi=0.35, lo=0.5), arr(band)))
    rim_o = to_mask(np.clip(arr(outer) - arr(outer.filter(ImageFilter.MinFilter(g(1.2) * 2 + 1))), 0, 1))
    rim_i = to_mask(np.clip(arr(inner.filter(ImageFilter.MaxFilter(g(1.2) * 2 + 1))) - arr(inner), 0, 1))
    for rm in (rim_o, rim_i):
        canvas = Image.alpha_composite(canvas, rgba(metal_rgb(w, h, seed + 2, light=np.array([150, 140, 176])), arr(rm)))
    glyphs = []
    rng = random.Random(seed)
    step = g(8.5)
    x = X0 + g(16)
    while x < X1 - g(16):
        glyphs.append((x, Y0 + bw / 2, rng.randrange(len(RUNES)), 0))
        glyphs.append((x, Y1 - bw / 2, rng.randrange(len(RUNES)), 0))
        x += step
    y = Y0 + g(16)
    while y < Y1 - g(16):
        glyphs.append((X0 + bw / 2, y, rng.randrange(len(RUNES)), 0))
        glyphs.append((X1 - bw / 2, y, rng.randrange(len(RUNES)), 0))
        y += step
    canvas = glowing_runes(canvas, glyphs, g(5), max(2, g(0.8)), (140, 88, 245), (230, 210, 255), groove=False)
    # corner chevrons pointing inward
    for (cxp, cyp, fx, fy) in ((X0, Y0, 1, 1), (X1, Y0, -1, 1), (X0, Y1, 1, -1), (X1, Y1, -1, -1)):
        def chev(d, cxp=cxp, cyp=cyp, fx=fx, fy=fy):
            a = g(14)
            t = g(4)
            d.polygon([(cxp, cyp), (cxp + fx * a, cyp), (cxp + fx * (a - t), cyp + fy * t), (cxp + fx * t, cyp + fy * t),
                       (cxp + fx * t, cyp + fy * (a - t)), (cxp, cyp + fy * a)], fill=255)
            d.polygon([(cxp + fx * g(10), cyp + fy * g(10)), (cxp + fx * g(18), cyp + fy * g(10)), (cxp + fx * g(10), cyp + fy * g(18))], fill=255)
        canvas = metal_shape(canvas, chev, seed=seed + 5, bevel_width=g(1.2))
    return canvas


@local_rect
def parchment(canvas, x0, y0, x1, y1, seed=101):
    """Aged parchment scroll with rolled ends at top and bottom."""
    X0, Y0, X1, Y1 = g(x0), g(y0), g(x1), g(y1)
    roll = g(6)
    w, h = canvas.size
    body = mask_from(w, h, lambda d: d.rectangle([X0 + g(3), Y0 + roll * 0.6, X1 - g(3), Y1 - roll * 0.6], fill=255))
    n = noise(w, h, g(12), seed, 5)
    paper = np.array([214, 192, 146])[None, None, :] * (0.78 + 0.3 * n[..., None])
    d = depth(body, g(6))
    paper = paper * (0.62 + 0.38 * d[..., None])
    stains = noise(w, h, g(30), seed + 3, 3)
    paper = paper * (1 - np.clip(stains - 0.62, 0, 1)[..., None] * 0.9)
    canvas = Image.alpha_composite(canvas, solid((w, h), (20, 14, 8), arr(body.filter(ImageFilter.GaussianBlur(g(1.5)))) * 0.8))
    canvas = Image.alpha_composite(canvas, rgba(paper, arr(body)))
    for ry in (Y0 + roll / 2, Y1 - roll / 2):
        m = mask_from(w, h, lambda d, ry=ry: d.rounded_rectangle([X0, ry - roll / 2, X1, ry + roll / 2], roll / 2, fill=255))
        t = np.clip((np.mgrid[0:h, 0:w][0] - (ry - roll / 2)) / roll, 0, 1)
        shade = np.sin(t * math.pi) ** 0.7
        rgb = np.array([180, 150, 100])[None, None, :] * (0.45 + 0.6 * shade[..., None])
        rgb = rgb * (0.85 + 0.25 * n[..., None])
        canvas = Image.alpha_composite(canvas, solid((w, h), (25, 16, 8), arr(m.filter(ImageFilter.MaxFilter(3)))))
        canvas = Image.alpha_composite(canvas, rgba(rgb, arr(m)))
        for ex in (X0, X1):
            em = mask_from(w, h, lambda d, ex=ex, ry=ry: d.ellipse([ex - roll * 0.35, ry - roll / 2, ex + roll * 0.35, ry + roll / 2], fill=255))
            canvas = Image.alpha_composite(canvas, solid((w, h), (92, 70, 44), arr(em)))
    return canvas


# ----------------------------------------------------------------------------------------------------------
# Screen backgrounds
# ----------------------------------------------------------------------------------------------------------
# Shadow Grimoire (GUI px). Mirrored in ShadowGrimoireScreen.
GRIM_W, GRIM_H = 576, 324
GRIM = {
    "plaque": (150, 426, 2, 24),
    "xp": (26, 27, 550, 43),
    "left_panel": (18, 66, 304, 286),
    "scroll_track": (294, 71, 300, 281),
    "footer": (18, 289, 304, 305),
    "right_panel": (310, 47, 558, 305),
    "preview": (318, 78, 550, 146),
    "stats": (318, 148, 550, 160),
}

# Shadow Extraction (GUI px). Mirrored in ShadowExtractionScreen.
EXT_W, EXT_H = 544, 306
EXT = {
    "plaque": (146, 398, 2, 32),
    "left_panel": (18, 38, 168, 284),
    "chance_bar": (26, 78, 160, 88),
    "frame": (176, 38, 368, 200),
    "info": (176, 203, 368, 228),
    "right_panel": (376, 38, 526, 284),
    "parchment": (382, 150, 520, 280),
    "pedestal": (272, 168, 46, 18),
}


def build_grimoire():
    W, H = GRIM_W, GRIM_H
    pl = GRIM["plaque"]
    canvas = stone_frame(W, H, seed=1234, plaque=(pl[0], pl[1]))
    canvas = title_plaque(canvas, pl[0], pl[2], pl[1], pl[3])
    canvas = bar_trough(canvas, *GRIM["xp"])
    canvas = recessed_panel(canvas, *GRIM["left_panel"])
    tr = GRIM["scroll_track"]
    canvas = recessed_panel(canvas, *tr, radius=2, fill_top=np.array([6, 5, 9]), fill_bottom=np.array([12, 10, 18]),
                            border=(56, 50, 76), inner_noise=False)
    canvas = plate(canvas, *GRIM["footer"])
    canvas = recessed_panel(canvas, *GRIM["right_panel"])
    canvas = preview_box(canvas, *GRIM["preview"])
    canvas = plate(canvas, *GRIM["stats"])
    for cx in (60, W - 60):
        canvas = decorative_medallion(canvas, g(cx), g(H - BAND / 2), g(5.5))
    return finish(canvas)


def build_extraction():
    W, H = EXT_W, EXT_H
    pl = EXT["plaque"]
    canvas = stone_frame(W, H, seed=4321, plaque=(pl[0], pl[1]), runes_bottom=True)
    canvas = title_plaque(canvas, pl[0], pl[2], pl[1], pl[3], seed=37)
    canvas = recessed_panel(canvas, *EXT["left_panel"])
    canvas = bar_trough(canvas, *EXT["chance_bar"], caps=False)
    canvas = rune_frame(canvas, *EXT["frame"])
    cx, ty, hw, ht = EXT["pedestal"]
    canvas = pedestal(canvas, cx, ty, hw, ht)
    canvas = plate(canvas, *EXT["info"])
    canvas = recessed_panel(canvas, *EXT["right_panel"])
    canvas = parchment(canvas, *EXT["parchment"])
    return finish(canvas)


def build_magic_circle(frames=12, color=VIOLET, bright=VIOLET_BRIGHT, w_gui=120, h_gui=32, symmetry=24):
    """Top-down rune circle squashed into an ellipse; frames rotate by one symmetry step for a seamless loop."""
    S = g(w_gui)
    out = []
    for f in range(frames):
        rot = f / frames * (360 / symmetry)
        c = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        cx = cy = S / 2
        rings = Image.new("L", (S, S), 0)
        d = ImageDraw.Draw(rings)
        for rr, wd in ((0.48, 1.6), (0.40, 0.9), (0.27, 0.9), (0.20, 0.7)):
            r = S * rr
            d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=255, width=max(1, g(wd)))
        # hexagram
        for k in range(2):
            pts = []
            for i in range(3):
                a = math.radians(rot * 2 + k * 60 + i * 120 - 90)
                pts.append((cx + math.cos(a) * S * 0.40, cy + math.sin(a) * S * 0.40))
            d.polygon(pts, outline=255, width=max(1, g(0.7)))
        c = add_glow(c, glow(rings, g(2.5), color, 1.4))
        c = Image.alpha_composite(c, solid((S, S), color, arr(rings)))
        glyphs = []
        for i in range(symmetry):
            a = math.radians(i * 360 / symmetry + rot)
            glyphs.append((cx + math.cos(a) * S * 0.44, cy + math.sin(a) * S * 0.44, i * 5 + 2, math.degrees(a) + 90))
        c = glowing_runes(c, glyphs, S * 0.05, max(1, g(0.7)), color, bright, groove=False, glow_radius=g(1.2))
        inner_glow = mask_from(S, S, lambda d: d.ellipse([cx - S * 0.2, cy - S * 0.2, cx + S * 0.2, cy + S * 0.2], fill=255))
        c = add_glow(c, glow(inner_glow, g(6), color, 0.35))
        c = c.resize((S, int(S * h_gui / w_gui)), Image.BICUBIC)
        out.append(finish(c))
    sheet = Image.new("RGBA", (out[0].width, out[0].height * frames), (0, 0, 0, 0))
    for i, fr in enumerate(out):
        sheet.paste(fr, (0, i * fr.height))
    return sheet


# ----------------------------------------------------------------------------------------------------------
# Sprites
# ----------------------------------------------------------------------------------------------------------
SPRITES = {}


def sprite(name, img, w_gui, h_gui, border=None, stretch_inner=False):
    SPRITES[name] = (img, w_gui, h_gui, border, stretch_inner)


def framed_box(w_gui, h_gui, fill_top, fill_bottom, border_light, border_dark, radius=3, glow_color=None,
               glow_strength=0.0, chevrons=None, seed=7, rim=1.6, inner_shine=0.18, noise_amount=0.18):
    w, h = g(w_gui), g(h_gui)
    pad = g(2) if glow_color else 0
    c = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    box = [pad, pad, w - 1 - pad, h - 1 - pad]
    m = mask_from(w, h, lambda d: d.rounded_rectangle(box, g(radius), fill=255))
    if glow_color:
        edge = to_mask(np.clip(arr(m) - arr(m.filter(ImageFilter.MinFilter(5))), 0, 1))
        c = add_glow(c, glow(edge, g(1.6), glow_color, glow_strength))
    metal = metal_rgb(w, h, seed, dark=np.array(border_dark), light=np.array(border_light))
    c = Image.alpha_composite(c, solid((w, h), (4, 3, 7), arr(m.filter(ImageFilter.MaxFilter(3)))))
    c = Image.alpha_composite(c, rgba(shade_rgb(metal, bevel(m, g(1)), 0.45, 0.5), arr(m)))
    ib = [box[0] + g(rim), box[1] + g(rim), box[2] - g(rim), box[3] - g(rim)]
    im = mask_from(w, h, lambda d: d.rounded_rectangle(ib, g(max(1, radius - 1)), fill=255))
    t = np.clip((np.mgrid[0:h, 0:w][0] - ib[1]) / max(1, ib[3] - ib[1]), 0, 1)[..., None]
    rgb = np.array(fill_top)[None, None, :] * (1 - t) + np.array(fill_bottom)[None, None, :] * t
    if noise_amount:
        rgb = rgb * (1 - noise_amount / 2 + noise_amount * noise(w, h, g(8), seed + 1, 3)[..., None])
    shine = np.clip(1 - t * 3.0, 0, 1) * inner_shine
    rgb = rgb + (255 - rgb) * shine
    c = Image.alpha_composite(c, rgba(rgb, arr(im)))
    if chevrons:
        col, bright = chevrons
        cy = h / 2
        ch = Image.new("L", (w, h), 0)
        d = ImageDraw.Draw(ch)
        s = (h - 2 * pad) * 0.22
        for k in range(2):
            ox = pad + g(4) + k * s * 1.2
            d.line([(ox + s, cy - s), (ox, cy), (ox + s, cy + s)], fill=255, width=max(2, g(1.1)))
            ox2 = w - pad - g(4) - k * s * 1.2
            d.line([(ox2 - s, cy - s), (ox2, cy), (ox2 - s, cy + s)], fill=255, width=max(2, g(1.1)))
        c = add_glow(c, glow(ch, g(1.2), col, 1.2))
        c = Image.alpha_composite(c, solid((w, h), bright, arr(ch)))
    return finish(c)


def build_sprites():
    # --- buttons ---
    # large ornate button (EXTRACT SHADOW): 180x24, chevrons on both sides
    sprite("button_large", framed_box(180, 24, (66, 34, 120), (26, 12, 52), (200, 180, 240), (40, 30, 64),
                                      chevrons=(VIOLET, VIOLET_BRIGHT), glow_color=VIOLET, glow_strength=0.5), 180, 24,
           {"left": 26, "top": 6, "right": 26, "bottom": 6})
    sprite("button_large_hover", framed_box(180, 24, (110, 60, 190), (44, 20, 86), (240, 226, 255), (60, 44, 92),
                                            chevrons=(VIOLET, (255, 255, 255)), glow_color=VIOLET_BRIGHT, glow_strength=1.0, inner_shine=0.25),
           180, 24, {"left": 26, "top": 6, "right": 26, "bottom": 6})
    sprite("button_large_disabled", framed_box(180, 24, (40, 36, 48), (22, 20, 28), (120, 116, 132), (30, 28, 36),
                                               chevrons=((80, 76, 90), (130, 126, 140))), 180, 24,
           {"left": 26, "top": 6, "right": 26, "bottom": 6})
    # medium (summon / equip): 200x16
    for name, top, bottom, light, glow_c, gs, chev in (
            ("button", (52, 30, 92), (22, 12, 42), (180, 164, 220), None, 0, (VIOLET, VIOLET_BRIGHT)),
            ("button_hover", (90, 52, 160), (36, 18, 70), (236, 222, 255), VIOLET, 0.8, (VIOLET_BRIGHT, (255, 255, 255))),
            ("button_active", (120, 66, 220), (54, 24, 110), (240, 230, 255), VIOLET_BRIGHT, 1.2, (VIOLET_BRIGHT, (255, 255, 255))),
            ("button_disabled", (38, 35, 46), (20, 18, 26), (110, 106, 124), None, 0, ((80, 76, 90), (120, 116, 130))),
    ):
        sprite(name, framed_box(200, 16, top, bottom, light, (32, 26, 48), radius=3, glow_color=glow_c, glow_strength=gs,
                                chevrons=chev, rim=1.4), 200, 16, {"left": 18, "top": 5, "right": 18, "bottom": 5})
    # small (cancel ritual, misc): 120x14
    for name, top, bottom, light in (("button_small", (44, 24, 52), (20, 10, 26), (170, 150, 196)),
                                     ("button_small_hover", (80, 40, 96), (34, 16, 44), (230, 214, 255))):
        sprite(name, framed_box(120, 14, top, bottom, light, (30, 24, 40), radius=3, rim=1.3), 120, 14,
               {"left": 6, "top": 4, "right": 6, "bottom": 4})

    # --- tabs (92x16) ---
    for name, top, bottom, light, gl in (("tab", (30, 24, 44), (16, 12, 24), (120, 110, 150), None),
                                         ("tab_hover", (48, 34, 74), (24, 16, 38), (190, 176, 226), None),
                                         ("tab_selected", (82, 46, 150), (34, 16, 66), (236, 220, 255), VIOLET)):
        sprite(name, framed_box(92, 16, top, bottom, light, (28, 24, 40), radius=3, glow_color=gl, glow_strength=0.9, rim=1.3),
               92, 16, {"left": 6, "top": 5, "right": 6, "bottom": 5})

    # --- shadow cards (88x104) ---
    for tier, col in TIER_COLORS.items():
        top = tuple(int(v * 0.30) for v in col)
        bottom = tuple(int(v * 0.08) for v in col)
        light = tuple(min(255, int(v * 1.1)) for v in col)
        dark = tuple(int(v * 0.25) for v in col)
        sprite(f"card_{tier}", framed_box(88, 104, top, bottom, light, dark, radius=4, rim=1.6, inner_shine=0.08,
                                          noise_amount=0.25), 88, 104, 8, True)
    sprite("card_locked", framed_box(88, 104, (24, 22, 28), (12, 11, 15), (70, 66, 80), (24, 22, 30), radius=4,
                                     rim=1.6, inner_shine=0.03, noise_amount=0.3), 88, 104, 8, True)
    sprite("card_equipped", framed_box(88, 104, (92, 46, 178), (30, 12, 62), (240, 222, 255), (70, 40, 120), radius=4,
                                       glow_color=VIOLET_BRIGHT, glow_strength=1.3, rim=1.6, inner_shine=0.1,
                                       noise_amount=0.25), 88, 104, 8, True)
    # hover / selection outlines (transparent inside)
    for name, col, a in (("card_hover", (230, 214, 255), 0.55), ("card_selected", (255, 236, 160), 0.9)):
        w, h = g(88), g(104)
        c = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        m = mask_from(w, h, lambda d: d.rounded_rectangle([0, 0, w - 1, h - 1], g(4), outline=255, width=g(1.2)))
        c = add_glow(c, glow(m, g(1.5), col, 0.9))
        c = Image.alpha_composite(c, solid((w, h), col, arr(m) * a))
        sprite(name, finish(c), 88, 104, 8, True)

    # --- appearance style buttons (114x30) ---
    for name, top, bottom, light, gl in (("style", (30, 24, 44), (14, 10, 22), (120, 110, 150), None),
                                         ("style_hover", (50, 36, 80), (22, 14, 36), (196, 182, 230), None),
                                         ("style_selected", (84, 46, 156), (30, 14, 60), (240, 226, 255), VIOLET_BRIGHT),
                                         ("style_locked", (22, 20, 26), (12, 11, 15), (70, 66, 80), None)):
        sprite(name, framed_box(114, 30, top, bottom, light, (26, 22, 36), radius=3, glow_color=gl, glow_strength=0.9,
                                rim=1.3, inner_shine=0.1), 114, 30, {"left": 6, "top": 6, "right": 6, "bottom": 6})

    # --- bars ---
    for name, top, bottom in (("bar_purple", (196, 150, 255), (88, 40, 190)), ("bar_green", (150, 255, 150), (34, 150, 60)),
                              ("bar_blue", (150, 220, 255), (40, 110, 210)), ("bar_gold", (255, 230, 150), (190, 130, 40)),
                              ("bar_red", (255, 140, 140), (170, 30, 40))):
        w, h = g(64), g(8)
        t = np.linspace(0, 1, h)[:, None, None] * np.ones((1, w, 1))
        rgb = np.array(top)[None, None, :] * (1 - t) + np.array(bottom)[None, None, :] * t
        shine = np.clip(1 - np.abs(t - 0.22) * 6, 0, 1) * 0.45
        rgb = rgb + (255 - rgb) * shine
        stripes = (np.sin((np.arange(w)[None, :, None] + np.arange(h)[:, None, None]) * 2 * math.pi / g(6)) > 0.6) * 0.08
        rgb = rgb * (1 - stripes)
        sprite(name, finish(rgba(rgb, np.ones((h, w)))), 64, 8)
    sprite("bar_frame", framed_box(60, 10, (6, 5, 9), (14, 11, 20), (150, 140, 180), (26, 22, 36), radius=4, rim=1.5,
                                   inner_shine=0.0, noise_amount=0.0), 60, 10, {"left": 4, "top": 3, "right": 4, "bottom": 3})
    sprite("scroll_thumb", framed_box(6, 20, (140, 100, 220), (70, 40, 140), (220, 200, 255), (60, 40, 100), radius=2, rim=1,
                                      inner_shine=0.3, noise_amount=0.0), 6, 20, {"left": 2, "top": 3, "right": 2, "bottom": 3})

    # --- orbs (24x24) ---
    for name in ("orb_empty", "orb_spent", "orb_current"):
        S = g(24)
        c = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        cx = cy = S / 2
        c = metal_shape(c, lambda d: d.ellipse([g(1), g(1), S - g(1), S - g(1)], fill=255), seed=3, bevel_width=g(1.5))
        im = mask_from(S, S, lambda d: d.ellipse([g(4), g(4), S - g(4), S - g(4)], fill=255))
        if name == "orb_empty":
            c = Image.alpha_composite(c, solid((S, S), (10, 8, 14), arr(im)))
            c = glowing_runes(c, [(cx, cy, 12, 0)], g(8), max(1, g(0.8)), (70, 50, 110), (110, 90, 150), groove=False, glow_radius=g(0.6))
        elif name == "orb_spent":
            c = Image.alpha_composite(c, solid((S, S), (30, 10, 14), arr(im)))
            x = mask_from(S, S, lambda d: (d.line([(g(8), g(8)), (S - g(8), S - g(8))], fill=255, width=g(1.4)),
                                         d.line([(S - g(8), g(8)), (g(8), S - g(8))], fill=255, width=g(1.4))))
            c = add_glow(c, glow(x, g(1), (200, 50, 60), 1.0))
            c = Image.alpha_composite(c, solid((S, S), (255, 110, 110), arr(x)))
        else:
            yy, xx = np.mgrid[0:S, 0:S]
            dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / (S / 2 - g(4))
            rgb = np.array(VIOLET_BRIGHT)[None, None, :] * np.clip(1 - dist, 0, 1)[..., None] + np.array(VIOLET_DEEP)[None, None, :] * np.clip(dist, 0, 1)[..., None]
            c = Image.alpha_composite(c, rgba(rgb, arr(im)))
            c = add_glow(c, glow(im, g(2.5), VIOLET, 1.0))
            c = glowing_runes(c, [(cx, cy, 12, 0)], g(8), max(1, g(0.9)), (255, 255, 255), (255, 255, 255), groove=False, glow_radius=g(1))
        sprite(name, finish(c), 24, 24)

    # --- icons ---
    def icon(name, w_gui, h_gui, painter, color, bright=None, glow_r=0.8, seed=1):
        w, h = g(w_gui), g(h_gui)
        c = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        m = mask_from(w, h, painter)
        c = add_glow(c, glow(m, g(glow_r), color, 0.9))
        c = Image.alpha_composite(c, solid((w, h), (6, 4, 10), arr(m.filter(ImageFilter.MaxFilter(3)))))
        c = Image.alpha_composite(c, solid((w, h), color, arr(m)))
        if bright:
            c = Image.alpha_composite(c, solid((w, h), bright, arr(m.filter(ImageFilter.MinFilter(3))) * 0.8))
        sprite(name, finish(c), w_gui, h_gui)

    def star(d, s=g(9), filled=True):
        pts = []
        for i in range(10):
            r = s * (0.48 if i % 2 == 0 else 0.2)
            a = math.radians(-90 + i * 36)
            pts.append((s / 2 + math.cos(a) * r, s / 2 + math.sin(a) * r + g(0.3)))
        if filled:
            d.polygon(pts, fill=255)
        else:
            d.polygon(pts, outline=255, width=g(0.7))

    icon("icon_star", 9, 9, lambda d: star(d), GOLD, (255, 246, 200))
    icon("icon_star_empty", 9, 9, lambda d: star(d, filled=False), (90, 84, 104))
    icon("icon_check", 8, 8, lambda d: d.line([(g(1), g(4.2)), (g(3.2), g(6.4)), (g(7), g(1.6))], fill=255, width=g(1.4)),
         (120, 255, 150), (220, 255, 230))

    def lock(d):
        d.rounded_rectangle([g(1.5), g(6.5), g(12.5), g(15)], g(1.5), fill=255)
        d.arc([g(3.5), g(1), g(10.5), g(10)], 180, 360, fill=255, width=g(1.6))
        d.line([(g(3.5 + 0.8), g(5.5)), (g(3.5 + 0.8), g(7))], fill=255, width=g(1.6))
        d.line([(g(10.5 - 0.8), g(5.5)), (g(10.5 - 0.8), g(7))], fill=255, width=g(1.6))
    icon("icon_lock", 14, 16, lock, (128, 120, 146), (190, 184, 206))

    def book(d):
        d.polygon([(g(1), g(2)), (g(5), g(3)), (g(5), g(9.5)), (g(1), g(8.5))], fill=255)
        d.polygon([(g(9), g(2)), (g(5.3), g(3)), (g(5.3), g(9.5)), (g(9), g(8.5))], fill=255)
    icon("icon_book", 10, 10, book, VIOLET, VIOLET_BRIGHT)

    def upgrade(d):
        d.polygon([(g(5), g(0.8)), (g(9.2), g(5)), (g(6.6), g(5)), (g(6.6), g(9.2)), (g(3.4), g(9.2)), (g(3.4), g(5)), (g(0.8), g(5))], fill=255)
    icon("icon_upgrade", 10, 10, upgrade, VIOLET, VIOLET_BRIGHT)

    def stats(d):
        for i, hh in enumerate((4, 7, 5.5, 9)):
            d.rectangle([g(0.8 + i * 2.3), g(9.5 - hh), g(2.4 + i * 2.3), g(9.5)], fill=255)
    icon("icon_stats", 10, 10, stats, VIOLET, VIOLET_BRIGHT)

    def expand(d):
        for (x0, y0, dx, dy) in ((1, 1, 1, 1), (10, 1, -1, 1), (1, 10, 1, -1), (10, 10, -1, -1)):
            d.line([(g(x0), g(y0)), (g(x0 + dx * 3.5), g(y0))], fill=255, width=g(1.2))
            d.line([(g(x0), g(y0)), (g(x0), g(y0 + dy * 3.5))], fill=255, width=g(1.2))
    icon("icon_expand", 11, 11, expand, (176, 160, 214), (230, 220, 255))

    def close(d):
        d.line([(g(2), g(2)), (g(9), g(9))], fill=255, width=g(1.6))
        d.line([(g(9), g(2)), (g(2), g(9))], fill=255, width=g(1.6))
    icon("icon_close", 11, 11, close, (200, 170, 230), (255, 240, 255))
    icon("icon_close_hover", 11, 11, close, (255, 110, 130), (255, 220, 225), glow_r=1.4)

    def rotate(d):
        d.arc([g(1.5), g(1.5), g(8.5), g(8.5)], 30, 320, fill=255, width=g(1.2))
        d.polygon([(g(8.6), g(1.2)), (g(9.2), g(5)), (g(5.8), g(3.4))], fill=255)
    icon("icon_rotate", 10, 10, rotate, (176, 160, 214), (230, 220, 255))

    def arrow(d, left):
        if left:
            d.polygon([(g(8.5), g(1)), (g(1.5), g(8)), (g(8.5), g(15))], fill=255)
        else:
            d.polygon([(g(1.5), g(1)), (g(8.5), g(8)), (g(1.5), g(15))], fill=255)
    icon("arrow_left", 10, 16, lambda d: arrow(d, True), (150, 110, 230), (220, 200, 255))
    icon("arrow_right", 10, 16, lambda d: arrow(d, False), (150, 110, 230), (220, 200, 255))
    icon("arrow_left_hover", 10, 16, lambda d: arrow(d, True), (210, 170, 255), (255, 255, 255), glow_r=1.6)
    icon("arrow_right_hover", 10, 16, lambda d: arrow(d, False), (210, 170, 255), (255, 255, 255), glow_r=1.6)

    # equipped badge (52x10)
    sprite("badge_equipped", framed_box(52, 10, (60, 150, 90), (20, 70, 40), (180, 255, 200), (20, 60, 30), radius=4, rim=1,
                                        inner_shine=0.25, noise_amount=0.0), 52, 10, {"left": 4, "top": 3, "right": 4, "bottom": 3})

    # HUD frame and portrait
    sprite("hud_frame", framed_box(120, 40, (24, 18, 36), (10, 8, 16), (150, 136, 184), (30, 24, 44), radius=4, rim=1.5,
                                   inner_shine=0.06), 120, 40, 8, True)
    w = h = g(32)
    c = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    c = metal_shape(c, lambda d: d.rounded_rectangle([0, 0, w - 1, h - 1], g(4), fill=255), seed=9, bevel_width=g(1.5))
    im = mask_from(w, h, lambda d: d.rounded_rectangle([g(2.5), g(2.5), w - g(2.5), h - g(2.5)], g(3), fill=255))
    yy, xx = np.mgrid[0:h, 0:w]
    dist = np.sqrt((xx - w / 2) ** 2 + (yy - h * 0.6) ** 2) / (w / 2)
    rgb = np.array([60, 26, 110])[None, None, :] * np.clip(1.1 - dist, 0, 1)[..., None] + np.array([10, 7, 16])[None, None, :]
    c = Image.alpha_composite(c, rgba(rgb, arr(im)))
    sprite("hud_portrait", finish(c), 32, 32)

    # banner ribbon (dark translucent band with violet glow edges): 240x44
    w, h = g(240), g(44)
    c = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    yy, xx = np.mgrid[0:h, 0:w]
    fade_x = np.clip(np.minimum(xx, w - xx) / g(40), 0, 1)
    fade_y = np.clip(1 - np.abs(yy - h / 2) / (h / 2), 0, 1) ** 0.6
    alpha = fade_x * fade_y * 0.82
    rgb = np.array([14, 8, 24])[None, None, :] + np.array([50, 20, 90])[None, None, :] * fade_y[..., None] * 0.6
    c = rgba(rgb, alpha)
    for yline in (g(3), h - g(3)):
        lm = mask_from(w, h, lambda d, yline=yline: d.line([(g(20), yline), (w - g(20), yline)], fill=255, width=g(0.8)))
        lm = to_mask(arr(lm) * fade_x)
        c = add_glow(c, glow(lm, g(1.5), GOLD, 1.0))
        c = Image.alpha_composite(c, solid((w, h), (255, 230, 170), arr(lm)))
    sprite("banner", finish(c), 240, 44, {"left": 48, "top": 8, "right": 48, "bottom": 8})


def write_sprites():
    os.makedirs(SPRITE_DIR, exist_ok=True)
    for name, (img, w_gui, h_gui, border, stretch_inner) in SPRITES.items():
        path = os.path.join(SPRITE_DIR, name + ".png")
        img.save(path, optimize=True)
        meta_path = path + ".mcmeta"
        if border is not None:
            scaling = {"type": "nine_slice", "width": w_gui, "height": h_gui, "border": border}
            if stretch_inner:
                scaling["stretch_inner"] = True
        else:
            scaling = {"type": "stretch"}
        with open(meta_path, "w", encoding="utf-8", newline="\n") as f:
            json.dump({"gui": {"scaling": scaling}}, f, indent=2)
            f.write("\n")


# ----------------------------------------------------------------------------------------------------------
# World textures
# ----------------------------------------------------------------------------------------------------------


def build_aura_circle():
    """256x256 dark rune circle with glowing cyan runes, drawn under Shadow Auras."""
    S = 512
    c = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    cx = cy = S / 2
    yy, xx = np.mgrid[0:S, 0:S]
    dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / (S / 2)
    disc = np.clip((0.98 - dist) * 30, 0, 1)
    rgb = np.array([8, 6, 14])[None, None, :] + np.array([30, 14, 60])[None, None, :] * np.clip(1 - dist, 0, 1)[..., None]
    c = rgba(rgb, disc * 0.78)
    rings = Image.new("L", (S, S), 0)
    d = ImageDraw.Draw(rings)
    for rr, wd in ((0.95, 7), (0.80, 4), (0.56, 4), (0.44, 3)):
        r = S / 2 * rr
        d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=255, width=wd)
    for k in range(2):
        pts = [(cx + math.cos(math.radians(k * 45 + i * 90)) * S * 0.40, cy + math.sin(math.radians(k * 45 + i * 90)) * S * 0.40)
               for i in range(4)]
        d.polygon(pts, outline=255, width=3)
    c = add_glow(c, glow(rings, 8, (60, 200, 255), 1.3))
    c = Image.alpha_composite(c, solid((S, S), CYAN, arr(rings)))
    glyphs = []
    for i in range(20):
        a = math.radians(i * 18)
        glyphs.append((cx + math.cos(a) * S * 0.44, cy + math.sin(a) * S * 0.44, i * 3 + 1, math.degrees(a) + 90))
    for i in range(10):
        a = math.radians(i * 36 + 9)
        glyphs.append((cx + math.cos(a) * S * 0.25, cy + math.sin(a) * S * 0.25, i * 7 + 4, math.degrees(a) + 90))
    c = glowing_runes(c, glyphs, 26, 4, CYAN, CYAN_BRIGHT, groove=False, glow_radius=5)
    return c.resize((256, 256), Image.BOX)


def build_crest():
    """64x64 crest: a dark shield with violet wings and a glowing eye, above summon name plates."""
    S = 256
    c = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    cx = S / 2
    wings = Image.new("L", (S, S), 0)
    d = ImageDraw.Draw(wings)
    for side in (-1, 1):
        for i in range(4):
            y = 70 + i * 22
            d.polygon([(cx + side * 40, y), (cx + side * (120 - i * 14), y - 30 + i * 6), (cx + side * (100 - i * 16), y + 16),
                       (cx + side * 40, y + 20)], fill=255)
    c = add_glow(c, glow(wings, 8, VIOLET, 1.0))
    c = Image.alpha_composite(c, solid((S, S), (90, 50, 170), arr(wings)))
    shield = [(cx - 52, 50), (cx + 52, 50), (cx + 48, 140), (cx, 210), (cx - 48, 140)]
    c = metal_shape(c, lambda d: d.polygon(shield, fill=255), seed=3, bevel_width=8)
    inner = [(cx - 40, 62), (cx + 40, 62), (cx + 36, 136), (cx, 192), (cx - 36, 136)]
    im = mask_from(S, S, lambda d: d.polygon(inner, fill=255))
    c = Image.alpha_composite(c, solid((S, S), (16, 10, 28), arr(im)))
    c = glowing_runes(c, [(cx, 122, 10, 0)], 70, 10, VIOLET, VIOLET_BRIGHT, groove=False, glow_radius=10)
    return c.resize((64, 64), Image.BOX)


def main():
    os.makedirs(GUI_DIR, exist_ok=True)
    os.makedirs(ENTITY_DIR, exist_ok=True)
    build_grimoire().save(os.path.join(GUI_DIR, "grimoire_bg.png"), optimize=True)
    build_extraction().save(os.path.join(GUI_DIR, "extraction_bg.png"), optimize=True)
    build_magic_circle().save(os.path.join(GUI_DIR, "magic_circle.png"), optimize=True)
    build_sprites()
    write_sprites()
    build_aura_circle().save(os.path.join(ENTITY_DIR, "aura_circle.png"), optimize=True)
    build_crest().save(os.path.join(ENTITY_DIR, "crest.png"), optimize=True)
    print("wrote", len(SPRITES), "sprites")


if __name__ == "__main__":
    main()
