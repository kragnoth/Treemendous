#!/usr/bin/env python3
"""Assets and data for every vanilla door/trapdoor design in every wood. gen_data.py runs this last; to run it alone:
python3 tools/gen_styles.py --vanilla <extracted 26.1.2 jar>
Only adds: vanilla recipes and items are never replaced. Textures are not generated here; WoodStyleSprites makes them in game."""
import argparse, glob, json, os, re, shutil
ap = argparse.ArgumentParser(); ap.add_argument('--vanilla', required=True); a = ap.parse_args()
M = 'treemendous'; R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources')
A = f'{R}/assets/{M}'; D = f'{R}/data'; VA = f'{a.vanilla}/assets/minecraft'; VD = f'{a.vanilla}/data/minecraft'
DESIGNS = 'oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak bamboo crimson warped'.split()
OURS = 'alder ash aspen banyan blackthorn cedar ebony elder hazel hemlock ironwood olive poplar rowan silverbell willow yew'.split()
FIREPROOF = ('crimson', 'warped'); KINDS = ('door', 'trapdoor')
def w(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f: json.dump(o, f, separators=(',', ':')); f.write('\n')
def merge(p, values):
    v = json.load(open(p))['values'] if os.path.exists(p) else []
    w(p, {'values': v + [x for x in values if x not in v]})
title = lambda s: s.replace('_', ' ').title()
# start clean so removed combinations do not linger
for p in glob.glob(f'{R}/**/*_style_*door*.json', recursive=True): os.remove(p)
shutil.rmtree(f'{D}/{M}/recipe/restyle', ignore_errors=True)
lang = json.load(open(f'{A}/lang/en_us.json')); lang = {k: v for k, v in lang.items() if '_style_' not in k}
lang['tooltip.treemendous.variants'] = 'Hold Shift to see all %s woods'
woods = [(x, 'minecraft') for x in DESIGNS] + [(x, M) for x in OURS]
own = lambda wood, ns, design: design == (wood if ns == 'minecraft' else 'oak')   # the wood's normal door
def item(wood, ns, design, kind): return f'{ns}:{wood}_{kind}' if own(wood, ns, design) else f'{M}:{wood}_{design}_style_{kind}'
made = {k: [] for k in KINDS}
for kind in KINDS:
    for design in DESIGNS:
        src = f'{design}_{kind}'
        models = {f: open(f'{VA}/models/{f}.json').read() for f in [f'block/{os.path.basename(p)[:-5]}' for p in glob.glob(f'{VA}/models/block/{src}_*.json')] + ([f'item/{src}'] if kind == 'door' else [])}
        state = open(f'{VA}/blockstates/{src}.json').read(); idef = open(f'{VA}/items/{src}.json').read(); loot = open(f'{VD}/loot_table/blocks/{src}.json').read()
        for wood, ns in woods:
            if own(wood, ns, design): continue
            name = f'{wood}_{design}_style_{kind}'; made[kind].append((wood, name))
            ids = lambda t: re.sub(rf'minecraft:(block/|item/|blocks/)?{src}(?=[_"])', rf'{M}:\g<1>{name}', t)
            def tex(t): return re.sub(rf'minecraft:(block|item)/{src}', rf'{M}:\1/styled/{wood}/{src}', t)
            w(f'{A}/blockstates/{name}.json', json.loads(ids(state))); w(f'{A}/items/{name}.json', json.loads(ids(idef)))
            for f, t in models.items(): w(f'{A}/models/{f.replace(src, name)}.json', json.loads(tex(t)))
            w(f'{D}/{M}/loot_table/blocks/{name}.json', json.loads(ids(loot)))
            lang[f'block.{M}.{name}'] = f'{title(design)}-Style {title(wood)} {title(kind)}'
    # one tag per design (JEI shows it as the page of all woods) and one per wood (the stonecutter input)
    for design in DESIGNS:
        w(f'{D}/{M}/tags/item/{kind}_designs/{design}.json', {'values': [f'minecraft:{design}_{kind}'] + [item(x, ns, design, kind) for x, ns in woods if (x, ns) != (design, 'minecraft')]})
        lang[f'tag.item.{M}.{kind}_designs.{design}'] = f'{title(design)} {title(kind)} Design'
    for wood, ns in woods:
        w(f'{D}/{M}/tags/item/{wood}_{kind}s.json', {'values': [item(wood, ns, d, kind) for d in DESIGNS]})
        lang[f'tag.item.{M}.{wood}_{kind}s'] = f'{title(wood)} {title(kind)}s'
        for d in DESIGNS:
            w(f'{D}/{M}/recipe/restyle/{wood}_{kind}_to_{d}.json', {'neoforge:conditions': [{'type': f'{M}:config', 'switch': f'{kind}Styles'}], 'type': 'minecraft:stonecutting', 'ingredient': f'#{M}:{wood}_{kind}s', 'result': {'id': item(wood, ns, d, kind), 'count': 1}})
    names = [f'{M}:{n}' for _, n in made[kind]]
    for t in ('block', 'item'): merge(f'{D}/minecraft/tags/{t}/wooden_{kind}s.json', names)
    merge(f'{D}/minecraft/tags/item/non_flammable_wood.json', [f'{M}:{n}' for x, n in made[kind] if x in FIREPROOF])
    # only ever our own items; other mods' and vanilla's stay visible
    merge(f'{D}/c/tags/item/hidden_from_recipe_viewers.json', names + [f'{M}:{x}_{kind}' for x in OURS])
planks = {x: f'{ns}:block/{x}_planks' for x, ns in woods}
for atlas, folder, parts in (('blocks', 'block', ('door_top', 'door_bottom', 'trapdoor')), ('items', 'item', ('door',))):
    w(f'{R}/assets/minecraft/atlases/{atlas}.json', {'sources': [{'type': f'{M}:wood_styles', 'designs': [{'planks': planks[d], 'textures': [f'minecraft:{folder}/{d}_{p}' for p in parts]} for d in DESIGNS], 'woods': planks}]
        # twigs of other mods' woods, drawn at load by client/ModdedTwigSprites
        + ([{'type': f'{M}:modded_twigs'}] if atlas == 'blocks' else [])})
with open(f'{A}/lang/en_us.json', 'w') as f: json.dump(lang, f, indent=2, ensure_ascii=False); f.write('\n')
print({k: len(v) for k, v in made.items()}, 'styled blocks')
