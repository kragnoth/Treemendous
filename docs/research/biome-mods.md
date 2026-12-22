# Biome-mod survey for Treemendous auto-compat

Collected 2026-12-21. "Source" = read in the public repo at the branch named. "Unverified" = not seen in source or on a store page I could open.

## Overview

"Caught" = a mixin in `TreeFeature.place`, after decorators, sees the tree's log and leaf sets.

| Mod | 1.21.1 | 26.1.x | Blocks | Tree route | Caught? |
|---|---|---|---|---|---|
| Biomes O' Plenty | yes (branch) | yes (branch 26.1.2) | 14 woods | `BOPTreeFeature extends TreeFeature` | **Yes, all** |
| Oh The Biomes We've Gone | yes (branch) | in progress (`26.1.2-Update`) | 27 woods | Oh The Trees You'll Grow NBT features | **No** (282 features) |
| Oh The Trees You'll Grow (library) | yes | yes | none | `Feature`, structure NBT | **No**, one hook fixes it |
| Regions Unexplored | yes (branch 21.1) | in progress (`26.1-indev`); Modrinth lists 26.1.x | 22 tree logs | about 2/3 `minecraft:tree`, rest raw `Feature` | **Partly** |
| Nature's Spirit | yes (dev) | no branch found | 17 woods | `minecraft:tree` + own placers | **Yes**, except joshua |
| Terralith | repo stops at 1.20 | unverified | none | `minecraft:tree` JSON | Yes (from 1.20 source) |
| Geophilic | unverified | yes (store page) | none | `minecraft:tree` JSON | Yes |
| WWOO | unverified | yes (store page) | none | source not available | Unverified |
| Tectonic | - | - | none | no trees at all | n/a |
| Environmental | yes | no branch | 5 woods | `BlueprintTreeFeature` | **No** |
| Atmospheric | yes | no branch | 8 woods | `BlueprintTreeFeature` | **No** |
| Autumnity | yes | no branch | 1 wood | `BlueprintTreeFeature` | **No** |
| Upgrade Aquatic | yes | no branch | river, driftwood | `BlueprintTreeFeature` | **No** |
| Let's Do BloomingNature | yes | no branch | 10 woods | `minecraft:tree` + own placers | **Yes** |
| Let's Do Meadow / Vinery | yes | no branch | 2 / 2 woods | `minecraft:tree` | **Yes** |
| Wilder Wild | yes | yes | 5 woods + hollowed logs | `TrunkPlacer`/`FoliagePlacer` subclasses | Likely, not traced |
| Twilight Forest | yes | yes | about 10 woods | placers, plus structure-piece hollow trees | **Partly**: canopy/mega, dark, mining, time, winter trees are raw features |
| Quark | 1.21.1/dev | no branch found | ancient, 5 blossoms | `minecraft:tree` | Yes |
| Traverse | 1.21 | yes (26.1) | none in repo (logs/leaves) | vanilla-style placers | Likely, not traced |

**Four raw-`Feature` families matter: OTYG, Blueprint, Regions Unexplored's own and Twilight Forest's own.**

Downloads seen: BOP about 239.0M, Geophilic 55.9M, BWG 44.8M, WWOO 6.0M (CurseForge); Regions Unexplored 10.3M (Modrinth).

## Details

### Biomes O' Plenty
- github.com/Glitchfiend/BiomesOPlenty, branches `1.21.1` and `26.1.2`. All Rights Reserved.
- Generator: `common/.../worldgen/feature/tree/`. `BOPTreeFeature<FC> extends TreeFeature`; subclasses (Basic, Big, Bush, Bayou, Cypress, Empyreal, Magic, Mahogany, Palm, Pine, Redwood, Taiga, Twiglet, Umbran) override `doPlace` and write through the vanilla log/leaf setters. None overrides `place`.
- Config extends `TreeConfiguration` with `altFoliageProvider`, `hangingProvider`, `vineProvider`, `trunkFruitProvider`. Vines, hanging blocks and fruit bypass the setters, so those positions are **not in the sets**: check for air before placing.
- Logs: dead, empyreal, fir, hellbark, jacaranda, magic, mahogany, maple, palm, pine, redwood, umbran, willow; `origin_oak` is new in 26.1.2 (1.21.1 only has `origin_leaves`).
- Pairs that break `<x>_log` -> `<x>_leaves`:
  - maple_log -> red_, orange_, yellow_maple_leaves (there is **no** maple_leaves)
  - vanilla logs with BOP leaves: spruce -> cypress; oak -> flowering_oak; cherry -> snowblossom; birch -> yellow_maple. 1.21.1 also has rainbow_birch_leaves.
  - redwood_**wood** is used as a trunk block
  - null_leaves (null_block trunk) and bramble_leaves: exclude
- Textures 16x16. Grey, tinted: bramble, dead, flowering_oak, mahogany, null, palm, pine, willow. `flowering_oak_leaves_overlay` and `pine_leaves_overlay` are two-layer leaves. Tints registered in `init/ModClient.java`.
- Has a `dead_branch` block already.

### Oh The Biomes We've Gone + Oh The Trees You'll Grow
- github.com/Potion-Studios/Oh-The-Biomes-Weve-Gone, All Rights Reserved. github.com/CorgiTaco/Oh-The-Trees-Youll-Grow, MPL 2.0.
- 1.21.1 uses `ohthetreesyoullgrow:tree_from_nbt_v1` (281 configured features), 26.1.2 uses `tree_from_nbt_v2` (282); about 290 tree NBTs. Zero `minecraft:tree`.
- `TreeFromStructureNBTFeatureV2.place` builds `logPositions` and `leavePositions` maps, places them, then calls `placeTreeDecorations(...)` with both key sets. **Injecting after that call gives the same inputs as vanilla.** The v1 class exists on the 1.21.1 branch; I did not read its body.
- No leaf-distance pass in v2: leaves that lose their supporting log could decay, so keep every replaced log a branch.
- Logs: aspen, baobab, blue_enchanted, cika, cypress, ebony, fir, green_enchanted, holly, ironwood, jacaranda, mahogany, maple, palm, palo_verde, pine, rainbow_eucalyptus, redwood, sakura, skyris, spirit, white_mangrove, willow, witch_hazel, zelkova; `florus_stem` (petal blocks as foliage).
- Odd pairs: pine -> also araucaria; sakura -> white_, yellow_sakura; holly -> holly_berry; jacaranda -> indigo_; maple -> red_, silver_; witch_hazel -> blooming_; zelkova -> brown_; skyris -> green_apple_skyris; many `flowering_`/`ripe_`. Vanilla birch, oak and spruce logs with coloured `<colour>_birch|oak|spruce_leaves`; oak also carries orchard, yucca and firecracker leaves.
- Mixed trunks: `imbued_*_enchanted_wood`, `spirit_roots`, moss_block, creaking_heart. Never convert these.
- Textures 16x16; one animated strip (16x48). Nearly all pre-coloured; yucca is grey with overlays.

### Regions Unexplored
- Current repo github.com/Apollounknowndev/RegionsUnexplored (MIT), branches `21.1`, `21.1-indev`, `26.1-indev`. The older UHQ-GAMES-MODS repo is behind it.
- **It already ships one-block branches for 23 woods, vanilla included** (`regions_unexplored:oak_branch`, `birch_branch`...). `BranchBlock extends VegetationBlock`, horizontal `facing` only. `GroupBranchDecorator` and `RandomBranchDecorator` place them; a `BranchMode` config can switch them off. 78 configured features use them.
- `minecraft:tree` (caught): redwood, maple, willow, wisteria, most pine, all vanilla logs but a few; magnolia and larch partly.
- Raw `Feature<RUTreeConfiguration>` (not caught), in `world/level/feature/tree/`: ashen, aspen (silver_birch), bamboo, baobab, blackwood, cypress, eucalyptus, joshua, kapok, palm, small_oak, socotra, sakura (magnolia), dead, lush/stripped pine, larch. They set blocks directly and keep no position sets, so a hook must record writes or scan.
- Odd pairs: magnolia -> blue_, pink_, white_; wisteria -> lavender_, salmon_, sky_; larch -> golden_larch; pine -> dead_pine and minecraft:spruce; ashen -> also pine; oak -> apple_oak, flowering (`flowering_leaves` has no wood name).
- Exclude: `*_bioshroom_stem`, `saguaro_cactus`, `cobalt_log`, `packed_ice` spires, `bamboo_log`, `small_oak_log` (thin log model likely, unverified).
- Trunk placers extend `RUTrunkPlacer`. Textures 16x16, about half grey and tinted.

### Nature's Spirit
- github.com/Team-Hibiscus/NatureSpirit, branch `dev` (1.21.1). Code MIT; assets and models All Rights Reserved. No 26.1 branch; its Dynamic Trees add-on lists 1.21.1 and 1.20.1.
- 68 `minecraft:tree` features with own placers: trunk Banyan, Bush, Coconut, Ghaf, Mahogany, Maple, MegaSugi, Olive, PaloVerde, Redwood, Saxaul, Sugi, Wisteria; foliage Aspen, Birch, Coconut, Cypress, Fir, GroundedBush, Larch, Maple, Redwood, Sugi, Wisteria.
- Not caught: `JoshuaTreeFeature` (joshua_log).
- `RedwoodBranchTreeDecorator` and `OliveBranchTreeDecorator` already add branches (`olive_branch` block exists).
- Logs: aspen, cedar, coconut, cypress, fir, ghaf, joshua, larch, mahogany, maple, olive, palo_verde, redwood, saxaul, sugi, willow, wisteria. **Cedar and willow share names with ours**, and several more with BOP/BWG: always key by full id.
- Odd pairs: maple -> red_/orange_/yellow_ only; wisteria -> four colours and `part_*` variants; fir/redwood -> `frosty_`; aspen -> yellow_.
- Vine blocks named `*_wisteria_vines` hang under leaves.

### Team Abnormals (Environmental, Atmospheric, Autumnity, Upgrade Aquatic)
- github.com/team-abnormals/*. Abnormals licence, All Rights Reserved, no sublicensing. 1.21 branches only.
- Trees extend `com.teamabnormals.blueprint.common.levelgen.feature.BlueprintTreeFeature`, which `extends Feature<TreeConfiguration>`, **not** `TreeFeature`. It copies the vanilla flow: log and foliage maps, decorators, then `doPostPlace`, then `updateLeaves`. **One mixin there after the decorator loop covers all four mods.**
- Environmental: cedar, pine, plum (cheerful_, moody_), willow, wisteria (blue_/pink_/purple_/white_). `hanging_*_leaves` are separate thin blocks: exclude. Grey: pine, willow.
- Atmospheric: aspen (+ `watchful_aspen_log` mixed in; green_aspen leaves), grimwood, kousa, laurel (dry_), morado (flowering_, overlay), rosewood, yucca. Exclude `currant_stalk`, `crustose_log`, sandstone "petrified" yucca. Has a `yucca_branch` block.
- Autumnity: maple -> four colours; `sappy_maple_log` is a variant of maple.
- Upgrade Aquatic: river; `driftwood_log` has no leaves.

### Let's Do (satisfyu)
- Vinery: assets All Rights Reserved, code MIT. Meadow and BloomingNature All Rights Reserved. 1.21.1 only. HerbalBrews has no trees.
- BloomingNature: 67 `minecraft:tree`; own placers (Baobab, Crooked, DarkOak, Fir, Larch, Oak, Pine, TallGiant, Willow trunks). Logs aspen, baobab, chestnut, cypress, ebony, fan_palm, fir, larch, swamp_cypress, swamp_oak. Odd pairs: larch -> `orange_leaves`; oak -> blooming_oak (overlay). `floating_leaves` is not a tree leaf. Has a `twigs` ground block.
- Meadow: alpine_birch, pine (yellow_pine). Vinery: apple, dark_cherry; `old_cherry_log` appears in JSON but I saw no blockstate for it; exclude `grapevine_stem`, `stackable_log`.

### Vanilla-block packs
- **Terralith** (Stardust Labs licence: no redistribution). Public repo's newest code branch is 1.20: 167 `minecraft:tree`. Mixes freely: azalea leaves on acacia/oak/jungle/mangrove, jungle leaves on dark oak, `*_wood` and stripped trunks, shrubs from leaves alone.
- **Geophilic** (github.com/everloste/Geophilic, All Rights Reserved): 168 `minecraft:tree`; jungle logs with oak leaves.
- **WWOO**: store page says vanilla blocks only, lists 26.1.2; source not found.
- Rare or decorative "trees" here use odd trunk blocks (water, lava, mushroom_stem).

### Others
- **Wilder Wild** (FrozenBlock licence, no competing public reuse): baobab, cypress, maple, palm, willow. No palm_leaves blockstate matched my filter. Excludes needed: all `hollowed_*_log`. Its placers already make branching trunks.
- **Twilight Forest** (LGPL 2.1): canopy, dark, giant, mangrove, mining, sorting, time, transformation, twilight_oak, cinder. Exclude giant_* (not normal scale) and the magic-tree cores. Hollow trees are structure pieces. On branch 26.1.2, `TFTreeFeature` subclasses (CanopyTree, MegaCanopy, MegaOak, Mining, Time, LargeWinter) and `DarkCanopyTreeFeature`/`SnowTreeFeature` (`extends Feature<TreeConfiguration>`) sit outside `TreeFeature`; others use `BranchingTrunkPlacer`, `TrunkRiser` and `LeafSpheroidFoliagePlacer` and are caught if run through `minecraft:tree`.
- **Quark** (Creative Commons; exact variant not checked): ancient, blossom -> five colours with no plain blossom_leaves; exclude `hollow_*`, `glow_shroom_stem`.

## Ranked suggestions

1. **Read pairs from what was placed, not from names.** At the hook, take the real block at each log position and use the nearest leaf block. Names alone miss maple (BOP, NS), wisteria, sakura and blossom, and every vanilla-log/modded-leaf combination.
2. **Key branches by log and leafy parts by leaf.** One log can carry eleven leaf blocks (oak in BWG), so a block per log x leaf pair explodes. Register `<log>_branch` per log and leafy/twig blocks per leaf, each with one main log for its bark.
3. **Registration-time pairing**, in order: exact stem; leaf stem ends with `_<wood>` (red_maple -> maple); starts with `<wood>_`; vanilla stem (`orange_birch` -> birch_log); config override; else skip. Prefer same namespace, fall back to vanilla. Longest wood match wins (`swamp_oak`, `dark_oak`, `white_mangrove`).
4. **Extra hooks, in value order:** OTYG `placeTreeDecorations` (all of BWG), `BlueprintTreeFeature.place` (four mods), `TFTreeFeature.place` (most raw Twilight Forest trees), then Regions Unexplored's raw features via a write-recording wrapper. Make each conditional on the mod being loaded.
5. **Avoid doubled branches.** If a tree already contains another mod's `*_branch` block or runs a branch decorator (RU, NS redwood/olive), skip our limbs for that tree and add twigs only.
6. **Exclusions:** path matches `hollow(ed)_`, `stripped_`, `stem` with mushroom-type foliage, `_roots`, `giant_`, `null_`, `imbued_`, `hanging_`, `part_`, `fallen_`, `floating_`, `petrified`; anything without an `axis` property or a full-cube shape; trunk blocks not in `#minecraft:logs`.
7. **Only replace logs, never "wood", stripped or special trunk blocks** in mixed trunks. Treat `*_wood` as bark of the same wood when choosing a branch.
8. **Tint and overlays:** copy the leaf's registered `BlockTintSource` instead of guessing from the texture. For leaf models with an overlay layer, reuse the leaf model for leafy branches; twig textures must be composited from both layers. Animated strips need the first frame.
9. **Skip small or shrub-like trees** (under about 4 logs, or more ground-level leaves than trunk): Terralith, Geophilic and the bush features produce many.
10. **Test order:** BOP, Nature's Spirit, Terralith/Geophilic (no extra hook), then BWG, Abnormals, Regions Unexplored.

11. **Classify positions by block, not by which set they arrive in.** Twilight Forest's `TFTreeFeature.place` copies the vanilla flow and has the same hook point, but as I read it (branch 26.1.2) its trunk setter fills the set passed as roots, its leaves setter the one passed as logs, and its root setter the one passed as leaves. Treating `context.logs()` as logs would convert its leaves. Merge all sets, then test `#minecraft:logs` / leaves.

## Not verified
- Modrinth pages for BOP, BWG, Nature's Spirit, Terralith, WWOO and Geophilic were blocked by a permission prompt that went unanswered; not retried. moddex.gg failed to load.
- Whether 26.1.x releases exist for Nature's Spirit, Terralith, the Abnormals mods and Let's Do mods. A missing branch is not proof there is no release.
- BWG 26.1.2: only a work-in-progress branch seen; the newest store file opened was for 1.21.11.
- Terralith's current trees (repo is 1.20), WWOO's generator, Promenade (repo refused), and full tracing of Wilder Wild, Twilight Forest and Traverse.
- Pair lists come from configured-feature JSON; trees built only in code (saplings, structures) can add more.
- Nothing was run in game.
