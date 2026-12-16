"""One graphite illustration per Prayer spell (40), drawn at 512px and saved at 256px.

Monochrome pencil on parchment, like the Abyss Chronicles pages: forms are shaded with volume,
light is left as bare paper, and graphite is pushed around glowing things.
"""
import math
import os
import sys

from PIL import ImageFilter

from paint import Canvas, bolt_path, circle_box, heart, rng, rune_glyph, shard, spiral, star


# ------------------------------------------------------------------ helpers
def poly_mask(c, pts):
    m = c.mask(); c.draw(m).polygon(pts, fill=255); return m


def ellipse_mask(c, box):
    m = c.mask(); c.draw(m).ellipse(box, fill=255); return m


def line_mask(c, pts, width):
    m = c.mask(); c.draw(m).line(pts, fill=255, width=int(width), joint='curve'); return m


def strokes(c, pts_list, width=2, alpha=0.6):
    for pts in pts_list:
        c.sketch_poly(pts, closed=False, width=width, passes=2, jitter=1.2, alpha=alpha)


def tongue(base, angle, length, width, rnd, wiggle=0.35, curl=0.0, seg=40):
    """Flame tongue polygon: a ribbon along an S-shaped path whose two edges ripple independently,
    so the outline breaks into small licks like a pencil-drawn flame (not a smooth horn)."""
    bx, by = base
    phase = rnd.uniform(0, 6.28)
    p1, p2 = rnd.uniform(0, 6.28), rnd.uniform(0, 6.28)
    f1, f2 = rnd.uniform(11, 16), rnd.uniform(11, 16)
    left, right = [], []
    px, py = bx, by
    a = angle
    step = length / seg
    for i in range(seg + 1):
        t = i / seg
        a = angle + curl * t * t + math.sin(t * 5.0 + phase) * wiggle * 1.3 * t
        if i:
            px += math.cos(a) * step
            py += math.sin(a) * step
        w = width * (1 - t) ** 0.8 * (0.75 + 0.25 * math.sin(math.pi * min(1.0, t * 1.3 + 0.3)))
        r1 = 1 + 0.38 * t * max(0.0, math.sin(t * f1 + p1)) ** 2
        r2 = 1 + 0.38 * t * max(0.0, math.sin(t * f2 + p2)) ** 2
        nx, ny = -math.sin(a), math.cos(a)
        left.append((px + nx * w * r1, py + ny * w * r1))
        right.append((px - nx * w * r2, py - ny * w * r2))
    return left + right[::-1]


def fire_mass(c, tongues, core=None, rnd=None, licks=True):
    """A body of fire: the tongues are merged into one silhouette, shaded as one form, outlined once,
    then lighter inner tongues and a bare-paper core are drawn inside (the way fire is drawn in pencil)."""
    m = c.mask(); d = c.draw(m)
    for t in tongues:
        d.polygon(t, fill=255)
    if core:
        d.ellipse(circle_box(*core), fill=255)
    m = m.filter(ImageFilter.GaussianBlur(1.2)).point(lambda v: 255 if v > 110 else 0)
    c.comp(m.filter(ImageFilter.GaussianBlur(16)), (100, 100, 100), 0.3, 'multiply')
    c.solid(m, tone=0.26, relief=8, contrast=0.6, outline=0.0)
    c.contour(m, 0.9)
    if licks and rnd is not None:
        for t in tongues:
            n = len(t) // 2
            spine = [((t[i][0] + t[-1 - i][0]) / 2, (t[i][1] + t[-1 - i][1]) / 2) for i in range(n)]
            k = int(n * 0.12)
            inner = []
            for i in range(k, n - 2):
                fx = (t[i][0] - spine[i][0]) * 0.45
                fy = (t[i][1] - spine[i][1]) * 0.45
                inner.append((spine[i][0] + fx, spine[i][1] + fy))
            for i in range(n - 3, k - 1, -1):
                fx = (t[-1 - i][0] - spine[i][0]) * 0.45
                fy = (t[-1 - i][1] - spine[i][1]) * 0.45
                inner.append((spine[i][0] + fx, spine[i][1] + fy))
            if len(inner) > 4:
                c.light_shape(poly_mask(c, inner), halo=0.0, core=0.7, outline=0.4)
    if core:
        x, y, rr = core
        c.light_shape(ellipse_mask(c, circle_box(x, y, rr * 0.75)), halo=0.25, halo_r=rr * 0.4, core=1.0, outline=0.0)
    return m


def flame(c, base, angle, length, width, rnd, curl=0.0, inner=True):
    fire_mass(c, [tongue(base, angle, length, width, rnd, curl=curl)], rnd=rnd if inner else None, licks=inner)


def fire_patch(c, cx, base_y, w, h, rnd, n=5):
    tongues = []
    for i in range(n):
        x = cx + (i - (n - 1) / 2) * w / max(1, n - 1) * 0.9 + rnd.uniform(-4, 4)
        tongues.append(tongue((x, base_y + w / n * 0.3), -math.pi / 2 + rnd.uniform(-0.3, 0.3), h * rnd.uniform(1.0, 1.4),
                              w / n * 0.8, rnd, wiggle=0.8, curl=rnd.uniform(-0.9, 0.9)))
    tongues.append([(cx - w / 2, base_y), (cx + w / 2, base_y), (cx + w / 2 - 6, base_y + 12), (cx - w / 2 + 6, base_y + 12)])
    fire_mass(c, tongues, rnd=rnd)


def floor(c, horizon, vp=None, tone=0.12):
    """Stone floor in perspective: converging joints and receding courses."""
    S = c.S
    if getattr(c, 'kind', None):
        backdrop(c, c.kind, horizon)
    vx = vp if vp is not None else S / 2
    m = c.mask(); c.draw(m).rectangle([0, horizon, S, S], fill=255)
    c.comp(m.filter(ImageFilter.GaussianBlur(10)), (90, 90, 90), tone, 'multiply')
    lines = []
    for k in range(-9, 10):
        lines.append([(vx + k * 18, horizon), (vx + k * 150, S + 40)])
    y = horizon
    step = 6
    while y < S:
        lines.append([(0, y), (S, y)])
        step *= 1.45
        y += step
    strokes(c, lines, width=2, alpha=0.3)
    c.sketch_line((0, horizon), (S, horizon), width=3, passes=2, alpha=0.55)
    c.hatch(m, angle=-12, spacing=9, alpha=0.16, length=(20, 50))


def box3(c, x, y, w, h, d, tone=0.4, side=1):
    """Flat-shaded block (Minecraft style): front, top and side faces with different tones."""
    dx, dy = d * 0.6 * side, -d * 0.45
    front = [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
    top = [(x, y), (x + w, y), (x + w + dx, y + dy), (x + dx, y + dy)]
    if side > 0:
        sidef = [(x + w, y), (x + w + dx, y + dy), (x + w + dx, y + h + dy), (x + w, y + h)]
    else:
        sidef = [(x, y), (x + dx, y + dy), (x + dx, y + h + dy), (x, y + h)]
    c.solid(poly_mask(c, top), tone=tone * 0.45, relief=1, contrast=0.2, outline=0.75)
    c.solid(poly_mask(c, sidef), tone=min(1, tone + 0.3), relief=1, contrast=0.2, outline=0.75)
    c.solid(poly_mask(c, front), tone=tone, relief=2, contrast=0.35, outline=0.8)


def cloaked(c, x, base, h, tone=0.5, facing=1, hood=True, staff=False):
    """Blocky hooded figure like the Chronicles drawings (square head in a hood, long cloak, arms).
    Returns the hand position."""
    u = h / 10.0
    s = facing
    # legs/cloak hem
    cloak = [(x - 1.7 * u, base - 7.0 * u), (x + 1.7 * u, base - 7.0 * u), (x + 2.3 * u, base),
             (x - 2.3 * u, base)]
    c.solid(poly_mask(c, cloak), tone=tone, relief=u * 0.9, contrast=0.7, outline=0.85)
    strokes(c, [[(x + k * u * 0.75, base - 6.6 * u), (x + k * u * 1.05, base - 0.3 * u)] for k in (-1, 0, 1)], width=2, alpha=0.45)
    # shoulders / mantle
    mantle = [(x - 2.1 * u, base - 6.2 * u), (x - 1.5 * u, base - 7.6 * u), (x + 1.5 * u, base - 7.6 * u),
              (x + 2.1 * u, base - 6.2 * u), (x + 1.6 * u, base - 5.4 * u), (x - 1.6 * u, base - 5.4 * u)]
    c.solid(poly_mask(c, mantle), tone=min(1, tone + 0.08), relief=u * 0.6, contrast=0.6, outline=0.85)
    # hood: block head inside a box hood
    box3(c, x - 1.35 * u, base - 10.2 * u, 2.7 * u, 2.7 * u, 1.4 * u, tone=min(1, tone + 0.05), side=s)
    face = [(x - 0.85 * u, base - 9.5 * u), (x + 0.85 * u, base - 9.5 * u), (x + 0.85 * u, base - 7.8 * u), (x - 0.85 * u, base - 7.8 * u)]
    c.comp(poly_mask(c, face).filter(ImageFilter.GaussianBlur(1)), (40, 40, 40), 0.85, 'normal')
    # arm reaching forward
    arm = [(x + s * 1.3 * u, base - 7.0 * u), (x + s * 2.0 * u, base - 7.2 * u), (x + s * 3.4 * u, base - 5.4 * u),
           (x + s * 3.0 * u, base - 4.7 * u), (x + s * 1.5 * u, base - 5.6 * u)]
    c.solid(poly_mask(c, arm), tone=min(1, tone + 0.1), relief=u * 0.4, contrast=0.6, outline=0.85)
    hand = (x + s * 3.3 * u, base - 5.0 * u)
    c.solid(poly_mask(c, [(hand[0] - 0.45 * u, hand[1] - 0.45 * u), (hand[0] + 0.45 * u, hand[1] - 0.45 * u),
                          (hand[0] + 0.45 * u, hand[1] + 0.45 * u), (hand[0] - 0.45 * u, hand[1] + 0.45 * u)]),
            tone=0.25, relief=1, contrast=0.3, outline=0.8)
    if staff:
        c.solid(line_mask(c, [(x - s * 2.6 * u, base - 9.0 * u), (x - s * 2.6 * u, base)], max(3, u * 0.55)),
                tone=0.55, relief=2, outline=0.7)
    return hand


def backdrop(c, kind, horizon=360):
    """Environment behind the subject so the page reads as a full Chronicles scene."""
    r = c.r
    S = c.S
    if kind == 'wall':
        m = c.mask(); c.draw(m).rectangle([0, 0, S, horizon], fill=255)
        c.comp(m, (150, 150, 150), 0.32, 'multiply')
        y, row = horizon, 0
        lines = []
        while y > 0:
            h = 34
            lines.append([(0, y), (S, y)])
            off = (row % 2) * 30
            for x in range(-off, S, 60):
                lines.append([(x, y), (x, y - h)])
            y -= h; row += 1
        strokes(c, lines, width=2, alpha=0.4)
        c.hatch(m, angle=-48, spacing=8, alpha=0.22, density=0.8)
        for x in (40, S - 40):
            box3(c, x - 26, 40, 52, horizon - 40, 18, tone=0.42, side=1 if x < S / 2 else -1)
            for yy in range(70, horizon, 46):
                c.sketch_line((x - 26, yy), (x + 26, yy), width=2, passes=1, alpha=0.4)
    elif kind == 'cave':
        m = c.mask(); d = c.draw(m)
        pts = [(0, 0), (S, 0), (S, horizon)]
        x = S
        while x > 0:
            x -= r.uniform(30, 60)
            pts.append((x, r.uniform(40, 160) if 80 < x < S - 80 else r.uniform(120, horizon)))
        pts.append((0, horizon))
        d.polygon(pts, fill=255)
        c.solid(m, tone=0.3, relief=18, contrast=0.8, outline=0.6)
        for _ in range(9):
            x0 = r.uniform(0, S); w = r.uniform(20, 40); ln = r.uniform(40, 120)
            c.solid(poly_mask(c, [(x0 - w, 0), (x0 + w, 0), (x0 + r.uniform(-6, 6), ln)]), tone=0.5, relief=6, outline=0.7)
        c.hatch(m, angle=60, spacing=10, alpha=0.14, density=0.5)
    elif kind == 'sky':
        for _ in range(3):
            cloud(c, r.uniform(60, S - 60), r.uniform(40, 140), r.uniform(160, 260), r.uniform(40, 70), r, tone=0.18)
    elif kind == 'graveyard':
        m = c.mask(); c.draw(m).rectangle([0, 0, S, horizon], fill=255)
        c.hatch(m, angle=40, spacing=8, alpha=0.3, density=0.9)
        for k in range(5):
            x = 40 + k * 110 + r.uniform(-20, 20)
            pts = [(x, horizon)]
            for j in range(5):
                pts.append((x + r.uniform(-20, 20), horizon - j * 40 - 30))
            c.sketch_poly(pts, closed=False, width=4, passes=2, alpha=0.6)


def radiance(c, cx, cy, r0, r1, n, rnd, alpha=0.5):
    lines = []
    for i in range(n):
        a = i / n * 2 * math.pi + rnd.uniform(-0.05, 0.05)
        rr = r1 * rnd.uniform(0.7, 1.0)
        lines.append([(cx + r0 * math.cos(a), cy + r0 * math.sin(a)), (cx + rr * math.cos(a), cy + rr * math.sin(a))])
    strokes(c, lines, width=2, alpha=alpha)


def glow_orb(c, cx, cy, r, halo=0.7, ring=True):
    c.light_shape(ellipse_mask(c, circle_box(cx, cy, r)), halo=halo, halo_r=r * 0.9, outline=0.35)
    if ring:
        c.sketch_ellipse(cx, cy, r * 1.15, r * 1.15, width=2, passes=2, jitter=2, alpha=0.35)


def sparks(c, region, n, rnd, size=(2, 5)):
    x0, y0, x1, y1 = region
    for _ in range(n):
        x, y, s = rnd.uniform(x0, x1), rnd.uniform(y0, y1), rnd.uniform(*size)
        c.light_shape(ellipse_mask(c, circle_box(x, y, s)), halo=0.6, halo_r=s * 1.5, outline=0.3)


def swirl_lines(c, cx, cy, r0, r1, n, rnd, squash=1.0, alpha=0.35):
    for k in range(n):
        rot = rnd.uniform(0, 6.28)
        pts = spiral(cx, cy, r0 * rnd.uniform(0.8, 1.2), r1 * rnd.uniform(0.8, 1.1), rnd.uniform(0.25, 0.45), seg=40, rot=rot, squash=squash)
        c.sketch_poly(pts, closed=False, width=2, passes=1, jitter=1.0, alpha=alpha)


def cloud(c, cx, cy, w, h, rnd, tone=0.45):
    m = c.mask(); d = c.draw(m)
    n = 13
    for i in range(n):
        t = i / (n - 1)
        bulge = math.sin(t * math.pi)
        px = cx - w / 2 + t * w + rnd.uniform(-w * 0.03, w * 0.03)
        pr = h * (0.25 + 0.32 * bulge) * rnd.uniform(0.85, 1.15)
        d.ellipse(circle_box(px, cy - bulge * h * 0.2 + rnd.uniform(-6, 6), pr), fill=255)
    for i in range(6):
        d.ellipse(circle_box(cx + rnd.uniform(-w * 0.3, w * 0.3), cy - h * 0.3, h * rnd.uniform(0.3, 0.42)), fill=255)
    c.solid(m, tone=tone, relief=h * 0.35, contrast=0.9, outline=0.7)
    return m


def bolt(c, p0, p1, width, seed, branches=3):
    rnd = rng(seed)
    main = bolt_path(p0, p1, rnd)
    segs = [main]
    for _ in range(branches):
        i = rnd.randint(len(main) // 5, len(main) * 3 // 4)
        a = main[i]
        ang = math.atan2(p1[1] - p0[1], p1[0] - p0[0]) + rnd.uniform(-0.9, 0.9)
        ln = math.hypot(p1[0] - p0[0], p1[1] - p0[1]) * rnd.uniform(0.15, 0.32)
        segs.append(bolt_path(a, (a[0] + math.cos(ang) * ln, a[1] + math.sin(ang) * ln), rnd, depth=4))
    for k, s in enumerate(segs):
        w = width if k == 0 else max(3, width // 2)
        c.light_shape(line_mask(c, s, w), halo=0.75 if k == 0 else 0.45, halo_r=w * 1.6, outline=0.6)


def crystal(c, pts, tone=0.22):
    c.solid(poly_mask(c, pts), tone=tone, relief=6, contrast=0.9, outline=0.85)
    cx = sum(p[0] for p in pts) / len(pts); cy = sum(p[1] for p in pts) / len(pts)
    tip = pts[0]
    for p in pts[2:-1]:
        c.sketch_line(tip, p, width=2, passes=1, alpha=0.4)
    c.light_shape(line_mask(c, [((tip[0] + cx) / 2, (tip[1] + cy) / 2), (cx, cy)], 3), halo=0.0, outline=0.0)


def skull(c, cx, cy, s, tone=0.25):
    m = c.mask(); d = c.draw(m)
    d.ellipse([cx - s, cy - s, cx + s, cy + s * 0.75], fill=255)
    d.rounded_rectangle([cx - s * 0.62, cy + s * 0.35, cx + s * 0.62, cy + s * 1.05], radius=max(1, s * 0.15), fill=255)
    c.solid(m, tone=tone, relief=s * 0.4, contrast=0.8, outline=0.8)
    holes = c.mask(); hd = c.draw(holes)
    hd.ellipse([cx - s * 0.6, cy - s * 0.12, cx - s * 0.14, cy + s * 0.36], fill=255)
    hd.ellipse([cx + s * 0.14, cy - s * 0.12, cx + s * 0.6, cy + s * 0.36], fill=255)
    hd.polygon([(cx, cy + s * 0.42), (cx - s * 0.12, cy + s * 0.64), (cx + s * 0.12, cy + s * 0.64)], fill=255)
    c.comp(holes.filter(ImageFilter.GaussianBlur(1)), (30, 30, 30), 0.95, 'normal')
    strokes(c, [[(cx + i * s * 0.2, cy + s * 0.72), (cx + i * s * 0.2, cy + s * 1.02)] for i in range(-2, 3)], width=2, alpha=0.6)


def magic_circle(c, cx, cy, rx, ry, rnd, glow=0.4, glyphs=14):
    for f, wd in ((1.0, 3), (0.86, 2), (0.6, 2)):
        c.sketch_ellipse(cx, cy, rx * f, ry * f, width=wd, passes=2, jitter=1.2, alpha=0.6)
    pts = [(cx + rx * 0.86 * math.cos(t), cy + ry * 0.86 * math.sin(t)) for t in [i / 6 * 2 * math.pi - math.pi / 2 for i in range(6)]]
    for i in range(6):
        c.sketch_line(pts[i], pts[(i + 2) % 6], width=2, passes=1, jitter=0.8, alpha=0.4)
    m = c.mask(); d = c.draw(m)
    gh = 12 * max(0.5, ry / rx) ** 0.4
    for i in range(glyphs):
        t = i / glyphs * 2 * math.pi
        gx, gy = cx + rx * 0.93 * math.cos(t), cy + ry * 0.93 * math.sin(t)
        rune_glyph(d, gx - 4, gy - gh / 2, gh, i, fill=255, width=2)
    c._lines(c._arr(m.filter(ImageFilter.GaussianBlur(0.5))), 0.7)
    if glow:
        ring = c.mask(); c.draw(ring).ellipse([cx - rx, cy - ry, cx + rx, cy + ry], outline=255, width=6)
        c.light_shape(ring, halo=glow, halo_r=10, outline=0.0)


def sword(c, tip, hilt_y, cx, w, tone=0.2, glow=False):
    blade = [(cx, tip), (cx + w, tip + w * 2.2), (cx + w, hilt_y), (cx - w, hilt_y), (cx - w, tip + w * 2.2)]
    if glow:
        c.light_shape(poly_mask(c, blade), halo=0.8, halo_r=w * 2, outline=0.75)
    else:
        c.solid(poly_mask(c, blade), tone=tone, relief=w * 0.6, contrast=0.9, outline=0.8)
    c.sketch_line((cx, tip + 8), (cx, hilt_y - 4), width=2, passes=1, alpha=0.45)
    guard = [(cx - w * 3.2, hilt_y), (cx + w * 3.2, hilt_y), (cx + w * 3.0, hilt_y + w * 0.9), (cx - w * 3.0, hilt_y + w * 0.9)]
    c.solid(poly_mask(c, guard), tone=0.45, relief=4, outline=0.8)
    grip = [(cx - w * 0.6, hilt_y + w * 0.9), (cx + w * 0.6, hilt_y + w * 0.9), (cx + w * 0.6, hilt_y + w * 4), (cx - w * 0.6, hilt_y + w * 4)]
    c.solid(poly_mask(c, grip), tone=0.6, relief=3, outline=0.8)
    c.solid(ellipse_mask(c, circle_box(cx, hilt_y + w * 4.6, w * 0.9)), tone=0.4, relief=3, outline=0.8)


def tombstone(c, x, base, w, h, tone=0.35):
    pts = [(x - w, base), (x - w, base - h + w), (x - w * 0.7, base - h + w * 0.25), (x, base - h),
           (x + w * 0.7, base - h + w * 0.25), (x + w, base - h + w), (x + w, base)]
    c.solid(poly_mask(c, pts), tone=tone, relief=w * 0.5, contrast=0.8, outline=0.8)
    c.sketch_line((x, base - h * 0.75), (x, base - h * 0.35), width=3, passes=1, alpha=0.5)
    c.sketch_line((x - w * 0.35, base - h * 0.62), (x + w * 0.35, base - h * 0.62), width=3, passes=1, alpha=0.5)


def snowflake_mask(c, cx, cy, rad, wdt, rot=0.0):
    m = c.mask(); d = c.draw(m)
    for i in range(6):
        t = rot + i * math.pi / 3
        d.line([(cx, cy), (cx + rad * math.cos(t), cy + rad * math.sin(t))], fill=255, width=int(wdt))
        for f in (0.5, 0.78):
            bx, by = cx + rad * f * math.cos(t), cy + rad * f * math.sin(t)
            for sgn in (-1, 1):
                ta = t + sgn * 0.7
                d.line([(bx, by), (bx + rad * 0.26 * math.cos(ta), by + rad * 0.26 * math.sin(ta))], fill=255, width=max(2, int(wdt * 0.65)))
    return m


# ------------------------------------------------------------------- DIVINE
def light_orb(c):
    r = c.r
    floor(c, 360)
    hand = cloaked(c, 150, 470, 210, tone=0.45, facing=1)
    glow_orb(c, 300, 200, 58)
    radiance(c, 300, 200, 75, 170, 28, r, alpha=0.45)
    swirl_lines(c, 300, 200, 70, 110, 5, r, alpha=0.3)
    c.sketch_line(hand, (260, 240), width=2, passes=1, alpha=0.3)
    sparks(c, (160, 60, 460, 330), 16, r)


def divine_healing(c):
    r = c.r
    floor(c, 380)
    cloaked(c, 256, 450, 260, tone=0.4, facing=1)
    for k in range(3):
        pts = spiral(256, 360, 80, 120, 1.7, rot=k * 2.1, squash=0.32)
        pts = [(x, y - i * 1.5) for i, (x, y) in enumerate(pts)]
        c.light_shape(line_mask(c, pts, 7), halo=0.45, halo_r=6, outline=0.35)
    for (x, y, s) in [(120, 150, 22), (395, 125, 26), (380, 260, 16), (130, 290, 15)]:
        m = c.mask(); d = c.draw(m)
        d.rectangle([x - s * 0.32, y - s, x + s * 0.32, y + s], fill=255)
        d.rectangle([x - s, y - s * 0.32, x + s, y + s * 0.32], fill=255)
        c.light_shape(m, halo=0.6, halo_r=7, outline=0.6)
    sparks(c, (100, 50, 420, 400), 18, r)


def holy_bolt(c):
    r = c.r
    floor(c, 400)
    tx, ty = 256, 410
    for i in range(7):
        sx = 40 + i * 72
        c.light_shape(poly_mask(c, [(sx - 9, 0), (sx + 9, 0), (tx + 3, ty), (tx - 3, ty)]), halo=0.4, halo_r=7, outline=0.45)
    glow_orb(c, tx, ty, 30)
    radiance(c, tx, ty, 34, 110, 20, r, alpha=0.4)
    for k in range(8):
        a = math.pi + 0.15 + k * (math.pi - 0.3) / 7
        c.sketch_line((tx, ty + 6), (tx + 150 * math.cos(a), ty + 30 * math.sin(a) + 40), width=2, passes=1, alpha=0.45)


def purification(c):
    r = c.r
    floor(c, 390)
    c.light_shape(ellipse_mask(c, [150, 110, 362, 460]), halo=0.5, halo_r=24, core=0.5, outline=0.0)
    cloaked(c, 256, 455, 250, tone=0.35)
    for i in range(30):
        x, y, s = r.uniform(170, 340), r.uniform(330, 450), r.uniform(3, 7)
        c.solid(ellipse_mask(c, circle_box(x, y, s)), tone=0.85, relief=2, outline=0.5)
    sparks(c, (140, 40, 370, 290), 26, r)
    radiance(c, 256, 220, 80, 230, 22, r, alpha=0.3)


def divine_protection(c):
    r = c.r
    radiance(c, 256, 270, 210, 250, 30, r, alpha=0.3)
    shield = [(256, 92), (392, 140), (382, 300), (256, 446), (130, 300), (120, 140)]
    c.solid(poly_mask(c, shield), tone=0.42, relief=22, contrast=0.9, outline=0.9)
    inner = [(256, 124), (360, 162), (352, 290), (256, 410), (160, 290), (152, 162)]
    c.sketch_poly(inner, width=3, passes=2, alpha=0.6)
    for (x, y) in [(256, 104), (380, 146), (372, 296), (256, 432), (140, 296), (132, 146)]:
        c.solid(ellipse_mask(c, circle_box(x, y, 6)), tone=0.25, relief=3, outline=0.7)
    m = c.mask(); d = c.draw(m)
    d.rectangle([241, 150, 271, 380], fill=255); d.rectangle([180, 215, 332, 245], fill=255)
    c.light_shape(m, halo=0.6, halo_r=8, outline=0.8)
    halo = c.mask(); c.draw(halo).ellipse([176, 36, 336, 78], outline=255, width=8)
    c.light_shape(halo, halo=0.5, halo_r=8, outline=0.6)


def sanctuary(c):
    r = c.r
    floor(c, 360)
    dome = c.mask(); c.draw(dome).pieslice([46, 110, 466, 690], 180, 360, fill=255)
    c.light_shape(dome, halo=0.35, halo_r=26, core=0.35, outline=0.0)
    magic_circle(c, 256, 400, 215, 58, r, glow=0.5)
    c.sketch_poly([(256 + 210 * math.cos(t), 400 - 290 * math.sin(t)) for t in [i * math.pi / 40 for i in range(41)]],
                  closed=False, width=3, passes=2, alpha=0.55)
    for x in (180, 256, 332):
        cloaked(c, x, 400, 120, tone=0.4, facing=1 if x < 256 else -1)
    sparks(c, (80, 120, 440, 360), 18, r)


def divine_smite(c):
    r = c.r
    floor(c, 400)
    sword(c, 46, 330, 256, 24, glow=True)
    for k in range(9):
        a = math.pi + 0.12 + k * (math.pi - 0.24) / 8
        c.sketch_line((256, 432), (256 + 230 * math.cos(a), 432 + 30 * math.sin(a) + 50), width=3, passes=2, alpha=0.6)
    c.light_shape(ellipse_mask(c, [176, 410, 336, 450]), halo=0.7, halo_r=18, outline=0.4)
    radiance(c, 256, 430, 30, 200, 18, r, alpha=0.35)
    for i in range(10):
        x, y = r.uniform(120, 390), r.uniform(360, 420)
        c.solid(poly_mask(c, shard(x, y, r.uniform(8, 14), 7, r.uniform(0, 6), r)), tone=0.5, relief=2, outline=0.6)


def radiant_nova(c):
    r = c.r
    floor(c, 400, tone=0.18)
    swirl_lines(c, 256, 256, 150, 240, 8, r, alpha=0.25)
    for i, rad in enumerate((70, 125, 180, 232)):
        ring = c.mask(); c.draw(ring).ellipse(circle_box(256, 256, rad), outline=255, width=10 - i * 2)
        c.light_shape(ring, halo=0.55 - i * 0.08, halo_r=9, outline=0.5)
    c.light_shape(poly_mask(c, star(256, 256, 118, 30, 8)), halo=0.6, halo_r=12, outline=0.7)
    glow_orb(c, 256, 256, 38)


def sacred_healing(c):
    r = c.r
    for side in (-1, 1):
        for k in range(6):
            x0 = 256 + side * (140 + k * 20); y0 = 150 + k * 28
            feather = [(x0, y0), (x0 + side * 85, y0 - 34), (x0 + side * 50, y0 + 12)]
            c.solid(poly_mask(c, feather), tone=0.15, relief=5, contrast=0.6, outline=0.65)
            c.sketch_line((x0, y0), (x0 + side * 75, y0 - 26), width=2, passes=1, alpha=0.4)
    hp = heart(256, 255, 10)
    c.solid(poly_mask(c, hp), tone=0.35, relief=26, contrast=0.85, outline=0.85)
    m = c.mask(); d = c.draw(m)
    d.rectangle([238, 172, 274, 330], fill=255); d.rectangle([178, 232, 334, 268], fill=255)
    c.light_shape(m, halo=0.55, halo_r=8, outline=0.75)
    sparks(c, (80, 60, 440, 440), 16, r)


def celestial_wrath(c):
    r = c.r
    floor(c, 380)
    for i in range(7):
        x = 50 + i * 68 + r.uniform(-12, 12)
        w = r.uniform(10, 17)
        c.light_shape(poly_mask(c, [(x - w * 0.6, 110), (x + w * 0.6, 110), (x + w, 430), (x - w, 430)]), halo=0.45, halo_r=10, outline=0.55)
        c.sketch_ellipse(x, 432, 38, 10, width=2, passes=2, alpha=0.5)
    cloud(c, 256, 70, 540, 100, r, tone=0.55)
    sparks(c, (20, 300, 490, 440), 20, r)


def holy_convergence(c):
    r = c.r
    floor(c, 400)
    cx, cy = 150, 256
    c.light_shape(poly_mask(c, [(cx, 238), (512, 222), (512, 290), (cx, 274)]), halo=0.7, halo_r=16, outline=0.6)
    magic_circle(c, cx, cy, 46, 118, r, glow=0.35, glyphs=10)
    for i in range(6):
        a = i * math.pi / 3 + 0.3
        sx, sy = cx + 44 * math.cos(a), cy + 112 * math.sin(a)
        c.light_shape(line_mask(c, [(sx, sy), (470, 256)], 6), halo=0.3, halo_r=5, outline=0.4)
        glow_orb(c, sx, sy, 12, halo=0.5, ring=False)
    cloaked(c, 70, 470, 190, tone=0.45, facing=1)


def spears_of_light(c):
    r = c.r
    floor(c, 400)
    cx, cy = 256, 280
    c.sketch_ellipse(cx, cy, 178, 178, width=2, passes=2, alpha=0.35)
    for i in range(9):
        a = -math.pi * 0.95 + i * (math.pi * 0.9 / 8)
        bx, by = cx + 172 * math.cos(a), cy + 172 * math.sin(a)
        tip = (bx + 70 * math.cos(a), by + 70 * math.sin(a))
        back = (bx - 85 * math.cos(a), by - 85 * math.sin(a))
        n = (-math.sin(a) * 10, math.cos(a) * 10)
        spear = [tip, (bx + n[0], by + n[1]), back, (bx - n[0], by - n[1])]
        c.light_shape(poly_mask(c, spear), halo=0.55, halo_r=8, outline=0.75)
        c.sketch_line(tip, back, width=1, passes=1, alpha=0.4)
    cloaked(c, cx, 460, 170, tone=0.45)


def astral_alignment(c):
    r = c.r
    m = c.mask(); c.draw(m).rectangle([0, 0, 512, 512], fill=255)
    c.hatch(m, angle=35, spacing=8, alpha=0.25, density=0.8)
    glow_orb(c, 256, 256, 50)
    radiance(c, 256, 256, 58, 130, 24, r, alpha=0.4)
    for i, (rx, ry) in enumerate([(225, 72), (172, 56), (118, 38)]):
        c.sketch_ellipse(256, 256, rx, ry, width=2, passes=2, alpha=0.6)
        t = 0.8 + i * 1.7
        c.solid(ellipse_mask(c, circle_box(256 + rx * math.cos(t), 256 + ry * math.sin(t), 18 - i * 3)), tone=0.5, relief=6, outline=0.8)
    for k in range(4):
        pts = spiral(256, 480, 10, 90, 1.2, rot=k * math.pi / 2, squash=0.25)
        c.light_shape(line_mask(c, [(x, y - j * 2.5) for j, (x, y) in enumerate(pts)], 4), halo=0.3, halo_r=4, outline=0.35)
    sparks(c, (0, 0, 512, 512), 30, r, size=(1.5, 3))


# ------------------------------------------------------------------- UNHOLY
def shadow_bolt(c):
    r = c.r
    floor(c, 420)
    trail = c.mask(); d = c.draw(trail)
    for i in range(16):
        t = i / 15
        d.ellipse(circle_box(70 + t * 230, 400 - t * 180, 14 + t * 34), fill=255)
    c.solid(trail, tone=0.55, relief=14, contrast=0.6, outline=0.4)
    swirl_lines(c, 200, 300, 40, 120, 6, r, alpha=0.35)
    c.solid(ellipse_mask(c, circle_box(330, 205, 82)), tone=0.8, relief=24, contrast=0.6, outline=0.9)
    skull(c, 330, 196, 42, tone=0.12)
    for k in range(10):
        a = r.uniform(0, 6.28)
        c.sketch_poly([(330 + 85 * math.cos(a), 205 + 85 * math.sin(a)), (330 + 120 * math.cos(a + 0.2), 205 + 120 * math.sin(a + 0.2))],
                      closed=False, width=2, passes=1, alpha=0.5)


def life_drain(c):
    r = c.r
    floor(c, 420)
    cloaked(c, 110, 450, 230, tone=0.35, facing=1)
    cloaked(c, 420, 450, 250, tone=0.8, facing=-1)
    pts = [(118 + t * 290, 290 - math.sin(t * math.pi * 3) * 40 - t * 50) for t in [i / 80 for i in range(81)]]
    c.solid(line_mask(c, pts, 16), tone=0.6, relief=5, contrast=0.6, outline=0.7)
    c.light_shape(line_mask(c, pts, 4), halo=0.0, outline=0.0)
    c.solid(poly_mask(c, heart(118, 290, 3.0)), tone=0.75, relief=6, outline=0.85)
    sparks(c, (160, 170, 400, 300), 12, r)


def curse_of_weakness(c):
    r = c.r
    floor(c, 420)
    magic_circle(c, 256, 155, 118, 118, r, glow=0.35, glyphs=12)
    blade = [(206, 404), (214, 210), (226, 176), (240, 210), (246, 330)]
    blade2 = [(262, 300), (276, 118), (290, 88), (302, 118), (300, 300)]
    for b in (blade, blade2):
        c.solid(poly_mask(c, b), tone=0.3, relief=6, contrast=0.9, outline=0.85)
    for (x0, y0) in [(244, 318), (262, 300)]:
        c.sketch_poly([(x0, y0), (x0 + 6, y0 - 9), (x0 + 12, y0 + 2), (x0 + 18, y0 - 6)], closed=False, width=2, passes=1, alpha=0.7)
    m = c.mask(); d = c.draw(m)
    for i in range(10):
        x = 100 + i * 32
        d.ellipse([x, 384 - (i % 2) * 8, x + 30, 402 - (i % 2) * 8], outline=255, width=6)
    c.solid(m, tone=0.6, relief=2, contrast=0.6, outline=0.7)


def corruption(c):
    r = c.r
    floor(c, 400)
    cx, cy = 256, 300
    for i in range(9):
        a = i / 9 * 2 * math.pi + r.uniform(-0.2, 0.2)
        pts = [(cx, cy)]
        x, y = cx, cy
        for k in range(18):
            a += r.uniform(-0.35, 0.35)
            x += math.cos(a) * 13; y += math.sin(a) * 13
            pts.append((x, y))
        c.solid(line_mask(c, pts, 13), tone=0.65, relief=4, contrast=0.8, outline=0.75)
        for j in range(4, 16, 4):
            px, py = pts[j]
            c.solid(poly_mask(c, [(px, py), (px + r.uniform(-14, 14), py - 18), (px + r.uniform(-8, 8), py + 4)]), tone=0.6, relief=2, outline=0.6)
    skull(c, cx, cy - 14, 40, tone=0.2)
    for i in range(12):
        x, y = r.uniform(150, 360), r.uniform(340, 440)
        c.solid(poly_mask(c, [(x - 4, y), (x, y - 12), (x + 4, y), (x, y + 6)]), tone=0.75, relief=1, outline=0.5)


def shadowstep(c):
    r = c.r
    floor(c, 400)
    for i, x in enumerate((100, 170, 240)):
        cloaked(c, x, 455, 210, tone=0.12 + i * 0.1, facing=1)
    smoke = c.mask(); d = c.draw(smoke)
    for i in range(14):
        d.ellipse(circle_box(r.uniform(90, 330), r.uniform(240, 440), r.uniform(18, 36)), fill=255)
    c.solid(smoke, tone=0.35, relief=14, contrast=0.6, outline=0.35, alpha=0.7)
    strokes(c, [[(110, 260 + i * 34), (340, 250 + i * 34)] for i in range(5)], width=2, alpha=0.5)
    cloaked(c, 390, 455, 220, tone=0.75, facing=1)


def soul_harvest(c):
    r = c.r
    floor(c, 430)
    for k in range(6):
        sx, sy = 390 + r.uniform(-30, 80), 230 + k * 36
        pts = [(sx - t * (sx - 300) + math.sin(t * 9) * 12, sy - t * (sy - 112)) for t in [i / 30 for i in range(31)]]
        c.light_shape(line_mask(c, pts, 6), halo=0.35, halo_r=5, outline=0.45)
        skull(c, sx, sy, 11, tone=0.1)
    c.solid(line_mask(c, [(150, 480), (330, 80)], 12), tone=0.55, relief=4, contrast=0.8, outline=0.85)
    blade = [(330, 80), (240, 58), (150, 96), (104, 160), (190, 120), (280, 108), (332, 112)]
    c.solid(poly_mask(c, blade), tone=0.3, relief=8, contrast=0.9, outline=0.9)


def dark_pact(c):
    r = c.r
    floor(c, 420)
    magic_circle(c, 256, 320, 205, 110, r, glow=0.3)
    dagger = [(256, 118), (274, 170), (270, 330), (256, 362), (242, 330), (238, 170)]
    c.solid(poly_mask(c, dagger), tone=0.25, relief=6, contrast=0.9, outline=0.9)
    c.sketch_line((256, 130), (256, 350), width=2, passes=1, alpha=0.4)
    c.solid(poly_mask(c, [(210, 98), (302, 98), (302, 118), (210, 118)]), tone=0.55, relief=4, outline=0.85)
    c.solid(poly_mask(c, [(247, 46), (265, 46), (265, 98), (247, 98)]), tone=0.65, relief=3, outline=0.85)
    for (x, y, s) in [(256, 384, 11), (232, 412, 8), (282, 420, 9), (256, 452, 7), (212, 300, 6), (300, 282, 7)]:
        drop = [(x, y - s * 2), (x + s * 0.8, y), (x + s * 0.6, y + s), (x, y + s * 1.3), (x - s * 0.6, y + s), (x - s * 0.8, y)]
        c.solid(poly_mask(c, drop), tone=0.8, relief=2, outline=0.7)


def soul_explosion(c):
    r = c.r
    floor(c, 420)
    cloud_m = c.mask(); d = c.draw(cloud_m)
    for i in range(18):
        a = i / 18 * 2 * math.pi
        d.ellipse(circle_box(256 + 120 * math.cos(a), 256 + 100 * math.sin(a), 40), fill=255)
    c.solid(cloud_m, tone=0.6, relief=20, contrast=0.7, outline=0.6)
    radiance(c, 256, 256, 40, 245, 26, r, alpha=0.5)
    glow_orb(c, 256, 256, 52)
    for i in range(7):
        a = i / 7 * 2 * math.pi + 0.3
        skull(c, 256 + 150 * math.cos(a), 256 + 150 * math.sin(a), 20, tone=0.1)


def unholy_ground(c):
    r = c.r
    floor(c, 300, tone=0.2)
    for i in range(7):
        pts = bolt_path((r.uniform(40, 470), 340), (r.uniform(40, 470), 510), r, depth=4, disp=0.3)
        c.light_shape(line_mask(c, pts, 5), halo=0.55, halo_r=6, outline=0.6)
    for k in range(8):
        sx = 50 + k * 58
        pts = [(sx + math.sin(t * 7 + k) * 14, 450 - t * 330) for t in [i / 30 for i in range(31)]]
        c.sketch_poly(pts, closed=False, width=2, passes=2, alpha=0.35)
    for (x, w, h) in [(105, 30, 110), (395, 34, 130), (300, 26, 80), (190, 24, 70)]:
        tombstone(c, x, 340 + (h % 3) * 10, w, h)


def apocalypse(c):
    r = c.r
    m = c.mask(); c.draw(m).rectangle([0, 0, 512, 330], fill=255)
    c.hatch(m, angle=40, spacing=7, alpha=0.35, density=1.0)
    c.hatch(m, angle=-40, spacing=9, alpha=0.2, density=0.7)
    floor(c, 330, tone=0.25)
    for (x, h) in [(60, 130), (140, 90), (400, 150), (470, 95)]:
        ruin = [(x - 26, 336), (x - 22, 336 - h), (x - 6, 336 - h + 22), (x + 8, 336 - h - 12), (x + 26, 336)]
        c.solid(poly_mask(c, ruin), tone=0.6, relief=8, outline=0.85)
    c.solid(ellipse_mask(c, circle_box(256, 160, 95)), tone=0.7, relief=20, contrast=0.6, outline=0.9)
    c.light_shape(ellipse_mask(c, [176, 128, 336, 192]), halo=0.4, halo_r=8, outline=0.7)
    c.solid(ellipse_mask(c, [240, 124, 272, 196]), tone=0.95, relief=3, outline=0.8)
    for x in (130, 380):
        fire_patch(c, x, 470, 90, 90, r, n=4)
    fire_patch(c, 256, 336, 120, 70, r, n=5)


# ------------------------------------------------------------- ELEMENTALIST
def spark(c):
    r = c.r
    floor(c, 420)
    for i in range(6):
        a = i / 6 * 2 * math.pi + 0.3
        bolt(c, (256, 250), (256 + 175 * math.cos(a), 250 + 175 * math.sin(a)), 6, c.seed + i, branches=1)
    glow_orb(c, 256, 250, 34)
    sparks(c, (60, 60, 452, 452), 22, r)


def fireball(c):
    """Reference composition from the concept: a blazing sphere, tongues streaming up-left, swirling air."""
    r = c.r
    swirl_lines(c, 280, 280, 150, 245, 12, r, alpha=0.32)
    m = c.mask(); c.draw(m).ellipse(circle_box(280, 280, 235), fill=255)
    c.hatch(m, angle=-35, spacing=8, alpha=0.22, density=0.8)
    cx, cy = 320, 320
    tongues = []
    base_angle = math.radians(-135)
    for k in range(9):
        a = base_angle + (k - 4) * 0.22 + r.uniform(-0.06, 0.06)
        side = (k - 4) / 4.0
        bx, by = cx + math.cos(a + math.pi) * 20, cy + math.sin(a + math.pi) * 20
        ln = 330 - abs(side) * 110 + r.uniform(-20, 20)
        tongues.append(tongue((bx, by), a, ln, 74 - abs(side) * 22, r, wiggle=0.5, curl=-side * 0.8))
    for k in range(9):
        a = base_angle + math.pi + (k - 4) * 0.4
        tongues.append(tongue((cx, cy), a, r.uniform(105, 135), 38, r, wiggle=0.5, curl=-1.1 if (k - 4) < 0 else 1.1))
    fire_mass(c, tongues, core=(cx, cy, 76), rnd=r)
    for k in range(5):
        c.sketch_poly(spiral(cx, cy, 12, 60, 0.5, rot=k * 1.25), closed=False, width=2, passes=1, alpha=0.3)
    for _ in range(12):
        x, y = r.uniform(60, 470), r.uniform(50, 470)
        if math.hypot(x - cx, y - cy) < 150:
            continue
        sparks(c, (x - 2, y - 2, x + 2, y + 2), 1, r, size=(2, 4))


def ice_shard(c):
    r = c.r
    floor(c, 430)
    strokes(c, [[(60 + t * 200, 440 - t * 200), (90 + t * 200, 410 - t * 200)] for t in [i / 10 for i in range(11)]], width=2, alpha=0.4)
    crystal(c, shard(330, 190, 160, 72, -0.78, r), tone=0.25)
    for k in range(5):
        crystal(c, shard(r.uniform(90, 250), r.uniform(250, 420), r.uniform(16, 28), 10, -0.78, r), tone=0.3)
    sparks(c, (60, 60, 460, 460), 14, r)


def lightning_bolt(c):
    r = c.r
    floor(c, 420)
    bolt(c, (240, 110), (285, 430), 12, c.seed, branches=4)
    cloud(c, 256, 72, 500, 110, r, tone=0.6)
    c.light_shape(ellipse_mask(c, [205, 418, 365, 452]), halo=0.6, halo_r=14, outline=0.5)
    for k in range(9):
        a = math.pi + 0.15 + k * (math.pi - 0.3) / 8
        c.sketch_line((285, 438), (285 + 160 * math.cos(a), 438 + 20 * math.sin(a) + 40), width=2, passes=1, alpha=0.45)


def flame_burst(c):
    r = c.r
    floor(c, 330)
    c.sketch_ellipse(256, 340, 175, 62, width=3, passes=2, alpha=0.5)
    radiance(c, 256, 340, 50, 150, 22, r, alpha=0.4)
    back, front = [], []
    for i in range(16):
        a = i / 16 * 2 * math.pi
        x, y = 256 + 165 * math.cos(a), 345 + 58 * math.sin(a)
        t = tongue((x, y + 8), -math.pi / 2 + math.cos(a) * 0.45, 130 + 40 * abs(math.cos(a)), 28, r, wiggle=0.8, curl=math.cos(a) * 0.5 + r.uniform(-0.6, 0.6))
        (back if math.sin(a) < 0 else front).append(t)
    fire_mass(c, back, rnd=r)
    glow_orb(c, 256, 340, 44)
    fire_mass(c, front, rnd=r)


def frost_nova(c):
    r = c.r
    floor(c, 340)
    c.sketch_ellipse(256, 330, 220, 78, width=3, passes=2, alpha=0.5)
    c.light_shape(snowflake_mask(c, 256, 200, 105, 9), halo=0.6, halo_r=8, outline=0.75)
    order = sorted(range(16), key=lambda i: math.sin(i / 16 * 2 * math.pi))
    for i in order:
        a = i / 16 * 2 * math.pi
        s = shard(256 + 125 * math.cos(a), 330 + 52 * math.sin(a), 78, 26, a, r)
        s = [(x, y - 30) if j == 0 else (x, y) for j, (x, y) in enumerate(s)]
        crystal(c, s, tone=0.3)


def chain_lightning(c):
    r = c.r
    floor(c, 400)
    nodes = [(70, 150), (200, 300), (330, 200), (440, 330)]
    for (x, y) in nodes[1:]:
        cloaked(c, x, y + 110, 130, tone=0.55)
    for i, (a, b) in enumerate(zip(nodes, nodes[1:])):
        bolt(c, a, (b[0], b[1] + 10), 7, c.seed + i * 5, branches=2)
    glow_orb(c, 70, 150, 32)


def burning_ground(c):
    r = c.r
    floor(c, 290, tone=0.25)
    for i in range(6):
        pts = bolt_path((r.uniform(0, 512), 320), (r.uniform(0, 512), 512), r, depth=4, disp=0.25)
        c.light_shape(line_mask(c, pts, 5), halo=0.5, halo_r=5, outline=0.6)
    for row, y in enumerate((350, 400, 455)):
        fire_patch(c, 256 + (row - 1) * 20, y, 470, 70 + row * 25, r, n=7 - row)
    sparks(c, (0, 80, 512, 300), 20, r)


def ice_prison(c):
    r = c.r
    floor(c, 420)
    cloaked(c, 256, 430, 250, tone=0.55)
    block = [(150, 445), (130, 160), (190, 108), (330, 98), (382, 150), (372, 445)]
    c.light_shape(poly_mask(c, block), halo=0.45, halo_r=14, core=0.45, outline=0.9)
    for (a, b) in [((190, 108), (210, 445)), ((330, 98), (322, 445)), ((130, 160), (382, 150))]:
        c.sketch_line(a, b, width=2, passes=2, alpha=0.45)
    c.hatch(poly_mask(c, block), angle=70, spacing=10, alpha=0.2, density=0.6)
    for i in range(8):
        crystal(c, shard(125 + i * 38, 445, 52, 20, -math.pi / 2 + r.uniform(-0.3, 0.3), r), tone=0.3)
    c.light_shape(line_mask(c, [(168, 140), (232, 124)], 7), halo=0.0, outline=0.0)
    c.light_shape(line_mask(c, [(160, 200), (178, 380)], 5), halo=0.0, outline=0.0)


def thunderstorm(c):
    r = c.r
    floor(c, 440)
    strokes(c, [[(x, y), (x - 6, y + 22)] for x, y in [(r.uniform(0, 512), r.uniform(160, 430)) for _ in range(70)]], width=1, alpha=0.45)
    for i, x in enumerate((90, 200, 310, 420)):
        bolt(c, (x + r.uniform(-20, 20), 150), (x + r.uniform(-40, 40), 448), 7, c.seed + i * 7, branches=2)
    cloud(c, 256, 92, 560, 140, r, tone=0.7)


def inferno(c):
    r = c.r
    floor(c, 440)
    tongues = []
    for k in range(16):
        y = 450 - k * 24
        spread = 18 + k * 9
        side = 1 if k % 2 else -1
        x = 256 + side * spread * 0.3 + r.uniform(-8, 8)
        tongues.append(tongue((x, y), -math.pi / 2 + side * r.uniform(0.6, 1.1), 70 + k * 8, 18 + k * 1.8, r,
                              wiggle=0.8, curl=-side * r.uniform(0.6, 1.2)))
    fire_mass(c, tongues, rnd=r)
    for k in range(5):
        pts = [(256 + (20 + t * 160) * math.cos(t * 5 * math.pi + k * 1.25), 440 - t * 380 + (20 + t * 160) * 0.16 * math.sin(t * 5 * math.pi + k * 1.25))
               for t in [i / 90 for i in range(91)]]
        c.sketch_poly(pts, closed=False, width=2, passes=1, jitter=1.0, alpha=0.3)
    fire_patch(c, 256, 455, 260, 70, r, n=6)
    sparks(c, (60, 40, 450, 420), 22, r)


def blizzard(c):
    r = c.r
    floor(c, 430, tone=0.15)
    for k in range(7):
        pts = spiral(256, 250, 30 + k * 6, 235, 1.3, rot=k * 0.9, squash=0.7)
        c.sketch_poly(pts, closed=False, width=3, passes=2, jitter=1.5, alpha=0.45)
        c.light_shape(line_mask(c, pts, 5), halo=0.2, halo_r=5, outline=0.0)
    for _ in range(12):
        x, y, s = r.uniform(40, 470), r.uniform(40, 420), r.uniform(10, 24)
        c.light_shape(snowflake_mask(c, x, y, s, 3, rot=r.uniform(0, 1)), halo=0.4, halo_r=4, outline=0.6)
    for _ in range(90):
        x, y = r.uniform(0, 512), r.uniform(0, 470)
        c.sketch_line((x, y), (x + 5, y + 2), width=1, passes=1, jitter=0.5, alpha=0.4)


def storm_judgment(c):
    r = c.r
    floor(c, 400)
    magic_circle(c, 256, 430, 205, 52, r, glow=0.45)
    c.light_shape(poly_mask(c, [(230, 110), (282, 110), (292, 430), (220, 430)]), halo=0.8, halo_r=22, outline=0.75)
    for i in range(4):
        bolt(c, (256, 130), (256 + (i - 1.5) * 125, 430), 5, c.seed + i * 3, branches=1)
    cloud(c, 256, 72, 580, 130, r, tone=0.72)
    swirl_lines(c, 256, 90, 30, 160, 6, r, squash=0.3, alpha=0.5)


def meteor(c):
    r = c.r
    floor(c, 410)
    c.light_shape(poly_mask(c, [(480, 26), (512, 64), (310, 300), (262, 262)]), halo=0.55, halo_r=20, core=0.8, outline=0.55)
    strokes(c, [[(470 - k * 6, 40 + k * 8), (300 - k * 4, 280 + k * 2)] for k in range(4)], width=2, alpha=0.4)
    c.solid(ellipse_mask(c, [110, 405, 330, 452]), tone=0.55, relief=8, contrast=0.5, outline=0.6)
    fire_patch(c, 220, 438, 200, 60, r, n=5)
    rock = [(248, 248), (300, 236), (332, 270), (322, 322), (270, 338), (230, 302)]
    c.solid(poly_mask(c, rock), tone=0.65, relief=14, contrast=0.9, outline=0.9)
    for (a, b) in [((262, 272), (300, 302)), ((290, 256), (312, 312)), ((250, 300), (280, 320))]:
        c.light_shape(line_mask(c, [a, b], 3), halo=0.0, outline=0.3)
    sparks(c, (200, 20, 512, 360), 16, r)


def absolute_zero(c):
    r = c.r
    floor(c, 410)
    for i in range(13):
        a = math.pi + (i + 0.5) / 13 * math.pi
        ln = 120 + (i % 3) * 60
        crystal(c, shard(256 + math.cos(a) * ln * 0.5, 420 + math.sin(a) * ln * 0.5, ln * 0.55, 34, a, r), tone=0.28)
    sf = snowflake_mask(c, 256, 196, 120, 10)
    sf2 = snowflake_mask(c, 256, 196, 62, 6, rot=0.52)
    c.light_shape(sf, halo=0.7, halo_r=12, outline=0.8)
    c.light_shape(sf2, halo=0.3, halo_r=6, outline=0.6)
    glow_orb(c, 256, 196, 26, ring=False)


def shadow_figure(c, x, base, h, tone=0.85):
    """Silhueta de sombra invocada: corpo escuro sem rosto, contorno desfiado e dois olhos claros."""
    u = h / 10.0
    body = [(x - 1.5 * u, base - 7.2 * u), (x + 1.5 * u, base - 7.2 * u), (x + 2.2 * u, base - 0.4 * u),
            (x + 1.1 * u, base), (x, base - 0.6 * u), (x - 1.1 * u, base), (x - 2.2 * u, base - 0.4 * u)]
    c.solid(poly_mask(c, body), tone=tone, relief=u * 0.8, contrast=0.5, outline=0.6)
    c.solid(ellipse_mask(c, circle_box(x, base - 8.4 * u, 1.45 * u)), tone=tone, relief=u * 0.5, contrast=0.5, outline=0.6)
    for side in (-1, 1):
        ex, ey = x + side * 0.55 * u, base - 8.5 * u
        c.light_shape(ellipse_mask(c, circle_box(ex, ey, max(2, 0.28 * u))), halo=0.5, halo_r=u * 0.6, outline=0.2)
    wisps = [[(x + k * u * 0.7, base - 7.4 * u - j * u * 0.1), (x + k * u * 0.9 + math.sin(k + j) * u, base - 9.8 * u - j * u * 0.6)]
             for k in (-1.5, -0.5, 0.5, 1.5) for j in (0, 1)]
    strokes(c, wisps, width=2, alpha=0.35)


def shadow_legion(c):
    r = c.r
    floor(c, 420)
    magic_circle(c, 256, 430, 230, 58, r, glow=0.35, glyphs=18)
    cloaked(c, 256, 440, 150, tone=0.4, facing=1, staff=True)
    # a legião: duas fileiras de sombras em arco, as de trás menores
    for k in range(5):
        t = k / 4
        shadow_figure(c, 70 + t * 372, 372 - math.sin(t * math.pi) * 22, 110, tone=0.82)
    for k in range(5):
        t = k / 4
        x = 40 + t * 432
        if abs(x - 256) < 70:
            continue
        shadow_figure(c, x, 470 - math.sin(t * math.pi) * 18, 150, tone=0.9)
    for k in range(7):
        sx = 60 + k * 66
        pts = [(sx + math.sin(i * 0.5) * 8, 440 - i * 9) for i in range(20)]
        c.sketch_poly(pts, closed=False, width=2, passes=1, jitter=1.2, alpha=0.3)
    sparks(c, (40, 120, 472, 300), 10, r)


def shadow_mend(c):
    r = c.r
    floor(c, 430)
    hand = cloaked(c, 120, 460, 230, tone=0.35, facing=1)
    shadow_figure(c, 380, 450, 250, tone=0.85)
    # fio de cura da mão até a sombra
    pts = [(hand[0] + t * (380 - hand[0]), hand[1] - math.sin(t * math.pi) * 70 + math.sin(t * math.pi * 5) * 10)
           for t in [i / 60 for i in range(61)]]
    c.light_shape(line_mask(c, pts, 7), halo=0.45, halo_r=8, outline=0.4)
    # espiral de luz subindo pelo corpo da sombra, anel no chão e cruzes de cura
    sp = [(380 + math.cos(t * 7) * (60 - t * 25), 450 - t * 230) for t in [i / 80 for i in range(81)]]
    c.light_shape(line_mask(c, sp, 5), halo=0.35, halo_r=6, outline=0.35)
    c.sketch_ellipse(380, 452, 92, 22, width=3, passes=2, jitter=1.2, alpha=0.55)
    for (cx, cy, s) in ((300, 230, 14), (452, 200, 11), (470, 300, 9), (320, 140, 8)):
        cross = c.mask(); d = c.draw(cross)
        d.rectangle([cx - s * 0.3, cy - s, cx + s * 0.3, cy + s], fill=255)
        d.rectangle([cx - s, cy - s * 0.3, cx + s, cy + s * 0.3], fill=255)
        c.light_shape(cross, halo=0.5, halo_r=s * 0.8, outline=0.5)
    glow_orb(c, hand[0], hand[1], 12, ring=False)


SPELLS = {
    'light_orb': light_orb, 'divine_healing': divine_healing, 'holy_bolt': holy_bolt,
    'purification': purification, 'divine_protection': divine_protection, 'sanctuary': sanctuary,
    'divine_smite': divine_smite, 'radiant_nova': radiant_nova, 'sacred_healing': sacred_healing,
    'celestial_wrath': celestial_wrath, 'holy_convergence': holy_convergence, 'spears_of_light': spears_of_light,
    'astral_alignment': astral_alignment,
    'shadow_bolt': shadow_bolt, 'life_drain': life_drain, 'curse_of_weakness': curse_of_weakness,
    'corruption': corruption, 'shadowstep': shadowstep, 'soul_harvest': soul_harvest, 'dark_pact': dark_pact,
    'soul_explosion': soul_explosion, 'unholy_ground': unholy_ground, 'apocalypse': apocalypse,
    'spark': spark, 'fireball': fireball, 'ice_shard': ice_shard, 'lightning_bolt': lightning_bolt,
    'flame_burst': flame_burst, 'frost_nova': frost_nova, 'chain_lightning': chain_lightning,
    'burning_ground': burning_ground, 'ice_prison': ice_prison, 'thunderstorm': thunderstorm, 'inferno': inferno,
    'blizzard': blizzard, 'storm_judgment': storm_judgment, 'meteor': meteor, 'absolute_zero': absolute_zero,
    'shadow_legion': shadow_legion, 'shadow_mend': shadow_mend,
}


BACKDROP = {
    'light_orb': 'wall', 'divine_healing': 'wall', 'holy_bolt': 'sky', 'purification': 'wall', 'sanctuary': 'wall',
    'divine_smite': 'sky', 'radiant_nova': 'wall', 'celestial_wrath': None, 'holy_convergence': 'wall',
    'spears_of_light': 'wall', 'shadow_bolt': 'cave', 'life_drain': 'cave', 'curse_of_weakness': 'cave',
    'corruption': 'cave', 'shadowstep': 'wall', 'soul_harvest': 'graveyard', 'dark_pact': 'cave',
    'soul_explosion': 'cave', 'unholy_ground': 'graveyard', 'apocalypse': None, 'spark': 'cave',
    'ice_shard': 'cave', 'lightning_bolt': None, 'flame_burst': 'cave', 'frost_nova': 'cave',
    'chain_lightning': 'cave', 'burning_ground': 'cave', 'ice_prison': 'cave', 'thunderstorm': None,
    'inferno': 'cave', 'blizzard': 'sky', 'storm_judgment': None, 'meteor': 'sky', 'absolute_zero': 'cave',
    'shadow_legion': 'graveyard', 'shadow_mend': 'cave',
}


def main(out_dir, only=None):
    os.makedirs(out_dir, exist_ok=True)
    for i, (name, fn) in enumerate(SPELLS.items()):
        if only and name not in only:
            continue
        c = Canvas(512, seed=1000 + i * 17)
        c.kind = BACKDROP.get(name)
        c.background_sketch()
        fn(c)
        c.finish(256, path=os.path.join(out_dir, name + '.png'))
        print('drew', name, flush=True)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2:] or None)
