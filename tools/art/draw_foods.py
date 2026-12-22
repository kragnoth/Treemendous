#!/usr/bin/env python3
"""Hand-drawn 16x16 item icons for the tree foods.

Usage: python3 draw_foods.py --out <assets/treemendous>  -> textures/item/<food>.png, models/item/<food>.json,
                                                            items/<food>.json and the names in lang/en_us.json
       python3 draw_foods.py --preview <png> -> all icons side by side at 8x, for review

Each icon is a pixel map: one character per pixel, '.' is transparent, every other character is looked up in the
icon's palette. Light comes from the top left, like vanilla items: highlights there, shadow and a dark outline
bottom right.
"""
import argparse
import json
import os
from PIL import Image

ICONS = {
    # a hazelnut in its frilled green husk
    'hazelnut': ({
        'G': '#4f7d24', 'g': '#76a83a', 'h': '#a6cf5a', 'k': '#2f4f16',
        'o': '#3a220d', 'D': '#5e3816', 'b': '#8a5528', 'B': '#a86a33', 'L': '#c98b4c', 'W': '#e7b97a',
        'c': '#d8c08f', 'C': '#b89c68',
    }, [
        '................',
        '......k.........',
        '.....kgk..k.....',
        '....kghgkkgk....',
        '...kgGgghgGk....',
        '...kGgcCcgGgk...',
        '..kgGcccCcGgk...',
        '..koBLWLBBBok...',
        '..oBLWLBBbbDo...',
        '..oBLLBBbbbDo...',
        '..oBBBBbbbbDo...',
        '..oBBbbbbbDDo...',
        '...oBbbbbDDo....',
        '....oDbbDDo.....',
        '.....ooDoo......',
        '.......o........',
    ]),
    # two olives, one still green, under a pair of narrow leaves
    'olives': ({
        't': '#5a4a36', 'k': '#3f5138', 'l': '#6f855f', 'L': '#a3b48f',
        'o': '#2a2030', 'd': '#43364c', 'm': '#5d4c68', 'W': '#a08fae',
        'O': '#3d4a1c', 'g': '#65782e', 'G': '#879c42', 'Y': '#c0cf7c',
    }, [
        '................',
        '.........t......',
        '..kkk...tt.kkk..',
        '.kLLlkk.t.klLLk.',
        '..kllLlktkllLk..',
        '...kkklltllkk...',
        '......tktk......',
        '.....t...tt.....',
        '...OOO....oo....',
        '..OYGGO..oWmo...',
        '.OYGGggOoWmmdo..',
        '.OGGGggOommmdo..',
        '.OGGgggOommddo..',
        '..OgggO.omddo...',
        '...OOO...ooo....',
        '................',
    ]),
    # two sloes with their blue bloom, on a thorny twig
    'sloes': ({
        't': '#3d2a1c', 'T': '#5e4430',
        'o': '#140f24', 'b': '#2b2650', 'B': '#3e3a73', 'L': '#6c6aa6', 'W': '#a9a8d6',
    }, [
        '................',
        '..t.......t.....',
        '...t.....tT.....',
        '....tTtTTt..t...',
        '.....t.tT..t....',
        '......t..tt.....',
        '.....ooo..t.....',
        '....oLWLoooo....',
        '...oBLLBooLWLo..',
        '...oBBBbboLLBbo.',
        '...oBBbbboBBbbo.',
        '...obbbbboBbbbo.',
        '....obbbooBbbbo.',
        '.....ooo.obbbo..',
        '..........ooo...',
        '................',
    ]),
}


def hex_rgba(value):
    value = value.lstrip('#')
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


# Clusters are built from round berries, drawn back to front so nearer ones overlap: a stalk line from each berry to
# a shared point, then the berries. Sprite characters: o outline, L light, m mid, d dark.
BERRY4 = ['.oo.', 'oLmo', 'omdo', '.oo.']
BERRY3 = ['ooo', 'oLo', 'ooo']
BERRY5 = ['.ooo.', 'oLmmo', 'omLdo', 'omddo', '.ooo.']


def cluster(palette, stalk_top, berries, sprite, extra=()):
    rows = [['.'] * 16 for _ in range(16)]
    def put(x, y, ch):
        if 0 <= x < 16 and 0 <= y < 16 and ch != '.':
            rows[y][x] = ch
    for (bx, by) in berries:  # stalks first, so berries cover their ends
        cx, cy = bx + len(sprite[0]) // 2, by
        x0, y0 = stalk_top
        steps = max(abs(cx - x0), abs(cy - y0), 1)
        for i in range(steps + 1):
            put(round(x0 + (cx - x0) * i / steps), round(y0 + (cy - y0) * i / steps), 's')
    for (x, y, ch) in extra:
        put(x, y, ch)
    for (bx, by) in berries:
        for dy, line in enumerate(sprite):
            for dx, ch in enumerate(line):
                put(bx + dx, by + dy, ch)
    return palette, [''.join(r) for r in rows]


def elderberries():
    """A drooping umbel: red stalks fanning from one point into a dark dome of tiny berries, each a lit 2x2."""
    palette = {'s': '#a3304f', 'S': '#c74a6c', 'g': '#5c7d2e', 'o': '#1a0d20', 'm': '#4a2a5e', 'L': '#8a63a6'}
    rows = [['.'] * 16 for _ in range(16)]
    for y, (x0, x1) in zip(range(7, 15), [(2, 13), (1, 14), (1, 14), (1, 14), (2, 13), (3, 12), (5, 10), (7, 8)]):
        for x in range(x0, x1 + 1):
            rows[y][x] = 'o'
    for y, xs in [(7, (3, 6, 9, 12)), (9, (2, 5, 8, 11)), (11, (3, 6, 9, 12)), (13, (6,))]:
        for x in xs:
            if rows[y][x] == 'o' and rows[y][x + 1] == 'o':
                rows[y][x], rows[y][x + 1] = 'L', 'm'
                if y + 1 < 16 and rows[y + 1][x] == 'o':
                    rows[y + 1][x] = 'm'
    for x, y, ch in [(7, 0, 'g'), (8, 0, 'g'), (7, 1, 's'), (7, 2, 'S'), (7, 3, 's'), (6, 4, 's'), (8, 4, 's'),
                     (5, 5, 's'), (7, 5, 'S'), (9, 5, 's'), (3, 6, 's'), (4, 6, 's'), (7, 6, 's'), (10, 6, 's'), (11, 6, 's')]:
        rows[y][x] = ch
    return palette, [''.join(r) for r in rows]


ICONS['elderberries'] = elderberries()
ICONS['rowan_berries'] = cluster(
    {'s': '#6b4423', 'k': '#2e4f16', 'G': '#73a83a', 'g': '#4d7a26',
     'o': '#5a1407', 'L': '#ffa25e', 'm': '#e04a1f', 'd': '#a32a12'},
    (10, 3), [(2, 7), (6, 6), (10, 7), (4, 10), (8, 10), (12, 10), (6, 12)],
    BERRY4, extra=[(11, 0, 'k'), (12, 0, 'G'), (13, 0, 'k'), (11, 1, 'k'), (12, 1, 'G'), (13, 1, 'g'), (14, 1, 'k'),
                   (10, 2, 'k'), (11, 2, 'g'), (12, 2, 'k')])
ICONS['banyan_fig'] = (
    # a pair of ripe figs sitting right on the twig, as banyan figs grow: round, scarlet, pale speckles
    {'t': '#5e4430', 'T': '#7d5d42', 'o': '#4a0e14', 'd': '#9c1f22', 'm': '#d23a30', 'L': '#ff7f63', 'W': '#ffc2a8', 'y': '#f2a07a'},
    [
        '................',
        '.t..............',
        '..tT............',
        '...tTtTtTtTtTt..',
        '....t..t....t...',
        '...oooo.....t...',
        '..oLWLmo..oooo..',
        '.oLWmmmdooLWLmo.',
        '.oLmmymdoLWmmmdo',
        '.ommmmmdoLmmymdo',
        '.oymmmddommmmmdo',
        '..odmddo.ommmddo',
        '...oood..oddddo.',
        '....oo....oood..',
        '...........oo...',
        '................',
    ])


def draw(name):
    palette, rows = ICONS[name]
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), name
    image = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.':
                image.putpixel((x, y), hex_rgba(palette[ch]))
    return image


NAMES = {'hazelnut': 'Hazelnut', 'sloes': 'Sloes', 'olives': 'Olives', 'elderberries': 'Elderberries', 'rowan_berries': 'Rowan Berries',
         'banyan_fig': 'Banyan Fig'}


def write_assets(root):
    for folder in ('textures/item', 'models/item', 'items'):
        os.makedirs(os.path.join(root, folder), exist_ok=True)
    lang_file = os.path.join(root, 'lang', 'en_us.json')
    lang = json.load(open(lang_file))
    for name in ICONS:
        draw(name).save(os.path.join(root, 'textures/item', f'{name}.png'))
        with open(os.path.join(root, 'models/item', f'{name}.json'), 'w') as f:
            json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'treemendous:item/{name}'}}, f, indent=2); f.write('\n')
        with open(os.path.join(root, 'items', f'{name}.json'), 'w') as f:
            json.dump({'model': {'type': 'minecraft:model', 'model': f'treemendous:item/{name}'}}, f, indent=2); f.write('\n')
        lang[f'item.treemendous.{name}'] = NAMES[name]
    with open(lang_file, 'w') as f:
        json.dump(lang, f, indent=2, ensure_ascii=False); f.write('\n')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--out')
    parser.add_argument('--preview')
    args = parser.parse_args()
    if args.out:
        write_assets(args.out)
        print(f'{len(ICONS)} food items')
    if args.preview:
        scale = 8
        sheet = Image.new('RGBA', (len(ICONS) * (16 * scale + 16) + 16, 16 * scale + 32), (139, 139, 139, 255))
        for i, name in enumerate(ICONS):
            sheet.alpha_composite(draw(name).resize((16 * scale, 16 * scale), Image.NEAREST), (16 + i * (16 * scale + 16), 16))
        sheet.save(args.preview)


if __name__ == '__main__':
    main()
