"""Ícones da escola Summoner: shadow_legion / shadow_mend (128px, distintivo circular como os outros)
e specializations/summoner.png (256px, pixel art 64px ampliada 4x como as outras escolas)."""
import colorsys
import math
import sys

from PIL import Image, ImageDraw, ImageFilter

ASSETS = sys.argv[1]
ABIL = ASSETS + '/textures/gui/prayer/abilities/'
SPEC = ASSETS + '/textures/gui/prayer/specializations/'
GLYPH = (238, 230, 255, 255)
BG = (24, 15, 40)


def hue_shift(img, dh, ds=0.0):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            h = (h + dh) % 1.0
            s = max(0.0, min(1.0, s + ds))
            r2, g2, b2 = colorsys.hsv_to_rgb(h, s, v)
            px[x, y] = (round(r2 * 255), round(g2 * 255), round(b2 * 255), a)
    return img


def badge():
    """Moldura das magias (anel, estrelas) tirada do Shadow Bolt, com o miolo limpo e o anel puxado para o violeta azulado."""
    base = Image.open(ABIL + 'shadow_bolt.png').convert('RGBA')
    px = base.load()
    for y in range(128):
        for x in range(128):
            d = math.hypot(x - 63.5, y - 63.5)
            if d < 31.5:
                t = d / 31.5
                c = tuple(round(BG[i] * (1.0 + 0.25 * (1 - t))) for i in range(3))
                px[x, y] = c + (255,)
    return hue_shift(base, -0.06, 0.0)


def glyph_layer(draw_fn):
    s = 4
    big = Image.new('L', (128 * s, 128 * s), 0)
    d = ImageDraw.Draw(big)
    draw_fn(d, s)
    m = big.resize((128, 128), Image.LANCZOS)
    layer = Image.new('RGBA', (128, 128), GLYPH)
    layer.putalpha(m)
    return layer


def figure(d, s, cx, top, h, fill=255):
    """Silhueta de sombra: cabeça redonda e manto em sino."""
    hr = h * 0.2
    d.ellipse([(cx - hr) * s, top * s, (cx + hr) * s, (top + 2 * hr) * s], fill=fill)
    body_top = top + 2 * hr + h * 0.04
    w0, w1 = h * 0.26, h * 0.42
    d.polygon([((cx - w0) * s, body_top * s), ((cx + w0) * s, body_top * s), ((cx + w1) * s, (top + h) * s),
               ((cx - w1) * s, (top + h) * s)], fill=fill)


def legion(d, s):
    # duas sombras atrás, uma maior na frente (a legião); recorte escuro separa as figuras
    figure(d, s, 49, 44, 30)
    figure(d, s, 79, 44, 30)
    figure(d, s, 64, 50, 40, fill=0)  # contorno da figura da frente
    figure(d, s, 64, 52, 37)
    # olhos da figura da frente
    for ex in (60.5, 67.5):
        d.ellipse([(ex - 1.6) * s, 58.5 * s, (ex + 1.6) * s, 61.7 * s], fill=0)


def mend(d, s):
    figure(d, s, 57, 44, 42)
    for ex in (53.5, 60.5):
        d.ellipse([(ex - 1.7) * s, 51.5 * s, (ex + 1.7) * s, 54.9 * s], fill=0)
    # cruz de cura, com folga escura em volta
    cx, cy, a, w = 80, 51, 11, 4.2
    d.rectangle([(cx - w - 2.5) * s, (cy - a - 2.5) * s, (cx + w + 2.5) * s, (cy + a + 2.5) * s], fill=0)
    d.rectangle([(cx - a - 2.5) * s, (cy - w - 2.5) * s, (cx + a + 2.5) * s, (cy + w + 2.5) * s], fill=0)
    d.rectangle([(cx - w) * s, (cy - a) * s, (cx + w) * s, (cy + a) * s], fill=255)
    d.rectangle([(cx - a) * s, (cy - w) * s, (cx + a) * s, (cy + w) * s], fill=255)


def make_ability(name, fn):
    img = badge()
    layer = glyph_layer(fn)
    glow = layer.copy()
    glow.putalpha(layer.getchannel('A').filter(ImageFilter.GaussianBlur(3)).point(lambda v: v * 0.45))
    tint = Image.new('RGBA', (128, 128), (155, 123, 255, 0))
    tint.putalpha(glow.getchannel('A'))
    img.alpha_composite(tint)
    img.alpha_composite(layer)
    img.save(ABIL + name + '.png')


# ------------------------------------------------------------ ícone da escola (pixel art)
OUT = (12, 6, 20, 255)
DARK = (34, 20, 58, 255)
MID = (58, 36, 98, 255)
SH = (20, 12, 34, 255)
VIOLET = (142, 107, 255, 255)
LILAC = (201, 182, 255, 255)
PALE = (240, 234, 255, 255)
TEAL = (95, 242, 208, 255)


def spec_icon():
    n = 64
    im = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # círculo de invocação no chão (elipse) com runas
    d.ellipse([4, 44, 59, 60], outline=OUT, width=1)
    d.ellipse([5, 45, 58, 59], outline=VIOLET, width=2)
    d.ellipse([12, 48, 51, 56], outline=LILAC, width=1)
    for i in range(10):
        a = i / 10 * 2 * math.pi
        x, y = 31.5 + math.cos(a) * 23.5, 52 + math.sin(a) * 6.5
        d.point((round(x), round(y)), fill=PALE)
    # brilho dentro do círculo
    d.ellipse([16, 49, 47, 55], fill=(80, 50, 150, 255))
    d.ellipse([22, 50, 41, 54], fill=(120, 90, 220, 255))
    # sombra subindo: manto em sino e capuz, com contorno
    body = [(22, 52), (25, 30), (28, 22), (36, 22), (39, 30), (42, 52)]
    d.polygon(body, fill=OUT)
    d.polygon([(23, 51), (26, 31), (29, 23), (35, 23), (38, 31), (41, 51)], fill=DARK)
    d.polygon([(32, 23), (35, 23), (38, 31), (41, 51), (34, 51)], fill=MID)
    # cabeça
    d.ellipse([24, 8, 40, 25], fill=OUT)
    d.ellipse([25, 9, 39, 24], fill=DARK)
    d.ellipse([31, 10, 38, 22], fill=MID)
    d.rectangle([27, 15, 37, 20], fill=SH)
    # olhos
    for ex in (28, 34):
        d.rectangle([ex, 16, ex + 2, 18], fill=PALE)
        d.point((ex + 1, 17), fill=TEAL)
    # braços abertos
    d.polygon([(25, 30), (14, 38), (12, 42), (16, 41), (25, 35)], fill=OUT)
    d.polygon([(25, 31), (15, 38), (14, 40), (25, 34)], fill=DARK)
    d.polygon([(39, 30), (50, 38), (52, 42), (48, 41), (39, 35)], fill=OUT)
    d.polygon([(39, 31), (49, 38), (50, 40), (39, 34)], fill=MID)
    # fiapos de sombra saindo do manto
    for (x, y) in ((20, 40), (44, 36), (18, 30), (46, 26), (16, 22), (48, 18)):
        d.point((x, y), fill=VIOLET)
        d.point((x, y - 1), fill=LILAC)
    # orbes nas mãos (energia espectral)
    for (x, y) in ((12, 41), (51, 41)):
        d.rectangle([x - 1, y - 1, x + 1, y + 1], fill=TEAL)
        d.point((x, y), fill=PALE)
    # aura: contorno violeta de 1px em volta de tudo, como o brilho das outras escolas
    a = im.getchannel('A')
    ring = a.filter(ImageFilter.MaxFilter(3))
    aura = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    aura.paste(Image.new('RGBA', (n, n), (110, 70, 220, 255)), mask=ring)
    ring2 = ring.filter(ImageFilter.MaxFilter(3))
    outer = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    outer.paste(Image.new('RGBA', (n, n), (70, 40, 150, 150)), mask=ring2)
    outer.alpha_composite(aura)
    outer.alpha_composite(im)
    im = outer
    big = im.resize((256, 256), Image.NEAREST)
    big.save(SPEC + 'summoner.png')
    return big


make_ability('shadow_legion', legion)
make_ability('shadow_mend', mend)
spec_icon()
print('ok')
