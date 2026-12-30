# Treemendous

NeoForge mod for Minecraft 1.21.1 by Kragnoth (this branch; `main` is for 26.1.2). 17 new woods, trees placed by climate instead of by biome list, and
thin branches, leafy branches and twigs for every tree: ours, vanilla's and other mods'.

Build: JDK 21, `./gradlew build` (or `./gradlew runClient`). Dev runs also load JEI, JourneyMap and Profet's Timber
for playtesting; they are `runtimeOnly` and never dependencies of the mod.

Tests: `./gradlew runGameTestServer` grows every vanilla tree and every one of ours from 6 seeds each and fails on branch
loops, one-sided joins, anything that would pop off, or limbs that do not start to decay after felling. It logs twigs per 100 leaves
for review. Willow, alder and swamp oak are also grown in two blocks of water. In a dev client, `/test runall` runs the same tests. The tests live in `src/gametest` and never ship.

Other mods' trees: `./gradlew runGameTestServer -Pcompat` adds Biomes O' Plenty (from Modrinth) and every jar in the
git-ignored `compat-mods` folder, and grows each of their trees the same way. It also checks the drops, tags, recipes and
model files of the blocks made for them. `./gradlew runSurvey -Pcompat` starts a real dedicated server, generates part of
every modded biome, logs what grew there, lets it tick, counts wood lying on the ground and branches in the air, and stops
(`-Psurvey_only=<regex>` for some biomes, vanilla's too; `-Psurvey_radius=<chunks>` for a larger patch than 5x5 chunks).

Tour: `tools/tour.sh` opens the game on a hidden display (KWin's virtual backend, in its own D-Bus session), grows every
tree on a sky platform, visits each overworld biome and counts its trees by species, then quits. It writes
`run/screenshots/tour_*.png` and `run/tour/report.md`. The world is generated fresh from the settings (seed) of
`run/saves/New World (1)`; set `TOUR_TEMPLATE` to use another save. In the first full tour, our trees are 8-23% of trees in
forests, taigas, jungles and swamps, and 0-1% in the pale garden.

Photos: `./gradlew runTour -Pglamour=all` (or scene names such as `olive,willow`) plants a small grove in a clearing of a
biome that suits it and photographs it from a few sides. It also works without a GPU, under `xvfb-run` with Mesa's llvmpipe.

Mod page pictures: `TOUR_GLAMOUR=portraits TOUR_SIZE=3840x2160 tools/tour.sh` photographs every species in a biome that suits it, sunsets,
wild forests and the wood and door designs on the hidden display, from several sides to choose from. `TOUR_GLAMOUR=portraits:olive,willow`
takes only some, and `TOUR_PACK=<zip in run/resourcepacks>` puts a resource pack on. Shrink the results to 1920x1080 for smooth leaves.

## What differs from the 26.1.2 version
1.21.1 has no shelves and no pale oak, so our shelves and the pale oak branches and door designs are left out. With
Vanilla Backport installed, its pale oak and poplar get branches and twigs like any other mod's trees; nothing of ours is
registered under `minecraft:`. Its creaking hearts keep their logs. To test it, put its jar and Platform's in `compat-mods`.

`python3 tools/to_1_21_1.py` turns `main`'s `src/main/resources` into the 1.21.1 formats (recipes, item models, atlases,
trees). Run it after merging `main` into this branch; running it twice changes nothing.

## License
MIT, see [LICENSE](LICENSE). It covers this mod's code and its own art. The vanilla patterns behind the recoloured textures
belong to Mojang and are not ours to license.

## How it fits together
| Part | Where |
|---|---|
| Wood sets, branch sets, registration | `registry/` |
| Branch and twig blocks | `block/` |
| Hook into every `TreeFeature` tree | `mixin/TreeFeatureMixin` |
| Hook for trees of any other feature class | `worldgen/WriteRecorder` (`ConfiguredFeatureMixin`, `LevelMixin`, `WorldGenRegionMixin`) |
| Blocks, models, art and data for other mods' woods | `compat/trees/`, `client/ModdedTwigSprites` |
| Logs to branches, offshoots, twigs | `worldgen/TreeConverter` |
| Tree shapes | `worldgen/LimbedTrunkPlacer`, `EllipsoidFoliagePlacer` + `data/.../configured_feature/<wood>.json` |
| Species choice | `worldgen/ClimateTreesFeature` + `configured_feature/climate_trees.json` |
| Fruit and nuts | `registry/ModFoods`, icons `tools/art/draw_foods.py` |
| Catkins and cones | `block/PendantBlock`, textures `tools/art/draw_pendants.py` |

**Switching things off.** Every feature has a switch in `treemendous-common.toml`: each tree species, fallen trees, fruit,
thin limbs, leafy branches, twigs, hanging roots, trunk roots, catkins and cones, branch recipes, door styles, trapdoor styles, and a list
of woods whose trees get no branches (`excludedWoods`). Off means it stops generating, dropping, being craftable and being
listed in creative. Blocks are never unregistered, so nothing already placed in a world disappears. Recipes and loot read
the switches through `treemendous:config` conditions (`data/`). A new feature needs a switch too, and a case in
`SwitchTests`.

**Climate placement.** One feature is added to every overworld biome. Our trees mix into woodland that is already
there: each try succeeds in proportion to the leaf cover around the spot, so open plains and deserts stay open and a
forest gets roughly one of ours for every ten of its own. At each spot it reads temperature (biome value,
cooled with altitude) and wetness (60% biome downfall, 40% world humidity noise), scores each species, and picks one.
Banyan and ebony grow from jungle to savanna, olive in savanna and warm dry woods, ironwood in warm damp ones, aspen in cool ones, silverbell in damp temperate ones; hemlock, rowan and alder reach the snowy taiga and grove. Willow and alder also want water nearby, and like vanilla's swamp oaks they may stand in water up to two blocks deep
(planted on the bed); every other species needs dry ground. Nothing names a biome except the opt-out tag
`#treemendous:no_climate_trees`, so modded biomes work without compat. Datapacks can retune everything.

**Other mods' trees.** Found and built automatically; there is no list of mods.
- *Finding them* (`ModdedTrees`): once every mod has registered its blocks, it reads the tree features in the mods' own
  jars to see which logs and leaves grow together, then pairs what is left by name (`maple_log`, `log_maple`). Only
  installed mods and `treemendous-startup.toml` count, so client and server get the same blocks. That file can switch it
  off, exclude mods or blocks, add pairs, and sets the limit per mod (120 pairs; Productive Trees is over it).
- *Blocks:* a branch per log, a leafy branch per pair, twigs per kind of leaves, named `treemendous:<mod>/<wood>_branch`.
  Bark logs (`maple_wood`) and special logs mixed into a trunk use the plain log's branch. Sound, light and
  flammability come from the log or leaves. They are in the creative search, not our tab.
- *Files* (`GeneratedPack`): models, names, loot, recipes and tags are our oak files with names swapped, made in memory.
  Models point at the other mod's textures and twigs are drawn from them at load, so resource packs apply and none of
  their art is in this repo.
- *Growing:* `TreeFeature` trees go through the usual hook. For any other feature class (Team Abnormals' Blueprint,
  Twilight Forest, Regions Unexplored) `WriteRecorder` notes the logs and leaves it places and converts them when it is
  done, if there is a crown and an upright trunk. `convertModdedTrees` switches both off.
- *Never touched:* logs without a set (aura node logs, stripped or hollow logs), fallen logs, and leaves that do not
  belong to that log. A log with no set at all is reported once in the log file.

Tested on 26.1.2: Biomes O' Plenty 26.1.2.0.22 and Thaumaturge 1.1.0, every tree in the game tests and all 74 of their
biomes in a generated world. Environmental,
Atmospheric, Autumnity and Upgrade Aquatic have no 26.1.2 version yet, so they are untested there.

**Conversion.** Columns rising from the lowest log layer, and 2x2 sections that continue as 2x2 above or below, are
trunk (two limbs lying side by side are not). Roots up to two blocks below the trunk do not count as its lowest layer, and in
other mods' trees a trunk that curves without forking (a palm) stays whole. Other logs become branches; logs that touch the tree only at an edge or
corner are bridged, and nothing a face path reaches is. If a step cannot be bridged the log is left alone. Branches join only the way they grew,
never every branch they touch, so limbs side by side stay separate. Leaves that hold something (propagules, vines)
are never turned into branches, and decorations left without a full face on a thinned limb are removed.

**Drops and felling.** Branches and leafy branches drop the wood's normal log 25% of the time (`branchLogChance`), as there
is less wood in them. They are in the block tag
`#minecraft:logs`, not the item tag, so tree fellers see them and recipes do not. Leafy branches are deliberately not in
`#minecraft:leaves` (use `#treemendous:leafy_branches`): a block in both tags crashes Thaumaturge's worldgen.
Branches that lose the trunk decay like leaves: each goes at random after about a minute on average (`randomTickSpeed` counts), and
a log put back in time saves the rest. The mods that make leaves decay fast only know leaf blocks, so `branchDecay` has a list of
them and goes fast when one is installed; it can also be set by hand.
Twigs drop nothing without shears, and keep a block of space from each other. They are in
`#minecraft:replaceable_by_trees`, like leaves: otherwise a twig in the way stops any tree growing there.

**Trees growing into each other.** Leafy branches are in `#minecraft:replaceable_by_trees` so a trunk can pass through a crown, but
leaves of a `TreeFeature` tree do not take their place (`FoliagePlacerMixin`): that cut limbs all over dense forests. What is still cut
while chunks generate, by trunks, other mods' trees or structures, is removed without drops just before the chunk first ticks
(`LevelChunkMixin`, `BranchBlock.clearCutOff`).

**Creaking hearts.** Pale oak branches are not in `#minecraft:pale_oak_logs`: a heart reads the axis of every block in
that tag next to it and crashes on a branch. The heart and the logs along its axis always stay whole.

**Fallen trees.** 8% of our trees (not the shrubs hazel, elder and blackthorn) grow as a stump with a log lying
beside it, like vanilla's fallen trees, with mushrooms on the log and vines on damp or tropical stumps.

**Fruit and nuts.** Hazel, elder, rowan, blackthorn, banyan and olive leaves drop hazelnuts, elderberries, rowan berries,
sloes, banyan figs and olives (3% a leaf, 8% with Fortune III), in `#c:foods` and its berry and fruit tags.

**What hangs.** Catkins under hazel and alder, cones under hemlock, white bells under silverbell (5% of leaves with two clear blocks below; shears
keep them). Banyans drop thin aerial roots from their limbs; they stop short of the ground, because a root standing
on the ground would hold the crown up once the trunk is cut.

**Roots.** Roots slope from the foot of willow and alder trunks into the ground or the bed of the water they stand in
(`block/RootBlock`). They have no item, drop a log, and fall with the trunk.

**Art.** The barks, leaves, fruit, catkins, cones and bells are drawn for this mod. Planks, saplings, doors, trapdoors, signs and boats
are vanilla's patterns recoloured by `tools/art/gen_woods.py`, except the ash and yew planks. Homespun (its author asks that the assets not be reused) and Rustic (no
licence in its repo) were looked at while choosing woods; nothing of theirs is in here.

**Random faces.** Every bark and all leaves of ours come in three textures (`<wood>_log_b.png`, `<wood>_leaves_c.png`; aspen's are
`_plain` and `_scarred`), picked per block by plain weighted blockstates, so resource packs can change them and no other
mod is needed. All faces of a wood share the outer ring of pixels, so they join without seams. Planks do not vary.

**Leaves.** Ours keep their species colour but lean toward the biome's foliage colour (`leafBiomeTint` in the client
config, default 0.65; olive takes under a third of that, to stay silver); flowers and berries are a separate untinted layer (`<wood>_leaves_overlay.png`).

Tree feller notes (read from source, not tested in game): FallingTree, Tree Harvester, TreeChop, FTB Ultimine, Vein
Mining, Veinminer (with its Logs preset) and Falling Trees should fell converted trees. Some charge 1 durability per
branch. In FallingTree, hit the trunk: hitting a branch only takes the connected branches. Limbs a feller
leaves behind decay.

## Wood products
House rules: **only add**. Never change, replace or remove a vanilla or other mod's recipe, and never hide their items.

Every vanilla door and trapdoor design comes in every wood (`registry/StyledBlocks`). Swap designs at the stonecutter;
normal door recipes are untouched. `client/WoodStyleSprites` redraws the textures while resources load, from the active
resource packs, keeping hinges, handles and panes. Preview: `python3 tools/recolor_preview.py --vanilla <vanilla>`.

JEI and our creative tab show one entry per design (the vanilla original). Holding Shift shows it in every wood, and JEI's
item tag page (`#treemendous:door_designs/<design>`) lists them clickably. See docs/PLAN.md for what comes next.

## Regenerating assets and data
`tools/` holds the generators; all need an extracted 26.1.2 client jar as `<vanilla>` (never commit it), so run them on
`main`, merge, and convert with `tools/to_1_21_1.py`. Work in a scratch folder:

    python3 tools/art/draw_logs.py --out logs
    python3 tools/art/draw_leaves.py --out leaves
    python3 tools/art/gen_woods.py --vanilla <vanilla> --existing tools/textures/ash --existing tools/textures/yew --existing logs --out out --modid treemendous
    cp leaves/textures/block/*.png out/assets/treemendous/textures/block/
    python3 tools/art/gen_branches.py --vanilla <vanilla> --pack out --modid treemendous

Copy `out/assets` into `src/main/resources` (only what changed: the ash and yew saplings and the lang key order in
`src/main/resources` differ from a fresh run on purpose). The game tests' empty plot comes from
`python3 tools/gen_test_plot.py`. Ignore `out/data`; the mod's data comes only from:

    python3 tools/gen_data.py --vanilla <vanilla>
