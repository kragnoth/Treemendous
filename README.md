# Treemendous (WIP title)

NeoForge mod for Minecraft 26.1.2 by Kragnoth. 13 new woods, trees placed by climate instead of by biome list, and
thin branches, leafy branches and twigs for every tree (ours and vanilla's).

Build: JDK 25, `./gradlew build` (or `./gradlew runClient`).

## How it fits together
| Part | Where |
|---|---|
| Wood sets, branch sets, registration | `registry/` |
| Branch and twig blocks | `block/` |
| Hook into every `TreeFeature` tree | `mixin/TreeFeatureMixin` |
| Logs to branches, offshoots, twigs | `worldgen/TreeConverter` |
| Tree shapes | `worldgen/LimbedTrunkPlacer`, `EllipsoidFoliagePlacer` + `data/.../configured_feature/<wood>.json` |
| Species choice | `worldgen/ClimateTreesFeature` + `configured_feature/climate_trees.json` |

**Climate placement.** One feature is added to every overworld biome. At each spot it reads temperature (biome value,
cooled with altitude) and wetness (60% biome downfall, 40% world humidity noise), scores each species, and picks one.
Willow and alder also want water nearby. Nothing names a biome except the opt-out tag
`#treemendous:no_climate_trees`, so modded biomes work without compat. Datapacks can retune everything.

**Conversion.** Columns rising from the lowest log layer, and any 2x2 section, are trunk. Other logs become branches;
corner-only steps are bridged. If a step cannot be bridged the log is left alone.

**Drops and felling.** Branches and leafy branches drop the wood's normal log. They are in the block tag
`#minecraft:logs`, not the item tag, so tree fellers see them and recipes do not. Losing the trunk drops the limbs.
Twigs drop nothing without shears.

Tree feller notes (read from source, not tested in game): FallingTree, Tree Harvester, TreeChop, FTB Ultimine, Vein
Mining, Veinminer (with its Logs preset) and Falling Trees should fell converted trees. Some charge 1 durability per
branch. In FallingTree, hit the trunk: hitting a branch only takes the connected branches. Profet's Timber drops limbs
of vanilla trees a moment later instead of with the trunk.

Banyan is registered but has no worldgen on purpose.

## Wood products
House rules: **only add**. Never change, replace or remove a vanilla or other mod's recipe, and never hide their items.

Every vanilla door and trapdoor design comes in every wood (`registry/StyledBlocks`). Swap designs at the stonecutter;
normal door recipes are untouched. `client/WoodStyleSprites` redraws the textures while resources load, from the active
resource packs, keeping hinges, handles and panes. Preview: `python3 tools/recolor_preview.py --vanilla <vanilla>`.

JEI and our creative tab show one entry per design (the vanilla original). Holding Shift shows it in every wood, and JEI's
item tag page (`#treemendous:door_designs/<design>`) lists them clickably. See docs/PLAN.md for what comes next.

## Regenerating assets and data
`tools/` holds the generators; all need an extracted 26.1.2 client jar as `<vanilla>` (never commit it). Work in a scratch folder:

    python3 tools/art/draw_logs.py --out logs
    python3 tools/art/draw_leaves.py --out leaves
    python3 tools/art/gen_woods.py --vanilla <vanilla> --existing tools/textures/ash --existing tools/textures/yew --existing logs --out out --modid treemendous
    cp leaves/textures/block/*.png out/assets/treemendous/textures/block/
    python3 tools/art/gen_branches.py --vanilla <vanilla> --pack out --modid treemendous

Copy `out/assets` into `src/main/resources`. Ignore `out/data`; the mod's data comes only from:

    python3 tools/gen_data.py --vanilla <vanilla>
