"""Spell-name title plates for the grimoire pages: serif capitals like the concept art.

Rendered (rasterized) from a serif system font into PNGs, one per spell per language, read from the lang files.
Run: python titles.py <assets/simpleskills dir>
"""
import json
import os
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

FONT = r'C:\\Windows\\Fonts\\BOOKOSB.TTF'
INK = (58, 44, 28)
W, H = 512, 64
LANGS = ('en_us', 'pt_br', 'es_es', 'es_mx', 'fr_fr')  # ar_sa: serif font has no Arabic, the game font is used
PREFIX = 'skill.simpleskills.prayer.ability.'


def plate(text):
    text = text.upper()
    size = 46
    while True:
        f = ImageFont.truetype(FONT, size)
        bx = f.getbbox(text)
        if bx[2] - bx[0] <= W - 24 or size <= 18:
            break
        size -= 1
    big = Image.new('L', (W * 2, H * 2), 0)
    d = ImageDraw.Draw(big)
    f2 = ImageFont.truetype(FONT, size * 2)
    bx = f2.getbbox(text)
    tw, th = bx[2] - bx[0], bx[3] - bx[1]
    asc = f2.getbbox('H')
    cap = asc[3] - asc[1]
    x = (W * 2 - tw) // 2 - bx[0]
    y = (H * 2 - cap) // 2 - asc[1]
    d.text((x, y), text, font=f2, fill=255)
    a = big.resize((W, H), Image.LANCZOS)
    img = Image.new('RGBA', (W, H), INK + (0,))
    img.putalpha(a)
    return img


def main(assets):
    for lang in LANGS:
        data = json.load(open(os.path.join(assets, 'lang', lang + '.json'), encoding='utf-8'))
        out = os.path.join(assets, 'textures', 'gui', 'grimoire', 'title', lang)
        os.makedirs(out, exist_ok=True)
        n = 0
        for k, v in data.items():
            if k.startswith(PREFIX) and k.count('.') == 4 and not k.endswith('.desc'):
                plate(v).save(os.path.join(out, k[len(PREFIX):] + '.png'))
                n += 1
        print(lang, n)


if __name__ == '__main__':
    main(sys.argv[1])
