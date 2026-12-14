"""3D open-book item model for third person (and ground/frames): textures + model JSONs + item definition.

The GUI keeps the 32x32 pixel-art icon; every other display context uses this open book.
Run: python model3d.py <assets/simpleskills dir>
"""
import json
import os
import random
import sys

from PIL import Image, ImageDraw

from book import VARIANTS, CRACK, SKY

PAGE = (236, 222, 190)
PAGE_SH = (200, 182, 144)
INK = (96, 74, 50)


def texture(left, right):
    """64x64 atlas: [0..32,0..32] page spread, [32..48]/[48..64] x [0..32] cover outside L/R,
    [0..32,32..40] page edges, [32..40]/[40..48] x [32..48] cover solid L/R, [48..52,32..48] ribbon."""
    im = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    rnd = random.Random(3)
    # page spread
    d.rectangle([0, 0, 31, 31], fill=PAGE + (255,))
    for _ in range(90):
        x, y = rnd.randrange(32), rnd.randrange(32)
        im.putpixel((x, y), PAGE_SH + (255,))
    d.line([(15, 0), (15, 31)], fill=PAGE_SH + (255,))
    d.line([(16, 0), (16, 31)], fill=(214, 198, 160, 255))
    d.rectangle([2, 2, 13, 29], outline=INK + (255,))                 # left: rune frame
    d.rectangle([4, 5, 11, 20], fill=(206, 196, 178, 255), outline=(120, 104, 84, 255))  # sketch
    d.line([(5, 18), (10, 7)], fill=(110, 100, 90, 255))
    d.line([(4, 24), (11, 24)], fill=INK + (255,))                     # name
    d.line([(19, 4), (28, 4)], fill=INK + (255,))                      # right: title
    for y in (8, 10, 12, 14):
        d.line([(18, y), (29 - (y % 4), y)], fill=(150, 130, 104, 255))
    d.line([(18, 18), (29, 18)], fill=(120, 110, 100, 255))
    d.line([(18, 18), (24, 18)], fill=(230, 120, 40, 255))             # cooldown bar
    for x in range(18, 30, 2):
        d.line([(x, 22), (x, 25)], fill=(200, 150, 70, 255))           # rune line
    # cover outsides
    for ox, v, name in ((32, VARIANTS[left], left), (48, VARIANTS[right], right)):
        d.rectangle([ox, 0, ox + 15, 31], fill=v['c0'] + (255,))
        for y in range(32):
            if y % 5 == 0:
                d.line([(ox, y), (ox + 15, y)], fill=v['c1'] + (255,))
        if name == 'crimson':
            for k in range(5):
                x0, y0 = ox + rnd.randrange(16), rnd.randrange(32)
                d.line([(x0, y0), (x0 + rnd.randint(-3, 3), y0 + rnd.randint(2, 5))], fill=CRACK + (255,))
        if name == 'celestial':
            d.arc([ox + 4, 10, ox + 12, 22], 0, 360, fill=SKY + (255,))
        d.rectangle([ox, 0, ox + 3, 3], fill=v['trim'] + (255,))
        d.rectangle([ox + 12, 0, ox + 15, 3], fill=v['trim'] + (255,))
        d.rectangle([ox, 28, ox + 3, 31], fill=v['trim'] + (255,))
        d.rectangle([ox + 12, 28, ox + 15, 31], fill=v['trim'] + (255,))
        d.rectangle([ox + 6, 13, ox + 9, 18], fill=v['trim'] + (255,))
        d.rectangle([ox + 7, 14, ox + 8, 17], fill=v['gem'] + (255,))
    # page edges
    for y in range(32, 40):
        d.line([(0, y), (31, y)], fill=(PAGE if y % 2 else PAGE_SH) + (255,))
    # solid cover colours + ribbon
    d.rectangle([32, 32, 39, 47], fill=VARIANTS[left]['c0'] + (255,))
    d.rectangle([40, 32, 47, 47], fill=VARIANTS[right]['c0'] + (255,))
    ribbon = VARIANTS[right]['ribbon'] if left == right else (140, 60, 120)
    d.rectangle([48, 32, 51, 47], fill=ribbon + (255,))
    return im


def u(x0, y0, x1, y1):
    """64px atlas coords -> model uv (0..16)."""
    return [x0 / 4, y0 / 4, x1 / 4, y1 / 4]


def model(tex):
    open_deg = 12.0
    edge = u(0, 32, 32, 40)

    def faces_cover(side):
        solid = u(32, 32, 40, 48) if side < 0 else u(40, 32, 48, 48)
        outside = u(32, 0, 48, 32) if side < 0 else u(48, 0, 64, 32)
        return {
            'up': {'uv': solid, 'texture': '#book'},
            'down': {'uv': outside, 'texture': '#book'},
            'north': {'uv': solid, 'texture': '#book'}, 'south': {'uv': solid, 'texture': '#book'},
            'east': {'uv': solid, 'texture': '#book'}, 'west': {'uv': solid, 'texture': '#book'},
        }

    def faces_pages(side):
        top = u(0, 0, 16, 32) if side < 0 else u(16, 0, 32, 32)
        return {
            'up': {'uv': top, 'texture': '#book'},
            'north': {'uv': edge, 'texture': '#book'}, 'south': {'uv': edge, 'texture': '#book'},
            'east': {'uv': edge, 'texture': '#book'}, 'west': {'uv': edge, 'texture': '#book'},
        }

    rot = lambda side: {'origin': [8, 0, 8], 'axis': 'z', 'angle': -open_deg if side < 0 else open_deg}
    elements = [
        {'name': 'cover_left', 'from': [1, 0, 2], 'to': [8, 0.6, 14], 'rotation': rot(-1), 'faces': faces_cover(-1)},
        {'name': 'cover_right', 'from': [8, 0, 2], 'to': [15, 0.6, 14], 'rotation': rot(1), 'faces': faces_cover(1)},
        {'name': 'pages_left', 'from': [1.7, 0.6, 2.6], 'to': [8, 1.9, 13.4], 'rotation': rot(-1), 'faces': faces_pages(-1)},
        {'name': 'pages_right', 'from': [8, 0.6, 2.6], 'to': [14.3, 1.9, 13.4], 'rotation': rot(1), 'faces': faces_pages(1)},
        {'name': 'spine', 'from': [7.2, -0.4, 2], 'to': [8.8, 0.3, 14], 'faces': {
            f: {'uv': u(32, 32, 48, 48), 'texture': '#book'} for f in ('up', 'down', 'north', 'south', 'east', 'west')}},
    ]
    # braço erguido pelo GrimoirePlayerModelMixin (xRot -0.95, yRot -0.30): páginas para cima, inclinadas
    # 38 graus para o rosto, lombada de frente para trás (ver scratchpad tp_solve.py para a conta)
    held = {'rotation': [74.8, -13.5, 10.8], 'translation': [-0.97, 1.6, 5.01], 'scale': [0.6, 0.6, 0.6]}
    return {
        'ambientocclusion': False,
        'texture_size': [64, 64],
        'textures': {'book': tex, 'particle': tex},
        'elements': elements,
        'display': {
            'thirdperson_righthand': held,
            'thirdperson_lefthand': held,
            'firstperson_righthand': {'rotation': [-20, 0, 0], 'translation': [0, 4, 0], 'scale': [0.6, 0.6, 0.6]},
            'firstperson_lefthand': {'rotation': [-20, 0, 0], 'translation': [0, 4, 0], 'scale': [0.6, 0.6, 0.6]},
            'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.5, 0.5, 0.5]},
            'fixed': {'rotation': [90, 0, 0], 'translation': [0, 0, -1], 'scale': [0.9, 0.9, 0.9]},
            'head': {'rotation': [0, 0, 0], 'translation': [0, 14, 0], 'scale': [0.8, 0.8, 0.8]},
        },
    }


VARIANT_SIDES = {'': ('base', 'base'), '_crimson': ('crimson', 'crimson'),
                 '_celestial': ('celestial', 'celestial'), '_both': ('crimson', 'celestial')}


def item_definition():
    def pick(suffix):
        return {
            'type': 'minecraft:select',
            'property': 'minecraft:display_context',
            'cases': [{'when': 'gui', 'model': {'type': 'minecraft:model', 'model': 'simpleskills:item/spell_grimoire' + suffix}}],
            'fallback': {'type': 'minecraft:model', 'model': 'simpleskills:item/spell_grimoire' + suffix + '_3d'},
        }

    def cond(index, on_true, on_false):
        return {'type': 'minecraft:condition', 'property': 'minecraft:custom_model_data', 'index': index,
                'on_true': on_true, 'on_false': on_false}

    return {'model': cond(0, cond(1, pick('_both'), pick('_crimson')), cond(1, pick('_celestial'), pick('')))}


def main(assets):
    tex_dir = os.path.join(assets, 'textures', 'item', 'grimoire_3d')
    os.makedirs(tex_dir, exist_ok=True)
    for suffix, (left, right) in VARIANT_SIDES.items():
        name = 'book' + suffix if suffix else 'book_base'
        texture(left, right).save(os.path.join(tex_dir, name + '.png'))
        with open(os.path.join(assets, 'models', 'item', 'spell_grimoire' + suffix + '_3d.json'), 'w', encoding='utf-8', newline='\n') as f:
            json.dump(model('simpleskills:item/grimoire_3d/' + name), f, indent=2)
            f.write('\n')
    with open(os.path.join(assets, 'items', 'spell_grimoire.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(item_definition(), f, indent=2)
        f.write('\n')
    print('ok')


if __name__ == '__main__':
    main(sys.argv[1])
