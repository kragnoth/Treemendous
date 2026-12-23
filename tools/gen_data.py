#!/usr/bin/env python3
"""Generates everything under src/main/resources/data (recipes, loot, tags, data maps, worldgen).
Usage: python3 tools/gen_data.py --vanilla <extracted 26.1.2 jar, containing data/minecraft>
Recipes, loot and tags are derived from vanilla's oak files so they stay in step with the game version."""
import argparse, glob, json, os, re, shutil
ap = argparse.ArgumentParser(); ap.add_argument('--vanilla', required=True); a = ap.parse_args()
M = 'treemendous'; ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources')
D = os.path.join(ROOT, 'data'); V = os.path.join(a.vanilla, 'data/minecraft')
WOODS = 'alder ash aspen banyan blackthorn cedar ebony elder hazel hemlock ironwood olive poplar rowan silverbell willow yew'.split()
VANILLA = 'oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak'.split()
PARTS = 'planks log wood slab stairs fence fence_gate door trapdoor button pressure_plate sign wall_sign hanging_sign wall_hanging_sign shelf leaves sapling boat chest_boat logs'.split()
OAK = re.compile(r'minecraft:((?:[a-z_]+/)*)(stripped_|potted_)?oak_(%s)(?![a-z_])' % '|'.join(sorted(PARTS, key=len, reverse=True)))
def w(path, o):
    p = os.path.join(D, path); os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f: json.dump(o, f, indent=2); f.write('\n')
def swap(text, wood): return OAK.sub(lambda m: f'{M}:{m[1]}{m[2] or ""}{wood}_{m[3]}', text)
shutil.rmtree(D, ignore_errors=True)

# ---- recipes, their unlock advancements, and loot, from oak
n = 0
for folder in ('recipe', 'advancement/recipes', 'loot_table/blocks'):
    for f in sorted(glob.glob(f'{V}/{folder}/**/*.json', recursive=True)):
        base = os.path.basename(f)[:-5]
        m = re.fullmatch(r'(stripped_|potted_)?oak_(%s)' % '|'.join(PARTS), base)
        if not m: continue
        text = open(f).read()
        for wood in WOODS:
            t = swap(text, wood)
            assert not re.search(r'minecraft:[a-z_/]*(?<!dark_)(?<!pale_)oak_', t), (f, re.findall(r'minecraft:[a-z_/]*oak_[a-z_]*', t))
            w(f'{M}/{os.path.relpath(os.path.dirname(f), V)}/{base.replace("oak_", wood + "_")}.json', json.loads(t)); n += 1
# oak leaves also drop apples; ours drop their own fruit instead (or nothing), like apples but more often: these are
# the trees people gather from. Items: registry/ModFoods.java.
FRUIT = {'hazel': 'hazelnut', 'elder': 'elderberries', 'rowan': 'rowan_berries', 'blackthorn': 'sloes', 'banyan': 'banyan_fig', 'olive': 'olives'}
for wood in WOODS:
    p = f'{M}/loot_table/blocks/{wood}_leaves.json'; o = json.load(open(os.path.join(D, p)))
    apple = [q for q in o['pools'] if 'minecraft:apple' in json.dumps(q)]
    o['pools'] = [q for q in o['pools'] if q not in apple]
    if wood in FRUIT:
        fruit = json.loads(json.dumps(apple[0]).replace('minecraft:apple', f'{M}:{FRUIT[wood]}'))
        for c in fruit['entries'][0]['conditions']:
            if c['condition'] == 'minecraft:table_bonus': c['chances'] = [0.03, 0.035, 0.04, 0.05, 0.08]
        fruit['entries'][0]['conditions'].insert(0, {'condition': f'{M}:config', 'switch': 'fruit'})
        o['pools'].append(fruit)
    w(p, o)

# ---- branches: always the wood's own log, so no new items pile up. Twigs need shears.
def pool(item): return {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': item}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]}
vine = open(f'{V}/loot_table/blocks/vine.json').read()
ON = lambda switch: {'neoforge:conditions': [{'type': f'{M}:config', 'switch': switch}]}   # see Config.java
allw = [(x, M) for x in WOODS] + [(x, 'minecraft') for x in VANILLA]
for wood, ns in allw:
    for b in ('branch', 'leafy_branch'): w(f'{M}/loot_table/blocks/{wood}_{b}.json', pool(f'{ns}:{wood}_log'))
    w(f'{M}/loot_table/blocks/{wood}_twigs.json', json.loads(vine.replace('minecraft:blocks/vine', f'{M}:blocks/{wood}_twigs').replace('"minecraft:vine"', f'"{M}:{wood}_twigs"')))
    # one log makes one branch and one branch drops one log: decorating is free, duping is impossible
    w(f'{M}/recipe/{wood}_branch.json', {**ON('branchRecipes'), 'type': 'minecraft:stonecutting', 'ingredient': f'{ns}:{wood}_log', 'result': {'id': f'{M}:{wood}_branch', 'count': 1}})
    w(f'{M}/recipe/{wood}_leafy_branch.json', {**ON('branchRecipes'), 'type': 'minecraft:crafting_shapeless', 'category': 'building', 'ingredients': [f'{M}:{wood}_branch', f'{ns}:{wood}_leaves'], 'result': {'id': f'{M}:{wood}_leafy_branch', 'count': 1}})

# ---- tags: wherever vanilla lists oak, list ours
tags = {}
def tag(path, *values): tags.setdefault(path, []).extend(v for v in values if v not in tags.get(path, []))
for f in sorted(glob.glob(f'{V}/tags/**/*.json', recursive=True)):
    rel = os.path.relpath(f, V)
    if not rel.startswith(('tags/block/', 'tags/item/', 'tags/entity_type/')) or rel.endswith('/oak_logs.json'): continue  # oak_logs would make our logs craft oak planks
    for v in json.load(open(f))['values']:
        v = v if isinstance(v, str) else v['id']
        if OAK.fullmatch(v.lstrip('#')):
            for wood in WOODS: tag('minecraft/' + rel, ('#' if v[0] == '#' else '') + swap(v.lstrip('#'), wood))
for kind in ('block', 'item'):
    for wood in WOODS: tag(f'{M}/tags/{kind}/{wood}_logs.json', *[f'{M}:{x}' for x in (f'{wood}_log', f'{wood}_wood', f'stripped_{wood}_log', f'stripped_{wood}_wood')])
B = [f'{M}:{x}_branch' for x, _ in allw]; L = [f'{M}:{x}_leafy_branch' for x, _ in allw]; T = [f'{M}:{x}_twigs' for x, _ in allw]
tag(f'{M}/tags/block/branches.json', *B, *L)
ROOTS = [f'{M}:{x}_root' for x in ('alder', 'willow')]   # with the branches, so tree fellers count them as part of the tree
for x in ('alder', 'willow'): w(f'{M}/loot_table/blocks/{x}_root.json', pool(f'{M}:{x}_log'))
tag(f'{M}/tags/block/branches.json', *ROOTS); tag('timber/tags/block/branches.json', *ROOTS)
tag('minecraft/tags/block/logs_that_burn.json', f'#{M}:branches')   # block tag only: tree fellers see them, recipes do not
# also in each wood's own _logs block tag: Tree Harvester otherwise pairs branch and log by translated name
# except pale oak: a creaking heart reads the axis of anything in #pale_oak_logs next to it, and branches have none
for x, ns in allw:
    if x != 'pale_oak': tag(f'{ns}/tags/block/{x}_logs.json', f'{M}:{x}_branch', f'{M}:{x}_leafy_branch')
tag('timber/tags/block/branches.json', *B, *L)   # Profet's Timber: lets whole limbs fall with our trunks
# not in #minecraft:leaves: a block that is both leaves and logs has leaf distance 0, and worldgen that copies the
# distance of leaves it replaces (Thaumaturge) crashes on it. So join the tags that include #leaves one by one.
tag(f'{M}/tags/block/leafy_branches.json', *L)
for t in ('mineable/hoe', 'sword_efficient', 'replaceable_by_trees', 'replaceable_by_mushrooms'):
    tag(f'minecraft/tags/block/{t}.json', f'#{M}:leafy_branches')
tag('minecraft/tags/block/mineable/hoe.json', *T)
tag('minecraft/tags/block/sword_efficient.json', *T)
# pendants (catkins, cones): like twigs, shears to keep them, and nothing stops a tree growing through them
PEND = [f'{M}:{x}' for x in ('hazel_catkins', 'alder_catkins', 'hemlock_cones', 'silverbells')]
# Profet's Timber: a branch above these is not another tree's trunk, and a falling tree sweeps through them as through leaves
tag('timber/tags/block/passable.json', *L, *T, *PEND)
for x in PEND:
    w(f'{M}/loot_table/blocks/{x.split(":")[1]}.json', json.loads(vine.replace('minecraft:blocks/vine', f'{M}:blocks/{x.split(":")[1]}').replace('"minecraft:vine"', f'"{x}"')))
tag('minecraft/tags/block/mineable/hoe.json', *PEND)
tag('minecraft/tags/block/sword_efficient.json', *PEND)
tag('minecraft/tags/block/replaceable_by_trees.json', *PEND)
tag('minecraft/tags/block/replaceable_by_trees.json', *T)
tag('c/tags/item/foods.json', *[f'{M}:{x}' for x in FRUIT.values()])
tag('c/tags/item/foods/berry.json', f'{M}:elderberries', f'{M}:rowan_berries', f'{M}:sloes')
tag('c/tags/item/foods/fruit.json', f'{M}:banyan_fig', f'{M}:olives')   # like leaves: twigs must not stop saplings or worldgen trees growing
for p, v in tags.items(): w(p, {'values': v})
w(f'{M}/tags/worldgen/biome/no_climate_trees.json', {'values': ['minecraft:mushroom_fields', 'minecraft:meadow', 'minecraft:deep_dark', 'minecraft:pale_garden', '#minecraft:is_ocean', '#minecraft:is_beach',
    '#minecraft:is_badlands']})  # badlands share savanna's climate numbers, but a banyan among badlands oaks is not real

# ---- NeoForge data maps
strip, comp = {}, {}
for x in WOODS:
    strip[f'{M}:{x}_log'] = {'stripped_block': f'{M}:stripped_{x}_log'}; strip[f'{M}:{x}_wood'] = {'stripped_block': f'{M}:stripped_{x}_wood'}
    comp[f'{M}:{x}_leaves'] = comp[f'{M}:{x}_sapling'] = {'chance': 0.3}
for x, _ in allw: comp[f'{M}:{x}_twigs'] = {'chance': 0.3}
w('neoforge/data_maps/block/strippables.json', {'values': strip}); w('neoforge/data_maps/item/compostables.json', {'values': comp})

# ---- tree shapes
u = lambda lo, hi: lo if lo == hi else {'type': 'minecraft:uniform', 'min_inclusive': lo, 'max_inclusive': hi}
oak = json.load(open(f'{V}/worldgen/configured_feature/oak.json'))
def tree(wood, h, foliage, limbs=(0, 0), length=(1, 1), start=.6, rise=.8, width=1, stems=1, clear=(1, 0, 1)):
    st = lambda b, p: {'type': 'minecraft:simple_state_provider', 'state': {'Name': f'{M}:{wood}_{b}', 'Properties': p}}
    w(f'{M}/worldgen/configured_feature/{wood}.json', {'type': 'minecraft:tree', 'config': {
        'below_trunk_provider': oak['config']['below_trunk_provider'], 'decorators': [], 'ignore_vines': True,
        'foliage_placer': foliage, 'foliage_provider': st('leaves', {'distance': '7', 'persistent': 'false', 'waterlogged': 'false'}),
        'minimum_size': {'type': 'minecraft:two_layers_feature_size', 'limit': clear[0], 'lower_size': clear[1], 'upper_size': clear[2]},
        'trunk_placer': {'type': f'{M}:limbed_trunk_placer', 'base_height': h[0], 'height_rand_a': h[1], 'height_rand_b': h[2], 'width': width, 'stems': stems,
                         'limbs': {'count': u(*limbs), 'length': u(*length), 'start': start, 'rise': rise}},
        'trunk_provider': st('log', {'axis': 'y'})}})
def blob(r, height, up=1, rough=.3, droop=0, drop=0):
    return {'type': f'{M}:ellipsoid_foliage_placer', 'radius': u(*r), 'offset': up, 'height': height, 'roughness': rough, 'droop_chance': droop, 'droop_length': drop}
tree('alder', (8, 2, 1), blob((2, 2), 9, 1, .4))
tree('ash', (9, 2, 1), blob((2, 3), 4, 2, .4), (3, 4), (3, 4), .6, .9)
tree('aspen', (10, 3, 2), blob((1, 2), 6, 2, .4), (2, 3), (1, 2), .75, .8)
tree('banyan', (7, 1, 0), blob((3, 3), 3, 1, .3), (6, 7), (4, 5), .7, .4, width=2)
tree('blackthorn', (2, 1, 0), blob((1, 2), 3, 1, .5), (3, 4), (2, 3), .5, .9)
tree('cedar', (11, 3, 2), blob((2, 2), 2, 1, .35), (9, 11), (2, 3), .4, 0)
tree('ebony', (9, 3, 1), blob((2, 3), 4, 2, .15), (3, 4), (2, 2), .8, .6)
tree('elder', (3, 1, 0), blob((2, 2), 3, 1, .45), (3, 4), (2, 2), .6, 1)
tree('hazel', (4, 1, 1), blob((2, 2), 4, 1, .4), stems=3)
tree('hemlock', (11, 4, 2), {'type': 'minecraft:spruce_foliage_placer', 'radius': u(3, 4), 'offset': u(0, 2), 'trunk_height': u(2, 3)}, clear=(2, 0, 2))
tree('ironwood', (8, 2, 1), blob((2, 3), 3, 1, .3), (4, 5), (3, 3), .6, .5)
tree('olive', (3, 1, 0), blob((2, 3), 3, 1, .45), (3, 5), (2, 3), .5, .7)
tree('poplar', (13, 4, 2), blob((1, 2), 13, 2, .3))
tree('rowan', (5, 2, 0), blob((2, 2), 3, 1, .5), (3, 4), (2, 2), .7, 1)
tree('silverbell', (5, 2, 0), blob((2, 3), 3, 1, .4), (3, 4), (2, 3), .5, .8)
tree('willow', (7, 2, 0), blob((2, 3), 3, 1, .3, .5, 4), (4, 5), (3, 3), .6, .7)
tree('yew', (6, 1, 0), blob((2, 3), 4, 2, .25), (4, 5), (3, 3), .45, .7, width=2)

# ---- where they grow. Ours only mix into existing woodland: see ClimateTreesFeature. Under full canopy each of
# the 4 attempts per chunk succeeds 60% of the time, before the climate match: a forest's ~10 vanilla trees get 1-2 of ours.
# temperature: vanilla scale (snowy 0, taiga .25, plains .8, savanna/desert 2). wetness: 0-1.
# Cold end, as in the boreal and subalpine zone: mountain hemlock on snowy slopes (grove), rowan to the Arctic
# (grove, snowy taiga; lowland too, so its altitude band starts at sea level), grey and green alder by water.
# Hot end: banyan, and ebony, which in Sri Lanka and south India also grows in dry forest (savanna).
# wade: how deep a water the tree may stand in, like vanilla's swamp oaks (2). The shared placement below lets anything
# up to 2 deep through, so every species filters for itself. A wading tree scans down through the water to the bed
# (not the OCEAN_FLOOR heightmap: leaves block it, so under a canopy it would plant the tree on the leaves).
# snow: may also stand on snow blocks and powder snow, as vanilla's grove spruces do (placed_feature/spruce_on_snow):
# climb out of powder snow first. A sapling would not survive there, but a grown tree does.
# ---- fallen trees: a stump and a log lying beside it, like vanilla's fallen_<wood>_tree. Shrubs (hazel, elder,
# blackthorn) do not fall. Vanilla gives its fallen trees ~1.25% of picks; ours are a small share of the trees, so at
# that rate nobody would meet one: FALLEN of our picks lie on the ground instead.
FALLEN = .08
MUSHROOMS = {'type': 'minecraft:attached_to_logs', 'block_provider': {'type': 'minecraft:weighted_state_provider', 'entries': [
    {'data': {'Name': 'minecraft:red_mushroom'}, 'weight': 2}, {'data': {'Name': 'minecraft:brown_mushroom'}, 'weight': 1}]},
    'directions': ['up'], 'probability': 0.1}
FALLEN_LENGTH = {'alder': (5, 8), 'ash': (6, 9), 'aspen': (7, 11), 'ironwood': (5, 8), 'silverbell': (4, 6), 'banyan': (5, 8), 'cedar': (7, 11), 'ebony': (6, 9), 'hemlock': (7, 12),
    'poplar': (8, 12), 'rowan': (4, 6), 'willow': (5, 7), 'yew': (4, 6)}
VINY = {'alder', 'banyan', 'ebony', 'willow'}   # damp and tropical: the stump grows vines, as vanilla's jungle one does
for wood, (lo, hi) in FALLEN_LENGTH.items():
    w(f'{M}/worldgen/configured_feature/fallen_{wood}.json', {'type': 'minecraft:fallen_tree', 'config': {
        'trunk_provider': {'type': 'minecraft:simple_state_provider', 'state': {'Name': f'{M}:{wood}_log', 'Properties': {'axis': 'y'}}},
        'log_length': {'type': 'minecraft:uniform', 'min_inclusive': lo, 'max_inclusive': hi},
        'stump_decorators': [{'type': 'minecraft:trunk_vine'}] if wood in VINY else [], 'log_decorators': [MUSHROOMS]}})

def standing_or_fallen(wood):
    if wood not in FALLEN_LENGTH: return f'{M}:{wood}'
    return {'type': f'{M}:fallen_or_standing', 'config': {'standing': f'{M}:{wood}', 'fallen': f'{M}:fallen_{wood}', 'fallen_chance': FALLEN}}

def sp(wood, t, wet, near=0, weight=1, alt=None, wade=0, snow=False):
    survives = {'type': 'minecraft:would_survive', 'state': {'Name': f'{M}:{wood}_sapling', 'Properties': {'stage': '0'}}}
    if snow: survives = {'type': 'minecraft:any_of', 'predicates': [survives, {'type': 'minecraft:matching_blocks',
        'blocks': ['minecraft:snow_block', 'minecraft:powder_snow'], 'offset': [0, -1, 0]}]}
    where = [{'type': 'minecraft:surface_water_depth_filter', 'max_water_depth': wade}]
    if wade: where.append({'type': 'minecraft:environment_scan', 'direction_of_search': 'down', 'max_steps': wade + 1,
        'target_condition': survives, 'allowed_search_condition': {'type': 'minecraft:replaceable'}})
    else:
        if snow: where.append({'type': 'minecraft:environment_scan', 'direction_of_search': 'up', 'max_steps': 8,
            'target_condition': {'type': 'minecraft:not', 'predicate': {'type': 'minecraft:matching_blocks', 'blocks': 'minecraft:powder_snow'}}})
        where.append({'type': 'minecraft:block_predicate_filter', 'predicate': survives})
    o = {'name': wood, 'feature': {'feature': standing_or_fallen(wood), 'placement': where}, 'temperature': [float(x) for x in t], 'wetness': [float(x) for x in wet], 'near_water': near, 'weight': weight}
    if alt: o['altitude'] = [float(x) for x in alt]
    return o
w(f'{M}/worldgen/configured_feature/climate_trees.json', {'type': f'{M}:climate_trees', 'config': {'density': 0.6, 'excluded_biomes': f'#{M}:no_climate_trees', 'species': [
    sp('hemlock', (-.6, .45), (.4, 1), weight=1.2, snow=True), sp('cedar', (.2, .6), (.35, .75)), sp('yew', (.2, .7), (.55, 1), weight=.4),
    sp('rowan', (-.6, .6), (.35, .9), weight=.7, alt=(60, 220), snow=True), sp('alder', (-.5, .85), (.5, 1), .85, 1.5, wade=2), sp('willow', (.5, .95), (.5, 1), .95, 2, wade=2),
    sp('ash', (.4, .85), (.45, .85)), sp('hazel', (.45, .85), (.4, .8), weight=.9), sp('elder', (.5, .9), (.4, .85), weight=.6),
    sp('blackthorn', (.5, 1), (.25, .5), weight=.8), sp('poplar', (.3, .85), (.3, .65), .3, .7), sp('ebony', (.9, 2.0), (.15, 1)),
    # aspen: the cool, not too wet belt below the taiga; ironwood: warm damp woods into the jungle; olive: hot and dry
    # (savanna edge, warm dry plains); silverbell: an understorey tree of damp temperate woods
    sp('aspen', (.0, .6), (.3, .75)), sp('ironwood', (.65, .95), (.5, 1), weight=.7), sp('olive', (.85, 2.0), (.05, .4), weight=.8),
    sp('silverbell', (.5, .85), (.55, .95), weight=.6),
    # Ficus benghalensis: frost-free India, monsoon forest to dry plains, so jungle (.95) to savanna (2.0, wetness 0-.4)
    sp('banyan', (.9, 2.0), (.2, 1), weight=.5)]}})
w(f'{M}/worldgen/placed_feature/climate_trees.json', {'feature': f'{M}:climate_trees', 'placement': [{'type': 'minecraft:count', 'count': 4}, {'type': 'minecraft:in_square'},
    {'type': 'minecraft:surface_water_depth_filter', 'max_water_depth': 2}, {'type': 'minecraft:heightmap', 'heightmap': 'MOTION_BLOCKING_NO_LEAVES'}]})
# Dynamic Trees strips tree features from vanilla biomes; this keeps ours
w('dynamictrees/tags/worldgen/placed_feature/feature_canceller_exclusions.json', {'values': [f'{M}:climate_trees']})
w(f'{M}/neoforge/biome_modifier/climate_trees.json', {'type': 'neoforge:add_features', 'biomes': '#c:is_overworld', 'features': f'{M}:climate_trees', 'step': 'vegetal_decoration'})
print(n, 'derived files;', len(tags), 'tags')

# ---- doors and trapdoors in every design; merges into the tags written above
import subprocess, sys
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gen_styles.py'), '--vanilla', a.vanilla], check=True)
