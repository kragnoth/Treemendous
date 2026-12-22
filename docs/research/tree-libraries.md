# Tree libraries and compat tech for Treemendous

Researched 2026-12-21. Tree-felling and vein-mining mods were moved to another agent. "Source" means read in the public repo at the commit given; "listing" means from a mod page; anything else is marked UNVERIFIED. No code is copied here.

## Overview
| Item | Repo | Licence | 1.21.1 | 26.1.x | Matters because |
|---|---|---|---|---|---|
| Oh The Trees You'll Grow | CorgiTaco/Oh-The-Trees-Youll-Grow | MPL-2.0 | 5.3.6 (source) | 10.1.5 (source) | Bypasses TreeFeature; easy hook |
| Dynamic Trees | DynamicTreesTeam/DynamicTrees | MIT | 1.7.2 (source) | 1.8.0 on develop/26.1.2 (source); release UNVERIFIED | Deletes our trees by default |
| Productive Trees | JDKDigital/productivetrees | "ARR" | yes, dev-1.21.0 | 26.1.2-1.3.1 (listing) | Mostly minecraft:tree, very many woods |
| Resources Trees | CoolerProYT/Resources-Trees | MIT (listing) | branch 1.21.1-NeoForge | 26.1.2.100 beta (listing) | Many leaves without their own log |
| ThinLogs (Artemis) | DoomedArtemis/ThinLogs | MIT (listing) | yes, 1.21.1-0.3r | branches 26.1 to 26.3; release UNVERIFIED | Closest competitor |
| Heartwood | ChocoDanette/heartwood | MIT (listing) | yes | no | Variable-thickness boughs |
| Branchy | none linked | ARR | Fabric only | no | Craftable branches, no worldgen |
| Better Leaves (Lite) | TeamMidnightDust/BetterLeavesLite | MIT (listing) | yes | yes (listing) | Replaces leaf models we reference |
| Cull Leaves | TeamMidnightDust/CullLeaves | MIT | multiversion source | multiversion source | Leaf face culling |
| More Culling | fxmorin/MoreCulling | GPL-3.0 | branch 1.21.1 | branch 26.1 | Assumes LeavesBlock has DISTANCE |
| Sodium | CaffeineMC/sodium | PolyForm Shield 1.0.0 | 1.21.1/stable | 26.1.2/stable | No special handling needed |

## NeoForge facts (source: <NeoForge source>, <vanilla source>, FML branches 11.x d8fcd16 and 1.21.1 44982c6)
1. **Late registration works.** CommonModLoader.begin unfreezes all registries once, posts every RegisterEvent, then freezes once (GameData.unfreezeData / postRegisterEvents / freezeData). A block may be registered during the BLOCK event or a later one.
2. **Ordering is reliable.** FML ModLoader.postEventWithWrapInModOrder loops over priority first, then over mods. A LOWEST listener on the BLOCK event runs after every mod's HIGHEST to LOW listeners. Same loop in 1.21.1. The gap: another mod also using LOWEST, or registering blocks in a later event, can still come after us.
3. **Order of registries:** attribute, data component, particle type, then vanilla order (fluid, mob effect, BLOCK, entity type, ITEM, potion ...). Block items belong in the ITEM event, again at LOWEST.
4. **States are safe.** NeoForgeRegistryCallbacks.BlockCallbacks fills state caches and ids at bake (freeze), so late blocks are included.
5. **Config timing trap.** COMMON and CLIENT configs load after registries. Options that decide what gets registered need ModConfig.Type.STARTUP (loaded as soon as it is registered, not synced) or our own JSON file. FML's docs warn that a client/server mismatch can block connecting.
6. **Tags are empty at registration**, so log and leaf detection cannot use #minecraft:logs.
7. **Runtime packs.** AddPackFindersEvent (mod bus) fires once per PackRepository, for CLIENT_RESOURCES and SERVER_DATA, always after registration. Server data fires for two repositories (trusted false and true), so the pack source must be reusable. Add one with addRepositorySource, supplying a Pack from Pack.readMetaAndCreate with a ResourcesSupplier and a PackSelectionConfig (required, TOP or BOTTOM). The pack must provide valid pack metadata.
8. The event exists so early that no ResourceManager is loaded yet. JSON can be made straight away from the registered list; twig textures need the source images, so they must be read lazily or opened from the owning mod's pack (ResourcePackLoader.getPackFor(modId)).

## Oh The Trees You'll Grow (common/.../levelgen/feature/TreeFromStructureNBTFeatureV2.java)
- Its own Feature, not a TreeFeature. It reads trunk and canopy NBT, builds log, leaf and extra position maps, places them with setBlock flag 2, then runs decorators.
- 1.21.1 ships V1 and V2 features; 26.1.2 has only V2.
- Leaves out of log reach (distance 7) are removed before decorators run.
- **Hook:** the public static placeTreeDecorations builds a vanilla TreeDecorator.Context with the final trunk and leaf sets. It passes the trunk set as the roots set too, so ignore roots here.
- Trees can grow sideways or upside down (config orientation), so "trunk = vertical column from the origin" fails there. Skip or handle.

## Dynamic Trees (common/.../worldgen/featurecancellation/, neoforge/.../biomemodifier/RunFeatureCancellersBiomeModifier.java)
- Default data (trees/dynamictrees/world_gen/feature_cancellers.json) cancels tree features in the "minecraft" namespace for all minecraft biomes in is_overworld. The namespace tested is the **feature type's**, and it searches nested features. Our trees use minecraft:tree, so our placed features would be removed too. This runs in the biome modifier REMOVE phase.
- **Fix, data only:** list our placed features in the placed_feature tag dynamictrees:feature_canceller_exclusions.
- Its branches are in #minecraft:logs (via #dynamictrees:branches), so our BranchBlock would connect to them. Its trees come from its own feature and need no conversion: exclude namespaces dynamictrees and dt*, including addons.
- DynamicTreesPlus has 1.21.1 and 26.1.2 branches; DynamicTrees-Quark stops at 1.21.1. The Biomes O' Plenty addon exists on CurseForge (dtbop); its versions are UNVERIFIED.

## Productive Trees (src/main/java/cy/jdkdigital/productivetrees/)
- Datagen (datagen/FeatureProvider) writes most trees as minecraft:tree, so the TreeFeature hook covers them.
- common/feature/TemplateTreeFeature places whole structures with StructureTemplate.placeInWorld: no log or leaf sets and no decorators. Leave these alone; the author uses them for shapes that must stay exact.
- Scale on dev-26.1.2: 163 log blockstate files and 206 configured features. At 134 states per wood that is about 21842 extra states.

## Resources Trees (common/.../pack, api/grower, api/tree)
- Registers a sapling and leaves per resource and tree type, from config, before worldgen. NeoForge side adds an in-memory datapack through AddPackFindersEvent: a working MIT-licensed example of fact 7.
- Leaves have no matching log of the same name, so name pairing will skip them. Better to pair by the tree configuration (see design).

## ThinLogs and Heartwood
- **ThinLogs:** ThinLogBlock uses a block entity for overlays, sits in the vanilla <wood>_logs tags and generates thin trees. Its woods are declared one by one, with no modded wood scan seen. ThinTreeFeature calls the vanilla tree feature inside its own place, so our mixin **will** fire on its trees. Convert only when the trunk block is a full log we have a pair for.
- **Heartwood:** boughs with radius and parent properties, built by BoughTrunkPlacer from the tips down. Boughs are in the logs tags. Very low use (4 downloads on listing).

## Leaf rendering
- **Better Leaves Lite** replaces <wood>_leaves blockstates with rotated variants and changes block/<wood>_leaves to its own rounded parent. Our leafy branch references that model, so it goes bushy too, but without the random rotation. The Lite pack also replaces leaf textures with larger round ones, so any runtime twig maker must accept textures that are not 16x16, or read the mod's original.
- **Cull Leaves** overrides skipRendering on LeavesBlock and tests neighbours with instanceof LeavesBlock. A leafy branch that is not a LeavesBlock is not culled against: harmless, a few extra quads.
- **More Culling** does the same through an interface on LeavesBlock, and its STATE mode reads DISTANCE from any LeavesBlock neighbour. If our leafy branch ever extends LeavesBlock it must keep DISTANCE, or this crashes.
- **Vanilla and Sodium** both force leaves opaque in fast graphics with ModelBlockRenderer.forceOpaque, which tests instanceof LeavesBlock. Our leafy branch stays see-through there, so it will look different from its neighbours with cutout leaves off. Cosmetic.

## Stage 2 recommendation (from NeoForge source only)
1. Listen to RegisterEvent for BLOCK at LOWEST and scan BuiltInRegistries.BLOCK.
2. Find leaves with instanceof LeavesBlock, then a log in the same namespace whose block has an axis property. Try the exact name first, then a config table for odd ones. No match means skip and log one line.
3. Exclude: minecraft and our own woods, dynamictrees and dt*, thinlogs, heartwood, and anything on the user's list.
4. Register the three blocks under our namespace with the source mod in the path (treemendous:<modid>/<wood>_branch) so two mods' "maple" cannot collide. Keep the source blocks in a map for properties and tints.
5. Register items in the ITEM event at LOWEST.
6. Switches: a STARTUP config or JSON for the enable flag, exclusions, pair overrides and a wood cap. Say in the file that client and server must match.
7. Assets: one in-memory client pack and one data pack through AddPackFindersEvent. Blockstates and models are text built from the block list. Take the log and leaf texture ids from the source block's own model, not from guessed paths. Generate twig PNGs lazily and accept any texture size.
8. Tints: copy the source leaf's BlockTintSource list to leafy branch and twigs.
9. Pair again at worldgen from the actual trunk and foliage states each tree places. If that pair has no registered blocks, leave the tree alone.
10. Budget: 134 states per wood. Treat a big wood count (Productive Trees) as opt-in.

## Stage 3 hooks, ranked
1. **TreeFeature.place** (stage 1 mixin): already covers Productive Trees' normal trees, Resources Trees growers that use vanilla features (UNVERIFIED per tree), and any mod with custom placers.
2. **Oh The Trees You'll Grow placeTreeDecorations:** one optional mixin, final sets handed over. Best value.
3. **Dynamic Trees exclusion tag:** not a hook, but without it our trees vanish. Do it in stage 1.
4. **ThinLogs guard:** no conversion of thin trunks. Do it in stage 1.
5. **Structure-template trees** (Productive Trees TemplateTreeFeature): skip.

## Not verified
- Dynamic Trees 26.1.2 and ThinLogs 26.x: branches exist, published files not confirmed.
- Better Leaves' full (non-Lite) repo was refused on GitHub.
- Nothing was run in game.
