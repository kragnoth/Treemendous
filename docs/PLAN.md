# Wood products plan

Rules for every step
- Only add. Base recipes stay exactly as they are (a plain ladder is still just sticks); wood variants get extra recipes.
- One entry per design in JEI and creative, folded into its base item, with the Shift tooltip and a design tag.
- Fold only our own items. If another mod already has a wood's version of something, do not add ours.

| Step | Products | State |
|---|---|---|
| 1 | Doors, trapdoors: 12 designs x 25 woods | Written, not compiled or tested |
| 2 | Slatted fences and gates, ladders, mosaic planks with slabs and stairs | Next |
| 3 | Shelves: 12 designs x 25 woods | |
| Done | Hanging signs: one normal set per wood of ours, no extra designs | In the first pass |
| Skipped | Crafting tables | Same reason as lecterns |

Skipped on purpose
- Chests, trapped chests, barrels, composters: no competing with Sophisticated Storage and similar.
- Lecterns, bookshelves, chiseled bookshelves: one and done. Wood variants only make them fiddlier to craft.

Later: gap-filling and designs for supported modded woods.

## Notes for the remaining products (from reading the 26.1.2 source)
- **Recipes:** a slatted fence or gate would use the same pattern as the wood's normal one, so make it at the stonecutter.
  Extra shelf designs clash on the same stripped log, so restyle them at the stonecutter like doors.
- **Ladder:** extend `LadderBlock` and add `#minecraft:climbable`, or climbing through a trapdoor above it fails.
- **Fences:** need `#minecraft:wooden_fences`; gates need `#minecraft:fence_gates` and `#c:fence_gates/wooden`.
- **Mosaic slabs and stairs:** keep them out of `wooden_slabs` and `wooden_stairs`, as vanilla does.
- **Shelves:** `BlockEntityTypeAddBlocksEvent` is enough to reuse the vanilla block entity.
- **Burning:** fuel is per item (data map) and flammability is per block; ladders and mosaic need both.

# Procedural mod support plan

**State: built, waiting for a look in game.** How it works is in the README.

**Goal (Kragnoth's requirement):** trees from any installed mod get thin branches, leafy branches and twigs, found and
built automatically. Not a hand-made set per mod.

| Step | Work | State |
|---|---|---|
| 1 | Log once per block when a tree is skipped because its log has no branch set | Done |
| 2 | Find log and leaf pairs from other mods at startup and register blocks for each | Done |
| 3 | Generate models, twig art, names, tags and loot for them at load | Done; file references checked, not yet seen in a client |
| 4 | Converter fixes for unusual trunks | Done: roots below the trunk, special logs, bark trunks, curved trunks, mixed crowns |
| 5 | Trees that are not a `TreeFeature` | Done for all mods at once by recording what a feature places |
| 6 | Tests on a headless server with Biomes O' Plenty and Thaumaturge | Done, including generated worlds |
| 7 | A look in game: art, tints, item icons, creative search, JEI | Next, Kragnoth |

Later
- Try the real Abnormals mods once they have a 26.1.2 version.
- Oh The Trees You'll Grow, Twilight Forest and Regions Unexplored should work through the same hook; none was run.
- Regions Unexplored already puts its own small branches on trees, so its trees may look crowded with ours.
- Dynamic Trees cancels vanilla-type tree features, ours included. Listing our placed features in its tag
  `dynamictrees:feature_canceller_exclusions` should fix that (from its source, untested).

Design
- **Finding pairs:** blocks are registered before tags load, so tags cannot be used. Match by block type and name, with a
  small override list for odd cases. (What was built reads the mods' feature files instead and needs no list.)
- **Same on both sides:** client and server must register the same sets, so detection may only depend on the installed mods.
- **Art:** build it at load from the other mod's own textures, as `client/WoodStyleSprites` does for doors. Never copy
  another mod's textures or code into this repo; Thaumaturge is All Rights Reserved.
- **Behaviour to carry over:** log light level (silverwood glows at 5), leaf tint (greatwood is biome tinted, silverwood is
  not), and drops of that mod's own log.
- **Config:** a switch like `convertVanillaTrees` for other mods' trees.

First test case: Thaumaturge 1.1.0 for 26.1.2 (read from source, github.com/Leclowndu93150/Thaumaturge)
- **Names** put the part first: `log_greatwood`, `leaves_greatwood`, `log_silverwood`, `leaves_silverwood`. Matching only
  `<wood>_log` would miss them.
- **Greatwood:** 2x2 trunk with long limbs; should convert cleanly once it has a set.
- **Silverwood node logs:** `silverwood_node_log` in the trunk holds an aura node. Count it as trunk and never replace it;
  today it would read as a gap, and the centre logs above it would be thinned.
- **Silverwood roots:** on uneven ground, root logs sit one block below the base. `findTrunk` starts from the lowest logs,
  so it would take the roots for the trunk and thin most of the real one.
- **Magical forest oaks** are vanilla oak and already convert.
- **Cave bushes** are not a `TreeFeature`, so the hook never sees them. Leave them.

Testing note: only newly generated trees convert. Use a new world or fresh terrain; chunks from before the mod was
installed never change.
