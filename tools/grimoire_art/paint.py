"""Shared painting helpers for the grimoire textures (graphite sketch + watercolor, Abyss lore style)."""
import math
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

PARCHMENT = (240, 223, 200)
GRAPHITE = (62, 56, 50)


def rng(seed):
    return random.Random(seed)


def noise(size, scale, seed):
    """Low-frequency value noise in [0,1], shape (size,size)."""
    r = np.random.default_rng(seed)
    small = max(2, size // scale)
    arr = (r.random((small, small)) * 255).astype(np.uint8)
    return np.asarray(Image.fromarray(arr).resize((size, size), Image.BICUBIC), dtype=np.float32) / 255.0


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def blur_arr(arr, r):
    """Separable gaussian blur on a float array (numpy only)."""
    if r <= 0:
        return arr
    rad = max(1, int(math.ceil(r * 3)))
    x = np.arange(-rad, rad + 1, dtype=np.float32)
    k = np.exp(-(x * x) / (2 * r * r))
    k /= k.sum()
    pad = np.pad(arr.astype(np.float32), rad, mode='edge')
    tmp = np.zeros_like(pad)
    for i, w in enumerate(k):
        tmp += w * np.roll(pad, i - rad, axis=1)
    out = np.zeros_like(pad)
    for i, w in enumerate(k):
        out += w * np.roll(tmp, i - rad, axis=0)
    return out[rad:-rad, rad:-rad]


class Canvas:
    """Graphite drawing. Drawing ops feed three fields that finish() turns into a pencil rendering:
    T = shading tone (0 paper .. 1 dark), L = erased highlights, C = explicit line work."""

    def __init__(self, size=512, seed=0, bg=PARCHMENT):
        self.S = size
        self.seed = seed
        self.r = rng(seed)
        self.bg = bg
        self.T = np.zeros((size, size), np.float32)
        self.L = np.zeros((size, size), np.float32)
        self.C = np.zeros((size, size), np.float32)

    # ------------------------------------------------------------------ masks
    def mask(self):
        return Image.new('L', (self.S, self.S), 0)

    def draw(self, m):
        return ImageDraw.Draw(m)

    @staticmethod
    def _arr(m):
        return np.asarray(m, np.float32) / 255.0

    def comp(self, m, color, alpha=1.0, mode='normal'):
        a = self._arr(m) * alpha
        lum = (0.299 * color[0] + 0.587 * color[1] + 0.114 * color[2]) / 255.0
        dark = min(1.0, (1.0 - lum) * 1.15)
        if mode == 'normal':
            self.T = self.T * (1 - a) + dark * a
            self.L = self.L * (1 - a)
        elif mode == 'multiply':
            self.T = 1 - (1 - self.T) * (1 - a * dark)
        else:  # screen / add -> light: erase graphite, leave bare paper
            lt = a * lum
            self.L = 1 - (1 - self.L) * (1 - lt)
            self.T = self.T * (1 - lt * 0.85)

    def glow(self, m, color, radius, strength=1.0, mode='screen'):
        if mode == 'screen':
            # light is drawn by shading around it and leaving the paper bare inside
            halo = m.filter(ImageFilter.GaussianBlur(radius * 1.9 + 3))
            self.comp(halo, (70, 70, 70), 0.5 * strength, 'multiply')
        self.comp(m.filter(ImageFilter.GaussianBlur(radius)), color, strength, mode)

    def wash(self, m, color, alpha=0.8, blur=3, mode='multiply', grain=True):
        soft = m.filter(ImageFilter.GaussianBlur(blur))
        a = self._arr(soft)
        if grain:
            a = a * (noise(self.S, 10, self.r.randint(0, 99999)) * 0.5 + 0.6)
        edge = self._arr(m.filter(ImageFilter.FIND_EDGES).filter(ImageFilter.GaussianBlur(2)))
        a = np.clip(a + edge * 0.3, 0, 1)
        self.comp(Image.fromarray((a * 255).astype(np.uint8)), color, alpha, mode)

    def solid(self, m, tone=0.35, relief=9, contrast=0.75, outline=0.75, alpha=1.0, light=(-0.55, -0.65, 0.52)):
        """Opaque object with volume: the silhouette is inflated into a height field and lit from the
        upper left, so the hatching follows a real light/shadow gradient. Adds a pressure contour."""
        a = self._arr(m.filter(ImageFilter.GaussianBlur(0.8)))
        h = blur_arr(a, relief) * a
        gy, gx = np.gradient(h)
        k = relief * 2.4
        nx, ny = -gx * k, -gy * k
        norm = np.sqrt(nx * nx + ny * ny + 1.0)
        lx, ly, lz = light
        ln = math.sqrt(lx * lx + ly * ly + lz * lz)
        lam = (nx * lx + ny * ly + lz) / (norm * ln)
        shade = np.clip(1.0 - lam, 0, 1)
        t = np.clip(tone + (shade - 0.45) * contrast, 0, 1)
        aa = a * alpha
        self.T = self.T * (1 - aa) + t * aa
        self.L = self.L * (1 - aa) + np.clip(lam - 0.92, 0, 1) * 4.0 * aa * 0.6
        if outline > 0:
            self.contour(m, outline)

    def contour(self, m, strength=0.7):
        """Hand-drawn outline of a mask: two offset passes, heavier on the shadow side (lower right)."""
        e = self._arr(m.filter(ImageFilter.FIND_EDGES))
        e = np.clip(blur_arr(e, 0.7) * 2.2, 0, 1)
        sh = np.roll(np.roll(e, 1, axis=0), 1, axis=1)
        jitter = noise(self.S, 5, self.r.randint(0, 99999))
        line = np.clip(np.maximum(e * (0.55 + 0.45 * jitter), sh * 0.8), 0, 1)
        self._lines(line, strength)

    def light_shape(self, m, halo=0.5, halo_r=14, core=1.0, outline=0.45):
        """Glowing thing in pencil: bare paper inside, graphite pushed around it, faint outline."""
        halo_m = m.filter(ImageFilter.GaussianBlur(halo_r))
        a = self._arr(halo_m)
        inside = self._arr(m.filter(ImageFilter.GaussianBlur(1.5)))
        self.T = 1 - (1 - self.T) * (1 - np.clip(a * (1 - inside) * halo * 1.6, 0, 1))
        self.L = 1 - (1 - self.L) * (1 - inside * core)
        self.T = self.T * (1 - inside * 0.9)
        if outline > 0:
            self.contour(m, outline)

    # --------------------------------------------------------------- graphite
    def _lines(self, arr, alpha):
        self.C = 1 - (1 - self.C) * (1 - np.clip(arr * alpha, 0, 1))

    def sketch_poly(self, pts, closed=True, width=3, passes=3, jitter=3.0, alpha=0.55, color=GRAPHITE):
        m = self.mask()
        d = self.draw(m)
        for _ in range(passes):
            jp = [(x + self.r.uniform(-jitter, jitter), y + self.r.uniform(-jitter, jitter)) for x, y in pts]
            if closed:
                jp = jp + [jp[0]]
            n = len(jp) - 1
            base = self.r.uniform(0.55, 1.0)
            w = max(1, int(round(width * self.r.uniform(0.55, 0.9))))
            for i in range(n):
                press = base * (0.55 + 0.45 * math.sin(math.pi * (i + 0.5) / n)) if not closed else base * self.r.uniform(0.7, 1.0)
                d.line([jp[i], jp[i + 1]], fill=int(255 * press), width=w)
        self._lines(self._arr(m.filter(ImageFilter.GaussianBlur(0.6))), alpha * 1.25)

    def sketch_line(self, p0, p1, **kw):
        self.sketch_poly([p0, p1], closed=False, **kw)

    def sketch_ellipse(self, cx, cy, rx, ry, segs=64, **kw):
        pts = [(cx + rx * math.cos(t), cy + ry * math.sin(t)) for t in np.linspace(0, 2 * math.pi, segs, endpoint=False)]
        self.sketch_poly(pts, closed=True, **kw)

    def hatch(self, region_mask, angle=-45, spacing=9, length=(18, 40), alpha=0.28, width=2, density=1.0):
        m = self.mask()
        d = self.draw(m)
        ang = math.radians(angle)
        dx, dy = math.cos(ang), math.sin(ang)
        count = int((self.S / spacing) ** 2 * 0.35 * density)
        for _ in range(count):
            x, y = self.r.uniform(0, self.S), self.r.uniform(0, self.S)
            ln = self.r.uniform(*length)
            d.line([(x, y), (x + dx * ln, y + dy * ln)], fill=int(255 * self.r.uniform(0.4, 1.0)), width=max(1, width - 1))
        reg = self._arr(region_mask)
        self._lines(self._arr(m.filter(ImageFilter.GaussianBlur(0.5))) * reg, alpha * 1.2)

    def background_sketch(self, alpha=0.18):
        """Loose construction strokes and a soft vignette of graphite dust behind the subject."""
        full = Image.new('L', (self.S, self.S), 255)
        self.hatch(full, angle=self.r.choice([-50, -40, 40]), spacing=16, alpha=alpha * 0.7, density=0.45)
        yy, xx = np.mgrid[0:self.S, 0:self.S].astype(np.float32)
        r = np.hypot(xx - self.S / 2, yy - self.S / 2) / (self.S / 2)
        self.T = 1 - (1 - self.T) * (1 - np.clip(0.2 * (1 - r) * noise(self.S, 12, self.seed + 5), 0, 1))

    # ---------------------------------------------------------------- output
    def _stroke_layer(self, angle, spacing, seed, length=(28, 90)):
        rnd = rng(seed)
        m = Image.new('L', (self.S, self.S), 0)
        d = ImageDraw.Draw(m)
        base = math.radians(angle)
        count = int((self.S / spacing) * (self.S / 40) * 1.7)
        for _ in range(count):
            a = base + math.radians(rnd.uniform(-4, 4))
            dx, dy = math.cos(a), math.sin(a)
            x, y = rnd.uniform(-40, self.S + 40), rnd.uniform(-40, self.S + 40)
            ln = rnd.uniform(*length)
            steps = 4
            for k in range(steps):
                t0, t1 = k / steps, (k + 1) / steps
                press = 0.5 + 0.5 * math.sin(math.pi * (t0 + t1) / 2)
                d.line([(x + dx * ln * t0, y + dy * ln * t0), (x + dx * ln * t1, y + dy * ln * t1)],
                       fill=int(255 * press * rnd.uniform(0.55, 1.0)), width=1 if rnd.random() < 0.7 else 2)
        return self._arr(m.filter(ImageFilter.GaussianBlur(0.45)))

    def render(self):
        S = self.S
        T = np.clip(blur_arr(self.T, 1.4), 0, 1)
        L = np.clip(blur_arr(self.L, 1.0), 0, 1)
        D = 0.3 * np.clip(blur_arr(self.T, 3.5), 0, 1)                       # graphite dust / smudge
        for k, (ang, thr, sp) in enumerate([(48, 0.10, 7), (-42, 0.30, 7), (8, 0.50, 6), (82, 0.68, 6)]):
            w = smoothstep(thr, thr + 0.2, T)
            layer = self._stroke_layer(ang, sp, self.seed * 7 + k)
            D = 1 - (1 - D) * (1 - layer * w * 0.8)
        V = blur_arr(T - 0.8 * L, 1.2)
        gy, gx = np.gradient(V)
        edge = np.clip(np.hypot(gx, gy) * 9.0, 0, 1)
        D = 1 - (1 - D) * (1 - edge * 0.55)
        D = 1 - (1 - D) * (1 - self.C)
        tooth = np.random.default_rng(self.seed + 3).random((S, S)).astype(np.float32)
        tooth = blur_arr(tooth, 0.7)
        tooth = (tooth - tooth.min()) / (tooth.max() - tooth.min() + 1e-6)
        D = D * (0.62 + 0.6 * tooth)
        D = np.clip(D * (1 - 0.92 * L), 0, 1)
        D = 1 - (1 - D) ** 1.45
        paper = np.ones((S, S, 3), np.float32) * (np.array(self.bg, np.float32) / 255.0)
        n = noise(S, 24, self.seed) * 0.6 + noise(S, 6, self.seed + 1) * 0.4
        paper *= (0.94 + 0.08 * n)[..., None]
        paper = paper + (1 - paper) * (L * 0.22)[..., None]
        g = np.array((74, 64, 57), np.float32) / 255.0
        return paper * (1 - D[..., None] * (1 - g))

    def finish(self, out_size, edge_fade=10, path=None):
        rgb = self.render()
        img = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8), 'RGB').convert('RGBA')
        yy, xx = np.mgrid[0:self.S, 0:self.S].astype(np.float32)
        # soft, irregular vignette so the drawing sits loose on the page (no hard rectangle)
        cx = cy = self.S / 2
        r = np.maximum(np.abs(xx - cx), np.abs(yy - cy)) / (self.S / 2)
        rr = np.hypot(xx - cx, yy - cy) / (self.S / 2)
        shape = 0.55 * r + 0.45 * rr
        n = noise(self.S, 14, self.seed + 77)
        a = np.clip((1.0 - shape + (n - 0.5) * 0.18) / 0.16, 0, 1)
        img.putalpha(Image.fromarray((a * 255).astype(np.uint8)))
        img = img.resize((out_size, out_size), Image.LANCZOS)
        if path:
            img.save(path)
        return img


# ------------------------------------------------------------------- shapes
def star(cx, cy, r_out, r_in, n, rot=-math.pi / 2):
    pts = []
    for i in range(n * 2):
        r = r_out if i % 2 == 0 else r_in
        t = rot + i * math.pi / n
        pts.append((cx + r * math.cos(t), cy + r * math.sin(t)))
    return pts


def circle_box(cx, cy, r):
    return [cx - r, cy - r, cx + r, cy + r]


def bolt_path(p0, p1, rnd, depth=5, disp=0.25):
    pts = [p0, p1]
    for _ in range(depth):
        new = [pts[0]]
        for a, b in zip(pts, pts[1:]):
            mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
            dx, dy = b[0] - a[0], b[1] - a[1]
            ln = math.hypot(dx, dy)
            nx, ny = -dy / (ln + 1e-6), dx / (ln + 1e-6)
            off = rnd.uniform(-1, 1) * ln * disp
            new += [(mx + nx * off, my + ny * off), b]
        pts = new
        disp *= 0.62
    return pts


def flame_shape(cx, base_y, w, h, rnd, lean=0.0, seg=28):
    """Teardrop flame polygon, tip pointing up."""
    pts = []
    for i in range(seg + 1):
        t = i / seg  # 0..1 around: left side up then right side down
        ang = math.pi * t
        # profile: wide at bottom, sharp tip at top
        y = base_y - h * (1 - math.cos(ang * 0.0 + 0) * 0) * 0
        pts = pts
    left, right = [], []
    for i in range(seg + 1):
        u = i / seg  # 0 bottom .. 1 top
        width = w * (math.sin(math.pi * min(1, u * 1.15 + 0.08)) ** 0.8) * (1 - u) ** 0.35
        wob = rnd.uniform(-0.12, 0.12) * w
        y = base_y - u * h
        x = cx + lean * h * u * u
        left.append((x - width + wob, y))
        right.append((x + width + wob, y))
    return left + right[::-1]


def spiral(cx, cy, r0, r1, turns, seg=160, rot=0.0, squash=1.0):
    pts = []
    for i in range(seg):
        t = i / (seg - 1)
        r = r0 + (r1 - r0) * t
        a = rot + t * turns * 2 * math.pi
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a) * squash))
    return pts


def heart(cx, cy, s, seg=80):
    pts = []
    for i in range(seg):
        t = i / seg * 2 * math.pi
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((cx + x * s, cy - y * s))
    return pts


def shard(cx, cy, length, width, angle, rnd, facets=0.25):
    ca, sa = math.cos(angle), math.sin(angle)
    loc = [(length, 0), (length * 0.35, width * (0.5 + rnd.uniform(-facets, facets))), (-length * 0.6, width * 0.35),
           (-length * 0.75, 0), (-length * 0.6, -width * 0.35), (length * 0.35, -width * (0.5 + rnd.uniform(-facets, facets)))]
    return [(cx + x * ca - y * sa, cy + x * sa + y * ca) for x, y in loc]


def rot_pts(pts, cx, cy, ang):
    ca, sa = math.cos(ang), math.sin(ang)
    return [(cx + (x - cx) * ca - (y - cy) * sa, cy + (x - cx) * sa + (y - cy) * ca) for x, y in pts]


def cloud(d, cx, cy, w, h, rnd, fill=255, puffs=9):
    puffs = max(puffs, 14)
    for i in range(puffs):
        t = i / (puffs - 1)
        px = cx - w / 2 + t * w + rnd.uniform(-w * 0.04, w * 0.04)
        bulge = math.sin(t * math.pi)
        py = cy + rnd.uniform(-h * 0.25, h * 0.1) - bulge * h * 0.15
        pr = h * (0.28 + 0.3 * bulge) * rnd.uniform(0.8, 1.15)
        d.ellipse(circle_box(px, py, pr), fill=fill)
    for i in range(puffs // 2):
        px = cx + rnd.uniform(-w * 0.35, w * 0.35)
        d.ellipse(circle_box(px, cy - h * 0.25, h * rnd.uniform(0.3, 0.45)), fill=fill)


RUNE_STROKES = [
    [((0, 0), (0, 1)), ((0, 0.2), (0.6, 0)), ((0, 0.45), (0.6, 0.25))],          # F
    [((0, 0), (0, 1)), ((0, 0), (0.6, 0.3)), ((0.6, 0.3), (0.6, 1))],            # U
    [((0, 0), (0, 1)), ((0, 0.25), (0.5, 0.5)), ((0.5, 0.5), (0, 0.75))],        # TH
    [((0, 0), (0, 1)), ((0, 0), (0.6, 0.25)), ((0, 0.3), (0.6, 0.55))],          # A
    [((0, 0), (0, 1)), ((0, 0), (0.5, 0.25)), ((0.5, 0.25), (0, 0.5)), ((0, 0.5), (0.55, 1))],  # R
    [((0.6, 0), (0, 0.5)), ((0, 0.5), (0.6, 1))],                                 # K
    [((0, 0), (0.6, 1)), ((0.6, 0), (0, 1))],                                     # G
    [((0, 0), (0, 1)), ((0.6, 0), (0.6, 1)), ((0, 0.3), (0.6, 0.6))],            # H
    [((0.3, 0), (0.3, 1)), ((0, 0.3), (0.6, 0.6))],                               # N
    [((0.3, 0), (0.3, 1))],                                                       # I
    [((0.3, 0), (0.3, 1)), ((0.3, 0.3), (0, 0)), ((0.3, 0.3), (0.6, 0))],        # Z
    [((0, 0), (0.6, 0.5)), ((0.6, 0.5), (0, 1)), ((0.6, 0), (0, 0.5)), ((0, 0.5), (0.6, 1))],  # D-ish
    [((0, 1), (0.3, 0)), ((0.3, 0), (0.6, 1)), ((0.15, 0.5), (0.45, 0.5))],      # T-ish
    [((0, 0), (0, 1)), ((0, 0), (0.5, 0.2)), ((0.5, 0.2), (0, 0.4)), ((0, 0.4), (0.5, 0.6)), ((0.5, 0.6), (0, 0.8))],  # B
]


def rune_glyph(d, x, y, h, idx, fill=255, width=2):
    for (a, b) in RUNE_STROKES[idx % len(RUNE_STROKES)]:
        d.line([(x + a[0] * h, y + a[1] * h), (x + b[0] * h, y + b[1] * h)], fill=fill, width=width)


def figure(c, cx, base_y, h, alpha=0.6, tone=(150, 140, 125), lean=0.0):
    """Blocky Minecraft-like figure in graphite."""
    m = c.mask()
    d = c.draw(m)
    u = h / 8.0
    head = [cx - u, base_y - 8 * u, cx + u, base_y - 6 * u]
    body = [cx - u, base_y - 6 * u, cx + u, base_y - 3 * u]
    d.rectangle(head, fill=255)
    d.rectangle(body, fill=255)
    d.rectangle([cx - 2 * u, base_y - 6 * u, cx - u, base_y - 3 * u], fill=255)
    d.rectangle([cx + u, base_y - 6 * u, cx + 2 * u, base_y - 3 * u], fill=255)
    d.rectangle([cx - u, base_y - 3 * u, cx, base_y], fill=255)
    d.rectangle([cx, base_y - 3 * u, cx + u, base_y], fill=255)
    c.wash(m, tone, alpha, blur=1, mode='multiply')
    c.hatch(m, angle=60, spacing=6, alpha=0.35, length=(6, 14))
    for box in (head, body):
        x0, y0, x1, y1 = box
        c.sketch_poly([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], width=2, passes=2, jitter=1.5, alpha=0.5)
    return m


def ground(c, y, alpha=0.3):
    m = c.mask()
    c.draw(m).rectangle([0, y, c.S, c.S], fill=255)
    c.hatch(m, angle=-15, spacing=8, alpha=alpha, length=(20, 60))
    c.sketch_line((0, y), (c.S, y + c.r.uniform(-6, 6)), width=3, passes=3, alpha=0.4)
    return m


def magic_circle(c, cx, cy, rx, ry, color, alpha=0.8, glyphs=12, glow=True):
    m = c.mask()
    d = c.draw(m)
    d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], outline=255, width=4)
    d.ellipse([cx - rx * 0.82, cy - ry * 0.82, cx + rx * 0.82, cy + ry * 0.82], outline=255, width=3)
    poly = [(cx + rx * 0.82 * math.cos(t), cy + ry * 0.82 * math.sin(t)) for t in np.linspace(-math.pi / 2, 1.5 * math.pi, 7)]
    d.line(poly[::1] + [poly[0]], fill=200, width=2)
    pts = poly[:-1]
    for i in range(len(pts)):
        d.line([pts[i], pts[(i + 2) % len(pts)]], fill=170, width=2)
    for i in range(glyphs):
        t = i / glyphs * 2 * math.pi
        gx, gy = cx + rx * 0.91 * math.cos(t), cy + ry * 0.91 * math.sin(t)
        rune_glyph(d, gx - 5, gy - 6, 12 * (ry / rx) ** 0.3, i, fill=255, width=2)
    if glow:
        c.glow(m, color, 10, 0.9)
    c.comp(m, color, alpha, 'screen')
    c.comp(m.filter(ImageFilter.GaussianBlur(0.6)), GRAPHITE, 0.25, 'multiply')
    return m


def orb(c, cx, cy, r, color, core=(255, 250, 235), glow_r=None, strength=1.0):
    m = c.mask()
    c.draw(m).ellipse(circle_box(cx, cy, r), fill=255)
    c.glow(m, color, glow_r or r * 0.9, 0.95 * strength)
    c.comp(m.filter(ImageFilter.GaussianBlur(r * 0.25)), color, 0.95 * strength, 'screen')
    cm = c.mask()
    c.draw(cm).ellipse(circle_box(cx - r * 0.15, cy - r * 0.15, r * 0.5), fill=255)
    c.comp(cm.filter(ImageFilter.GaussianBlur(r * 0.3)), core, 0.95 * strength, 'screen')
    return m


def rays(c, cx, cy, r0, r1, n, color, width=6, alpha=0.7, rot=0.0, jitter=0.0):
    m = c.mask()
    d = c.draw(m)
    for i in range(n):
        t = rot + i / n * 2 * math.pi + c.r.uniform(-jitter, jitter)
        rr = r1 * c.r.uniform(0.75, 1.0)
        d.line([(cx + r0 * math.cos(t), cy + r0 * math.sin(t)), (cx + rr * math.cos(t), cy + rr * math.sin(t))], fill=255, width=width)
    c.glow(m, color, 6, alpha)
    c.comp(m.filter(ImageFilter.GaussianBlur(1.5)), color, alpha, 'screen')
    return m


def motes(c, n, region, color, rmin=2, rmax=6, alpha=0.9):
    x0, y0, x1, y1 = region
    m = c.mask()
    d = c.draw(m)
    for _ in range(n):
        x, y = c.r.uniform(x0, x1), c.r.uniform(y0, y1)
        r = c.r.uniform(rmin, rmax)
        d.ellipse(circle_box(x, y, r), fill=255)
    c.glow(m, color, 4, alpha)
    c.comp(m, (255, 255, 240), alpha * 0.8, 'screen')


def lightning(c, p0, p1, color, width=7, branches=3, alpha=1.0, seed_shift=0):
    rnd = rng(c.seed * 31 + seed_shift)
    m = c.mask()
    d = c.draw(m)
    main = bolt_path(p0, p1, rnd)
    d.line(main, fill=255, width=width, joint='curve')
    for _ in range(branches):
        i = rnd.randint(len(main) // 5, len(main) * 3 // 4)
        a = main[i]
        ang = math.atan2(p1[1] - p0[1], p1[0] - p0[0]) + rnd.uniform(-0.9, 0.9)
        ln = math.hypot(p1[0] - p0[0], p1[1] - p0[1]) * rnd.uniform(0.15, 0.35)
        b = (a[0] + math.cos(ang) * ln, a[1] + math.sin(ang) * ln)
        d.line(bolt_path(a, b, rnd, depth=4), fill=200, width=max(2, width // 2), joint='curve')
    c.glow(m, color, 14, 0.9 * alpha)
    c.glow(m, color, 5, 0.9 * alpha)
    c.comp(m, (250, 252, 255), alpha, 'screen')
    return m


def fire(c, cx, base_y, w, h, lean=0.0, alpha=1.0, layers=3):
    rnd = rng(c.seed * 13 + int(cx) + int(base_y))
    cols = [(220, 70, 20), (255, 140, 30), (255, 220, 120)]
    for i, col in enumerate(cols[:layers]):
        s = 1.0 - i * 0.28
        m = c.mask()
        c.draw(m).polygon(flame_shape(cx, base_y, w * s, h * (1 - i * 0.2), rnd, lean), fill=255)
        if i == 0:
            c.glow(m, (255, 120, 30), w * 0.5, 0.6 * alpha)
        c.comp(m.filter(ImageFilter.GaussianBlur(2 + i)), col, 0.92 * alpha, 'normal' if i == 0 else 'screen')
    edge = c.mask()
    c.draw(edge).line(flame_shape(cx, base_y, w, h, rnd, lean), fill=255, width=2)
    c.comp(edge.filter(ImageFilter.GaussianBlur(0.8)), (120, 40, 10), 0.35 * alpha, 'multiply')


def snowflake(c, cx, cy, r, color, width=5, alpha=0.9, rot=0.0):
    m = c.mask()
    d = c.draw(m)
    for i in range(6):
        t = rot + i * math.pi / 3
        ex, ey = cx + r * math.cos(t), cy + r * math.sin(t)
        d.line([(cx, cy), (ex, ey)], fill=255, width=width)
        for f in (0.45, 0.72):
            bx, by = cx + r * f * math.cos(t), cy + r * f * math.sin(t)
            for s in (-1, 1):
                ta = t + s * 0.7
                d.line([(bx, by), (bx + r * 0.25 * math.cos(ta), by + r * 0.25 * math.sin(ta))], fill=255, width=max(2, width - 2))
    c.glow(m, color, 6, alpha * 0.8)
    c.comp(m, color, alpha, 'screen')
    c.comp(m.filter(ImageFilter.GaussianBlur(0.5)), (40, 70, 110), 0.25, 'multiply')
    return m


def skull(c, cx, cy, s, color, alpha=0.85):
    m = c.mask()
    d = c.draw(m)
    d.ellipse([cx - s, cy - s, cx + s, cy + s * 0.8], fill=255)
    d.rectangle([cx - s * 0.6, cy + s * 0.4, cx + s * 0.6, cy + s * 1.05], fill=255)
    holes = c.mask()
    hd = c.draw(holes)
    hd.ellipse([cx - s * 0.62, cy - s * 0.15, cx - s * 0.15, cy + s * 0.38], fill=255)
    hd.ellipse([cx + s * 0.15, cy - s * 0.15, cx + s * 0.62, cy + s * 0.38], fill=255)
    hd.polygon([(cx, cy + s * 0.42), (cx - s * 0.12, cy + s * 0.65), (cx + s * 0.12, cy + s * 0.65)], fill=255)
    for i in range(-2, 3):
        hd.line([(cx + i * s * 0.2, cy + s * 0.75), (cx + i * s * 0.2, cy + s * 1.05)], fill=255, width=2)
    c.glow(m, color, s * 0.5, alpha * 0.8)
    c.comp(m.filter(ImageFilter.GaussianBlur(1.2)), color, alpha, 'screen')
    c.comp(holes.filter(ImageFilter.GaussianBlur(1)), (25, 10, 35), 0.85, 'normal')
    c.sketch_ellipse(cx, cy - s * 0.1, s, s * 0.9, width=2, passes=2, alpha=0.4)
    return m
