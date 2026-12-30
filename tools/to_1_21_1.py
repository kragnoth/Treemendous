#!/usr/bin/env python3
"""Rewrites src/main/resources from the 26.1.2 (main branch) format to 1.21.1, in place. Running it twice is harmless.

After merging main into this branch: take main's src/main/resources, then run  python3 tools/to_1_21_1.py
The generators in tools/ (gen_data.py, gen_styles.py, tools/art) still write the 26.1.2 format; run this after them.

What changes: shelves and pale oak go (1.21.1 has neither); recipe ingredients become objects; item definitions become
item models; the item atlas joins the block atlas; trees use dirt_provider; fallen trees use our own feature.
"""
import glob, json, os, re
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources')
A, D = os.path.join(ROOT, 'assets/treemendous'), os.path.join(ROOT, 'data')
GONE = re.compile(r'pale_oak|pale_garden|creaking|(?<![a-z])shelf(?![a-z])|_shelf|wooden_shelves')
DROP_FILES = ('data/minecraft/tags/entity_type/boat.json', 'data/minecraft/tags/block/replaceable_by_mushrooms.json',
              'data/neoforge/data_maps/block/strippables.json')  # stripping: registry/WoodSet.StrippableBlock


def load(p):
    with open(p, encoding='utf-8') as f: return json.load(f)


def save(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f: json.dump(o, f, indent=2, ensure_ascii=False); f.write('\n')


def prune(o):
    """The same JSON without anything that names a block 1.21.1 does not have."""
    if isinstance(o, dict): return {k: prune(v) for k, v in o.items() if not GONE.search(k) and not (isinstance(v, str) and GONE.search(v))}
    if isinstance(o, list):
        return [prune(v) for v in o if not (isinstance(v, str) and GONE.search(v)) and not (isinstance(v, dict) and any(isinstance(x, str) and GONE.search(x) for x in v.values()))]
    return o


def ingredient(x):
    if isinstance(x, list): return [ingredient(i) for i in x]
    if x == 'minecraft:iron_chain': x = 'minecraft:chain'  # its name before 1.21.9
    if isinstance(x, str): return {'tag': x[1:]} if x.startswith('#') else {'item': x}
    if x == {'item': 'minecraft:iron_chain'}: return ingredient(x['item'])
    return x


def recipe(r):
    if 'key' in r: r['key'] = {k: ingredient(v) for k, v in r['key'].items()}
    for k in ('ingredient', 'ingredients'):
        if k in r: r[k] = ingredient(r[k])
    return r


def feature(o):
    if isinstance(o, list): return [feature(v) for v in o]
    if not isinstance(o, dict): return o
    o = {k: feature(v) for k, v in o.items()}
    if o.get('type') == 'minecraft:fallen_tree': o['type'] = 'treemendous:fallen_tree'
    if o.get('type') == 'minecraft:attached_to_logs': o['type'] = 'treemendous:attached_to_logs'
    if 'below_trunk_provider' in o:  # vanilla places it unless the block is dirt already, which is what the rule said
        rules = o.pop('below_trunk_provider')['rules']
        o['dirt_provider'] = rules[0]['then']
    return o


def main():
    removed = 0
    for p in glob.glob(ROOT + '/**/*', recursive=True):
        rel = os.path.relpath(p, ROOT)
        if os.path.isfile(p) and (GONE.search(rel) or rel in DROP_FILES): os.remove(p); removed += 1

    for p in glob.glob(D + '/**/*.json', recursive=True) + glob.glob(ROOT + '/assets/**/*.json', recursive=True):
        rel, old = os.path.relpath(p, ROOT), load(p)
        new = prune(old)
        if rel.startswith('data/treemendous/recipe/'): new = recipe(new)
        if '/worldgen/' in rel and '/tags/' not in rel: new = feature(new)
        if rel == 'assets/treemendous/models/block/template_leaves_overlay.json':
            new['render_type'] = 'minecraft:cutout_mipped'  # else fast graphics draw the overlay's gaps black
        if new != old: save(p, new)

    # item definitions -> item models; tints are set in code (client/TreemendousClient)
    for p in glob.glob(A + '/items/*.json'):
        name, model = os.path.basename(p)[:-5], load(p)['model']
        assert model['type'] == 'minecraft:model', p
        if model['model'] != 'treemendous:item/' + name: save(f'{A}/models/item/{name}.json', {'parent': model['model']})
        else: assert os.path.exists(f'{A}/models/item/{name}.json'), p
        os.remove(p)
    if os.path.isdir(A + '/items'): os.rmdir(A + '/items')

    blocks, items = os.path.join(ROOT, 'assets/minecraft/atlases/blocks.json'), os.path.join(ROOT, 'assets/minecraft/atlases/items.json')
    if os.path.exists(items):
        save(blocks, {'sources': load(blocks)['sources'] + load(items)['sources']}); os.remove(items)
    for folder, _, files in os.walk(ROOT, topdown=False):
        if not os.listdir(folder): os.rmdir(folder)
    print('removed', removed, 'files')


if __name__ == '__main__': main()
