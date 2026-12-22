# STEP2: ladder, bookshelf, crafting table, slatted fence + gate, mosaic (+slab, stairs)
Paths: V = <vanilla source>, N = <NeoForge source>/NeoForge-26.1.x. `Blocks` = V/net/minecraft/world/level/block/Blocks.java, `Items` = V/net/minecraft/world/item/Items.java, `blk/` = V/net/minecraft/world/level/block/. Data = V/data/minecraft, assets = V/assets/minecraft. Static reading only; nothing was compiled or run.

## Traps, ranked
1. **Crafting table closes itself.** `CraftingMenu.stillValid` is `stillValid(access, player, Blocks.CRAFTING_TABLE)` (V/net/minecraft/world/inventory/CraftingMenu.java:104-106). The helper tests `getBlockState(pos).is(block)` (AbstractContainerMenu.java:93-94), and ServerPlayer.java:581,643 close an invalid menu. No NeoForge patch touches this (N/patches has no CraftingMenu patch and the AbstractContainerMenu patch has no `stillValid` hit). Fix: a CraftingMenu subclass overriding `stillValid`, returned from an overridden `getMenuProvider` (blk/CraftingTableBlock.java:43-48). The client uses `ContainerLevelAccess.NULL` (CraftingMenu.java:34-36), and the menu type stays `MenuType.CRAFTING` (:39).
2. **Recipe collisions.** Every wood already has planks+stick fence `W#W/W#W` and gate `#W#/#W#` (Data/recipe/oak_fence.json, oak_fence_gate.json), identical to bamboo_fence(_gate).json. A slatted variant needs a different recipe. Bookshelf and crafting_table use `#minecraft:planks` (quoted below), so reusing those shapes for per-wood versions also collides. Ladder: NeoForge replaces the stick key with `#c:rods/wooden` (N/src/generated/resources/data/minecraft/recipe/ladder.json), so any wooden rod in that shape is taken. Mosaic copied as two vertical wood slabs: no vanilla `#/#` recipe uses a wood slab other than bamboo's (checked vanilla recipes only; other mods UNCONFIRMED).
3. **Vanilla item recipes reject new variants.** lectern needs item `minecraft:bookshelf` and crafter needs `minecraft:crafting_table` (Data/recipe/lectern.json, crafter.json; the NeoForge crafter override keeps the item). Existing recipes may not be changed, so add extra recipes if wanted. `story/root` advancement only accepts `minecraft:crafting_table` (Data/advancement/story/root.json; V/net/minecraft/data/advancements/packs/VanillaStoryAdvancements.java:48). It will not fire for a new table.
4. **Fuel and fire are not inherited.** NeoForge builds fuel from the data map (N/src/main/java/net/neoforged/neoforge/common/DataMapHooks.java:75). Ladder, bookshelf, crafting table and mosaic are listed by item id, not by tag. Flammability is a per-block map (blk/FireBlock.java:304, private `setFlammable`); override `getFlammability`/`getFireSpreadSpeed` (N/src/main/java/net/neoforged/neoforge/common/extensions/IBlockExtension.java:679,723). `ignitedByLava()` is separate.
5. **Fence without tags does not connect.** `isSameFence` needs `#fences` and matching `#wooden_fences` membership (blk/FenceBlock.java:66-68). Put it in block `#wooden_fences`. Gates need `#fence_gates`. Leads need `#fences` (V/net/minecraft/world/item/LeadItem.java:27).
6. **Mosaic in wooden_slabs/stairs.** Vanilla puts bamboo mosaic slab/stairs only in `#slabs`/`#stairs`, not the wooden tags. Copying a normal plank slab's tags would let mosaic into `#wooden_slabs` recipes (e.g. lectern).
7. **Ladder:** extend `LadderBlock` (keeps `FACING`) and add to block `#climbable`. NeoForge's trapdoor rule uses `instanceof LadderBlock` (IBlockExtension.java:193-194), so a subclass works. A non-subclass must override `makesOpenTrapdoorAboveClimbable`. Trapdoors must stay out of `#climbable`.
8. **Ladder death message** is cosmetic: `FallLocation.blockToFallLocation` tests `is(Blocks.LADDER)` (V/net/minecraft/world/damagesource/FallLocation.java:22), so a new ladder reports `OTHER_CLIMBABLE` (:31).

## 1. Classes, properties, registration

| product | class / ctor (vanilla visibility) | codec | Blocks line | Items line |
|---|---|---|---|---|
| ladder | LadderBlock `protected (Properties)` (blk/LadderBlock.java:36); public via NeoForge AT | simpleCodec (:26) | 1493-1497 | 405 |
| bookshelf | plain Block | Block default | 1129-1132 | 382 |
| crafting_table | CraftingTableBlock `protected (Properties)` (blk/CraftingTableBlock.java:27); public via AT | simpleCodec (:19) | 1347-1350 | 402 |
| bamboo_fence | FenceBlock `public (Properties)` (blk/FenceBlock.java:36) | simpleCodec (:28) | 4159-4168 | 423 |
| bamboo_fence_gate | FenceGateBlock `public (WoodType, Properties)` (blk/FenceGateBlock.java:66) | record: wood_type + properties (:41-43) | 4069-4078 | 969 |
| bamboo_mosaic | plain Block | Block default | 167-175 | 112 |
| bamboo_mosaic_slab | SlabBlock `public (Properties)` (blk/SlabBlock.java:43) | simpleCodec (:32) | 3867-3876 | 345 |
| bamboo_mosaic_stairs | StairBlock `protected (BlockState, Properties)` (blk/StairBlock.java:54); public via AT | record: base_state + properties (:30-31) | 3143 (`registerLegacyStair`, helper :7015-7017) | 516 |

AT = N/src/main/resources/META-INF/accesstransformergenerated.cfg:61 (CraftingTable), :93 (Ladder), :129 (Stair).
NeoForge changes the gate: `wood_type` becomes optional and a second ctor takes Optional<WoodType>, properties, open and close sounds (N/patches/net/minecraft/world/level/block/FenceGateBlock.java.patch:8,30-37). The (WoodType, Properties) ctor still sets the sound from the WoodType, overriding any `.sound()`.

All eight items are `registerBlock(Blocks.X)` -> `BlockItem` with `useBlockDescriptionPrefix()` and no extra components (Items:2325-2357). In a mod use DeferredRegister equivalents (UNCONFIRMED: not inspected here).

### Exact Properties (from Blocks.java)

Blocks.java:1493-1497
```java
   public static final Block LADDER = register(
      "ladder",
      LadderBlock::new,
      BlockBehaviour.Properties.of().forceSolidOff().strength(0.4F).sound(SoundType.LADDER).noOcclusion().pushReaction(PushReaction.DESTROY)
   );
```

Blocks.java:1129-1132
```java
   public static final Block BOOKSHELF = register(
      "bookshelf",
      BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(1.5F).sound(SoundType.WOOD).ignitedByLava()
   );
```

Blocks.java:1347-1351
```java
   public static final Block CRAFTING_TABLE = register(
      "crafting_table",
      CraftingTableBlock::new,
      BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(2.5F).sound(SoundType.WOOD).ignitedByLava()
   );
```

Blocks.java:4159-4168
```java
   public static final Block BAMBOO_FENCE = register(
      "bamboo_fence",
      FenceBlock::new,
      BlockBehaviour.Properties.of()
         .mapColor(BAMBOO_PLANKS.defaultMapColor())
         .instrument(NoteBlockInstrument.BASS)
         .strength(2.0F, 3.0F)
         .sound(SoundType.BAMBOO_WOOD)
         .ignitedByLava()
   );
```

Blocks.java:4069-4078
```java
   public static final Block BAMBOO_FENCE_GATE = register(
      "bamboo_fence_gate",
      p -> new FenceGateBlock(WoodType.BAMBOO, p),
      BlockBehaviour.Properties.of()
         .mapColor(BAMBOO_PLANKS.defaultMapColor())
         .forceSolidOn()
         .instrument(NoteBlockInstrument.BASS)
         .strength(2.0F, 3.0F)
         .ignitedByLava()
   );
```

Blocks.java:167-175
```java
   public static final Block BAMBOO_MOSAIC = register(
      "bamboo_mosaic",
      BlockBehaviour.Properties.of()
         .mapColor(MapColor.COLOR_YELLOW)
         .instrument(NoteBlockInstrument.BASS)
         .strength(2.0F, 3.0F)
         .sound(SoundType.BAMBOO_WOOD)
         .ignitedByLava()
   );
```

Blocks.java:3867-3876
```java
   public static final Block BAMBOO_MOSAIC_SLAB = register(
      "bamboo_mosaic_slab",
      SlabBlock::new,
      BlockBehaviour.Properties.of()
         .mapColor(MapColor.COLOR_YELLOW)
         .instrument(NoteBlockInstrument.BASS)
         .strength(2.0F, 3.0F)
         .sound(SoundType.BAMBOO_WOOD)
         .ignitedByLava()
   );
```

Blocks.java:3143-3143
```java
   public static final Block BAMBOO_MOSAIC_STAIRS = registerLegacyStair("bamboo_mosaic_stairs", BAMBOO_MOSAIC);
```

Stairs use `ofLegacyCopy(BAMBOO_MOSAIC)` (Blocks:7016).

## 2. Tags and data maps
Line numbers refer to Data/tags/<block|item>/<name>.json. "(indirect)" = via a nested tag.

| product | block tags | item tags |
|---|---|---|
| ladder | climbable:3, fall_damage_resetting (indirect):3, mineable/axe:26 | none |
| bookshelf | enchantment_power_provider:3, mineable/axe:10 | none |
| crafting_table | mineable/axe:20 | none |
| bamboo_fence | wooden_fences:13, fences (indirect):3, mineable/axe (indirect):44 | wooden_fences:13, fences (indirect):3 |
| bamboo_fence_gate | fence_gates:13, mineable/axe (indirect):38, maintains_farmland (indirect):15, unstable_bottom_center (indirect):3 | fence_gates:13 |
| bamboo_mosaic | mineable/axe:51 | none |
| bamboo_mosaic_slab | slabs:4, mineable/axe:52 | slabs:4 |
| bamboo_mosaic_stairs | stairs:4, mineable/axe:53 | stairs:4 |

Needed for behaviour: climbable (climbing and fall reset), enchantment_power_provider (bookshelf power), wooden_fences and fence_gates (connections), mineable/axe (tool speed).

NeoForge `c:` tags (N/src/generated/resources/data/c/tags/{block,item}/): bookshelves.json:3; player_workstations/crafting_tables.json:3; fence_gates/wooden.json:12 (explicit list, so add new gates); fences/wooden.json:3 (includes #wooden_fences automatically). Source: N/src/main/java/net/neoforged/neoforge/common/data/internal/NeoForgeBlockTagsProvider.java:36,68,71,114.

Fuel data map N/src/generated/resources/data/neoforge/data_maps/item/furnace_fuels.json: `#fence_gates`:15 =300, `#wooden_fences`:39 =300 (tag covered); by id: bamboo_mosaic:69 =300, slab:72 =150, stairs:75 =300, bookshelf:84 =300, crafting_table:114 =300, ladder:141 =300. It has `remove: #minecraft:non_flammable_wood` (:2-4), so put crimson/warped-type variants in that item tag. Vanilla equivalent: blk/entity/FuelValues.java:52-74,108 (superseded under NeoForge).

Flammability (ignite, burn) in blk/FireBlock.java: mosaic 5,20 (:321); slab (:332), gate (:342), fence (:352), stairs (:363) all 5,20; bookshelf 30,20 (:412). Ladder and crafting table have no entry. NeoForge's default methods read this same map (IBlockExtension.java:679-680,723-724).

## 3. Specific-block comparisons
| where | effect on a new block |
|---|---|
| CraftingMenu.java:105 | **breaks** (trap 1) |
| V/net/minecraft/world/entity/LivingEntity.java:1715 `belowState.is(Blocks.LADDER)` | Not used by NeoForge: the call is replaced with `isLivingOnLadder` (N/patches/.../entity/LivingEntity.java.patch:374-384), then TrapDoorBlock.isLadder -> below `makesOpenTrapdoorAboveClimbable` (TrapDoorBlock.java.patch:8-16) |
| damagesource/FallLocation.java:22 | death message only |
| level/material/FlowingFluid.java:417 `is(Blocks.LADDER)` | no effect for a LadderBlock subclass: `LiquidBlockContainer` returns true first (:410-411; SimpleWaterloggedBlock.java:18) |
| levelgen/structure/StructurePiece.java:56 (shape-check set), structures/IglooPieces.java:146 | worldgen with vanilla ladders only |
| StrongholdPieces.java:646-658,690,1160; SwampHutPiece.java:74 | places vanilla blocks only |
| crafting recipe `display()` icons: ShapedRecipe.java:90, ShapelessRecipe.java:80, TransmuteRecipe.java:186, DyeRecipe.java:145, ImbueRecipe.java:110 | recipe book shows the vanilla table icon; harmless |
| item/CreativeModeTabs.java:198-204,1014,1040,1071,1305 | add your own items to tabs |
| item/trading/VillagerTrades.java:800 (Data/villager_trade/librarian/1/emerald_bookshelf.json) | librarians sell the vanilla bookshelf only; nothing fails |
| data/ generators (BlockFamilies.java:162-174, tag providers, BlockModelGenerators.java:1472,3767,3775) | datagen only |

Enchanting: vanilla uses the tag `ENCHANTMENT_POWER_PROVIDER` (blk/EnchantingTableBlock.java:47-48), used for particles too (:66-69). NeoForge switches to `getEnchantPowerBonus` (EnchantingTableBlock.java.patch:8; EnchantmentMenu.java.patch:22), whose default is 1 if tagged (IBlockExtension.java:522-523). Tagging is enough for both. (`enchantment_power_transmitter` is about the gap block between table and shelf, not the shelf.)
Villagers: no hit for bookshelf, ladder or crafting table in entity/ai/village/poi/PoiTypes.java.
Climbing: NeoForge `isLadder` default is `state.is(BlockTags.CLIMBABLE)` (IBlockExtension.java:180-181).
Scope of search: grep of V/net and N/{src/main/java,src/client/java,patches} for these Blocks/Items constants. Comparisons made through registry ids, or by other mods, are UNCONFIRMED.

## 4. Assets
All textures are 16x16 in assets/textures/block/, no .mcmeta seen for them. Item definitions are assets/items/<name>.json, each `{"model":{"type":"minecraft:model","model":...}}`.

| product | blockstate (assets/blockstates/) | item def model | models and parent chain (assets/models/block/) | texture keys -> png |
|---|---|---|---|---|
| ladder | 4 variants facing; y 0/90/180/270 (north/east/south/west) | item/ladder -> item/generated -> builtin/generated; layer0=block/ladder | ladder.json, no parent, own elements, ambientocclusion false | particle, texture = ladder |
| bookshelf | 1 variant | block/bookshelf | bookshelf -> cube_column -> cube -> block | end = oak_planks, side = bookshelf |
| crafting_table | 1 variant | block/crafting_table | crafting_table -> cube -> block | down=oak_planks; up=crafting_table_top; north=_front; west=_front; east=_side; south=_side; particle=_front |
| bamboo_fence | multipart: post always; side_{north,east,south,west} when true | block/bamboo_fence_inventory | _post -> custom_fence_post (no parent); _side_X -> custom_fence_side_X (no parent), four separate models, no rotation; _inventory -> custom_fence_inventory -> block/block | texture = bamboo_fence; post also particle = bamboo_fence_particle |
| bamboo_fence_gate | 16 variants facing x in_wall x open, y rotation, no uvlock anywhere in the file | block/bamboo_fence_gate | {,_open,_wall,_wall_open} -> template_custom_fence_gate{,_open,_wall,_wall_open}; only the closed one parents block/block | texture = bamboo_fence_gate, particle = bamboo_fence_gate_particle |
| bamboo_mosaic | 1 variant | block/bamboo_mosaic | bamboo_mosaic -> cube_all -> cube -> block | all = bamboo_mosaic |
| bamboo_mosaic_slab | type=bottom/double/top (double -> block/bamboo_mosaic) | block/bamboo_mosaic_slab | _slab -> slab -> block; _slab_top -> slab_top | bottom, side, top = bamboo_mosaic |
| bamboo_mosaic_stairs | 40 variants facing/half/shape, x/y rotation + uvlock | block/bamboo_mosaic_stairs | _stairs -> stairs; _inner -> inner_stairs; _outer -> outer_stairs | bottom, side, top = bamboo_mosaic |

The custom_fence templates have their own UV layout, so new textures must follow bamboo_fence.png / bamboo_fence_gate.png, not a planks texture (inferred from the dedicated textures; per-face UVs not audited).

## 5. Recipes and loot (quoted, minified)
Recipe unlock advancements exist at Data/advancement/recipes/{building_blocks,decorations,redstone}/; a new recipe needs its own (ladder unlocks on stick, crafting table on tick).

`data/minecraft/recipe/ladder.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"misc","key":{"#":"minecraft:stick"},"pattern":["# #","###","# #"],"result":{"count":3,"id":"minecraft:ladder"}}
```

`data/minecraft/loot_table/blocks/ladder.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"minecraft:ladder"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/ladder"}
```

`data/minecraft/recipe/bookshelf.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"building","key":{"#":"#minecraft:planks","X":"minecraft:book"},"pattern":["###","XXX","###"],"result":{"id":"minecraft:bookshelf"}}
```

`data/minecraft/loot_table/blocks/bookshelf.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"entries":[{"type":"minecraft:alternatives","children":[{"type":"minecraft:item","conditions":[{"condition":"minecraft:match_tool","predicate":{"predicates":{"minecraft:enchantments":[{"enchantments":"minecraft:silk_touch","levels":{"min":1}}]}}}],"name":"minecraft:bookshelf"},{"type":"minecraft:item","functions":[{"add":false,"count":3.0,"function":"minecraft:set_count"},{"function":"minecraft:explosion_decay"}],"name":"minecraft:book"}]}],"rolls":1.0}],"random_sequence":"minecraft:blocks/bookshelf"}
```

`data/minecraft/recipe/crafting_table.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"misc","key":{"#":"#minecraft:planks"},"pattern":["##","##"],"result":{"id":"minecraft:crafting_table"},"show_notification":false}
```

`data/minecraft/loot_table/blocks/crafting_table.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"minecraft:crafting_table"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/crafting_table"}
```

`data/minecraft/recipe/bamboo_fence.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"misc","group":"wooden_fence","key":{"#":"minecraft:stick","W":"minecraft:bamboo_planks"},"pattern":["W#W","W#W"],"result":{"count":3,"id":"minecraft:bamboo_fence"}}
```

`data/minecraft/loot_table/blocks/bamboo_fence.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"minecraft:bamboo_fence"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/bamboo_fence"}
```

`data/minecraft/recipe/bamboo_fence_gate.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"redstone","group":"wooden_fence_gate","key":{"#":"minecraft:stick","W":"minecraft:bamboo_planks"},"pattern":["#W#","#W#"],"result":{"id":"minecraft:bamboo_fence_gate"}}
```

`data/minecraft/loot_table/blocks/bamboo_fence_gate.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"minecraft:bamboo_fence_gate"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/bamboo_fence_gate"}
```

`data/minecraft/recipe/bamboo_mosaic.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"misc","key":{"#":"minecraft:bamboo_slab"},"pattern":["#","#"],"result":{"id":"minecraft:bamboo_mosaic"}}
```

`data/minecraft/loot_table/blocks/bamboo_mosaic.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"minecraft:bamboo_mosaic"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/bamboo_mosaic"}
```

`data/minecraft/recipe/bamboo_mosaic_slab.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"building","key":{"#":"minecraft:bamboo_mosaic"},"pattern":["###"],"result":{"count":6,"id":"minecraft:bamboo_mosaic_slab"}}
```

`data/minecraft/loot_table/blocks/bamboo_mosaic_slab.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"entries":[{"type":"minecraft:item","functions":[{"add":false,"conditions":[{"block":"minecraft:bamboo_mosaic_slab","condition":"minecraft:block_state_property","properties":{"type":"double"}}],"count":2.0,"function":"minecraft:set_count"},{"function":"minecraft:explosion_decay"}],"name":"minecraft:bamboo_mosaic_slab"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/bamboo_mosaic_slab"}
```

`data/minecraft/recipe/bamboo_mosaic_stairs.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"building","key":{"#":"minecraft:bamboo_mosaic"},"pattern":["#  ","## ","###"],"result":{"count":4,"id":"minecraft:bamboo_mosaic_stairs"}}
```

`data/minecraft/loot_table/blocks/bamboo_mosaic_stairs.json:1`
```json
{"type":"minecraft:block","pools":[{"bonus_rolls":0.0,"conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"minecraft:bamboo_mosaic_stairs"}],"rolls":1.0}],"random_sequence":"minecraft:blocks/bamboo_mosaic_stairs"}
```

NeoForge override `N/src/generated/resources/data/minecraft/recipe/ladder.json:1`
```json
{"type":"minecraft:crafting_shaped","category":"misc","key":{"#":"#c:rods/wooden"},"pattern":["# #","###","# #"],"result":{"count":3,"id":"minecraft:ladder"}}
```
