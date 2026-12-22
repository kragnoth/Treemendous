#!/usr/bin/env python3
"""Hand-drawn textures for what hangs under our leaves (block/PendantBlock): hazel and alder catkins, hemlock cones.

Usage: python3 draw_pendants.py --out <assets/treemendous>  -> textures/block/<name>.png, a cross block model, an
                                                              item model, the blockstate, items/<name>.json and names
       python3 draw_pendants.py --preview <png>             -> the textures side by side at 8x

Same pixel-map format as draw_foods.py. Everything hangs from the top edge: the block sits under a leaf.
"""
import argparse
import json
import os
import sys
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from draw_foods import hex_rgba  # noqa: E402

TEXTURES = {
    # male hazel catkins: pale yellow lambs' tails, loose and segmented, on short brown stalks
    'hazel_catkins': ({
        's': '#6b4a2b', 'o': '#7d7a2a', 'y': '#c9c25a', 'Y': '#e8e08a', 'g': '#a5a03e',
    }, [
        '...s....s....s..',
        '...s....s...s...',
        '..oYo..oYo..s...',
        '..yYg..yYg.oYo..',
        '..gyo..gyo.yYg..',
        '..oYo..oYo.gyo..',
        '..yYg..yYg.oYo..',
        '..gyo..gyo.yYg..',
        '..oYo..oYo.gyo..',
        '..yYg...yg.oYo..',
        '...yo...o..yYg..',
        '..oYo......gyo..',
        '...g.......oYo..',
        '............g...',
        '................',
        '................',
    ]),
    # alder: long purple-brown catkins and a pair of small dark woody cones from last year
    'alder_catkins': ({
        's': '#4a3020', 'o': '#4a2232', 'p': '#7a3a4e', 'P': '#a0566a', 'y': '#c8a050',
        'c': '#2e1d12', 'C': '#5a3a22', 'L': '#7d5634',
    }, [
        '..s.....s....s..',
        '..s.....s....s..',
        '.oPo...oPo...s..',
        '.pPy...pPy..cCc.',
        '.opo...opo..CLC.',
        '.oPo...oPo..cCc.',
        '.pPy...pPy...cs.',
        '.opo...opo....s.',
        '.oPo...oPo...cCc',
        '.pPy...pPy...CLC',
        '.opo...opo...cCc',
        '.oPo....Po....c.',
        '.pPy....o.......',
        '..po............',
        '..o.............',
        '................',
    ]),
    # silverbell: white bells on thin green stalks, flared at the mouth, faint pink in the shade
    'silverbells': ({
        's': '#6f8a4e', 'c': '#8fa868', 'w': '#fbf8f6', 'W': '#efe3e5', 'p': '#d9bfc7', 'y': '#e2b84e',
    }, [
        '...s......s.....',
        '...s......s..s..',
        '..ccc.....s..s..',
        '..wwW....ccc.s..',
        '..wwW....wwW.s..',
        '.wwwWp...wwWccc.',
        '.w.y.p..wwwWpwW.',
        '........w.y.pwW.',
        '............wwWp',
        '............w.yp',
        '................',
        '................',
        '................',
        '................',
        '................',
        '................',
    ]),
    # hemlock: small, slim, dull brown cones at the twig tips (bright round ones read as baubles on the tiers)
    'hemlock_cones': ({
        's': '#3e2a1a', 'o': '#2a1a0e', 'b': '#4e3520', 'B': '#634429', 'L': '#7a5838',
    }, [
        '...s........s...',
        '...s........s...',
        '..oLo......oLo..',
        '..bBb......bBb..',
        '..oLo......oLo..',
        '..bBb.......bo..',
        '...o............',
        '................',
        '................',
        '................',
        '................',
        '................',
        '................',
        '................',
        '................',
        '................',
    ]),
}

NAMES = {'hazel_catkins': 'Hazel Catkins', 'alder_catkins': 'Alder Catkins', 'hemlock_cones': 'Hemlock Cones', 'silverbells': 'Silverbells'}


def draw(name):
    palette, rows = TEXTURES[name]
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), name
    image = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.':
                image.putpixel((x, y), hex_rgba(palette[ch]))
    return image


def dump(path, obj):
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2); f.write('\n')


def write_assets(root):
    for folder in ('textures/block', 'models/block', 'models/item', 'blockstates', 'items'):
        os.makedirs(os.path.join(root, folder), exist_ok=True)
    lang_file = os.path.join(root, 'lang', 'en_us.json')
    lang = json.load(open(lang_file))
    for name in TEXTURES:
        draw(name).save(os.path.join(root, 'textures/block', f'{name}.png'))
        dump(os.path.join(root, 'models/block', f'{name}.json'), {'parent': 'minecraft:block/cross', 'textures': {'cross': f'treemendous:block/{name}'}})
        dump(os.path.join(root, 'models/item', f'{name}.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'treemendous:block/{name}'}})
        dump(os.path.join(root, 'blockstates', f'{name}.json'), {'variants': {'': {'model': f'treemendous:block/{name}'}}})
        dump(os.path.join(root, 'items', f'{name}.json'), {'model': {'type': 'minecraft:model', 'model': f'treemendous:item/{name}'}})
        lang[f'block.treemendous.{name}'] = NAMES[name]
    dump(lang_file, lang)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--out')
    parser.add_argument('--preview')
    args = parser.parse_args()
    if args.out:
        write_assets(args.out)
        print(f'{len(TEXTURES)} pendants')
    if args.preview:
        scale = 8
        sheet = Image.new('RGBA', (len(TEXTURES) * (16 * scale + 16) + 16, 16 * scale + 32), (120, 160, 220, 255))
        for i, name in enumerate(TEXTURES):
            sheet.alpha_composite(draw(name).resize((16 * scale, 16 * scale), Image.NEAREST), (16 + i * (16 * scale + 16), 16))
        sheet.save(args.preview)


if __name__ == '__main__':
    main()
