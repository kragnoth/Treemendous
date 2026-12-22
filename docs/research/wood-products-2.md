# STEP 3-4: wood products, Minecraft 26.1.2 + NeoForge (read-only source research)

Path prefixes: `V/` = <vanilla source>/net/minecraft/ ; `A/` = <vanilla source>/assets/minecraft/ ; `D/` = <vanilla source>/data/minecraft/ ; `N/` = <NeoForge source>/NeoForge-26.1.x/ ; `NJ/` = N/src/main/java/net/neoforged/neoforge/.
Short forms: `Blocks` = V/world/level/block/Blocks.java, `Items` = V/world/item/Items.java, `BET` = V/world/level/block/entity/BlockEntityType.java, `block/X` = V/world/level/block/X.java.
Nothing was compiled or run. Anything about in-game behaviour is from reading code.

## Traps (read first)

1. **Recipe collisions.** Vanilla chest (D/recipe/chest.json), barrel, composter, chiseled bookshelf use `#minecraft:planks` / `#minecraft:wooden_slabs`; lectern uses bookshelf + `#wooden_slabs`. A per-wood recipe with the same shape collides with these. Each shelf and hanging-sign recipe is keyed only on one stripped log, so a second *design* for the same wood collides with the first (and with vanilla's for vanilla woods). Use different shapes or stonecutting. Which recipe wins a collision: UNCONFIRMED.
2. **Composter is hard-coded twice.** `V/world/entity/ai/behavior/WorkAtComposter.java:28` `blockState.is(Blocks.COMPOSTER)` gates both `makeBread` and composting: a farmer can claim a new composter and then neither composts nor bakes there. `NJ/transfer/item/ComposterWrapper.java:86` `if (!currentState.is(Blocks.COMPOSTER)) return;` so reusing NeoForge's wrapper for a new composter skips block updates, the level-7 scheduling and the fill event.
3. **Composter loot names `minecraft:composter`** in its `block_state_property` condition (D/loot_table/blocks/composter.json). Copy it and forget to rename, and bone meal is never dropped.
4. **Trapped chest tag.** NeoForge makes `minecraft:trapped_chest` = (`#c:chests/wooden` minus `#c:chests/trapped`) + tripwire hook (N/src/generated/resources/data/minecraft/recipe/trapped_chest.json; hopper.json likewise). A new trapped chest tagged wooden but not `c:chests/trapped` is treated as a plain chest. A new plain chest tagged `c:chests/wooden` will craft the **vanilla** trapped chest with a hook, colliding with any per-wood trapped recipe using the same inputs.
5. **Chest textures follow the BlockEntityType, not the block.** Added to the vanilla CHEST type, a new chest renders oak (V/client/renderer/blockentity/ChestRenderer.java:98-112).
6. **Capabilities are per block** for chests and composter (NJ/capabilities/CapabilityHooks.java:84,89). New ones expose nothing to pipes until registered.
7. **Hanging-sign textures follow WoodType.** Reusing `WoodType.DARK_OAK` gives the vanilla dark oak look. Each wood x design needs its own WoodType.
8. **Job sites:** nothing is a job site until added with `ExtendPoiTypesEvent`.
9. **Vanilla-block-only AI:** cats (chest), copper golems (chest, trapped chest), donkeys/llamas (chest item).
10. **Fuel and flammability are not inherited**: NeoForge datamap entries and method overrides needed.

## 0. Shared mechanics

### BlockEntityType reuse
- `BlockEntityType.isValid` = `validBlocks.contains(state.getBlock())` (BET:299-301); the BlockEntity constructor throws otherwise (V/world/level/block/entity/BlockEntity.java:51-63).
- `BlockEntityTypeAddBlocksEvent` (mod bus) adds blocks: NJ/event/BlockEntityTypeAddBlocksEvent.java:47. The new block's class must extend the common superclass of the type's existing blocks (:81-82, :105).
- NeoForge also makes the BlockEntityType constructor public (N/patches/net/minecraft/world/level/block/entity/BlockEntityType.java.patch:18-34) for own types.

### Job sites (PoiTypes)
- A `PoiType` holds a set of BlockStates; `TYPE_BY_STATE` maps state to type, one type per state (V/world/entity/ai/village/poi/PoiTypes.java:96-117).
- FARMER = all composter states (:125), FISHERMAN = barrel (:126), LIBRARIAN = lectern (:129). Matching is by exact block states, not tags or class.
- **Supported way:** `ExtendPoiTypesEvent` (mod bus), `addBlockToPoi(ResourceKey<PoiType>, Block)` (NJ/common/world/poi/ExtendPoiTypesEvent.java:35). It adds every state; a state already owned by another type throws (NJ/common/world/poi/PoiTypeExtender.java:35-37). Fired from NJ/internal/RegistrationEvents.java (`PoiTypeExtender.extendPoiTypes()`, :23).

### Fuel and fire
- Vanilla NeoForge burn times come from the datamap N/src/generated/resources/data/neoforge/data_maps/item/furnace_fuels.json: barrel, bookshelf, chest, chiseled_bookshelf, composter, lectern, trapped_chest = 300 (each listed by id); `#minecraft:wooden_shelves` = 300; `#minecraft:hanging_signs` = 800. So shelves and hanging signs are covered by tags; the other six products need their own entries.
- Vanilla flammability is a per-Block map (V/world/level/block/FireBlock.java:304-307): lectern 30/20 (:489), composter 5/20 (:490), the ten non-nether shelves 30/20 (:508-517; no crimson/warped entry). Chest, barrel, chiseled bookshelf, hanging signs: no entry found. Override `getFlammability` / `getFireSpreadSpeed` (NJ/common/extensions/IBlockExtension.java:679, :723).

### Tags
`mineable/axe` covers correct-tool speed. File/line for each membership is given per product. `#minecraft:hanging_signs` appears in D/tags/block/mineable/axe.json through `#all_signs`/`#all_hanging_signs`.

---

## 1. Shelf (12 designs x every wood)

**Block.** `ShelfBlock extends BaseEntityBlock implements SelectableSlotContainer, SideChainPartBlock, SimpleWaterloggedBlock` (block/ShelfBlock:49); `public ShelfBlock(BlockBehaviour.Properties)` (:64); `CODEC = simpleCodec(ShelfBlock::new)` (:50); `codec()` returns `MapCodec<ShelfBlock>` (:60). Properties FACING, POWERED, SIDE_CHAIN_PART, WATERLOGGED (:97-98).

**Vanilla Properties** (Blocks:1143-1262), e.g. oak (:1223-1232):
`of().mapColor(OAK_PLANKS.defaultMapColor()).instrument(NoteBlockInstrument.BASS).sound(SoundType.SHELF).ignitedByLava().strength(2.0F, 3.0F)`.
Only mapColor differs: acacia/bamboo/birch/cherry/oak/pale_oak use their planks colour; dark_oak/jungle/mangrove/spruce their log colour; crimson `MapColor.CRIMSON_STEM`; warped `MapColor.WARPED_STEM`.

**Item.** `registerBlock(Blocks.X_SHELF, p -> p.component(DataComponents.CONTAINER, ItemContainerContents.EMPTY))` (Items:370-381).

**Block entity.** `BlockEntityType.SHELF` (BET:235-250). `ShelfBlockEntity` public (pos,state) ctor hard-codes SHELF (V/world/level/block/entity/ShelfBlockEntity.java:38-39). **The event is enough**; block class must be ShelfBlock or a subclass. No exact-block checks in the entity. Renderer is per type (V/client/renderer/blockentity/BlockEntityRenderers.java:60). Item capability is per type (CapabilityHooks.java:119), so inherited.

**Tags.** Block and item `#minecraft:wooden_shelves` (D/tags/block/wooden_shelves.json:11, D/tags/item/wooden_shelves.json:11 for oak). **Required (block tag):** side-chaining tests `state.is(BlockTags.WOODEN_SHELVES)` (block/ShelfBlock:268-269). Item tag gives fuel. `mineable/axe` includes the shelves via the tag. New shelves of any design will chain with each other and with vanilla shelves (max 3, :273-275).

**Exact-block comparisons.** None that affect behaviour. Only lists: FireBlock.java:508 onward (flammability), creative tabs (V/world/item/CreativeModeTabs.java:1073-1084, 1266), datagen.

**Files.** Blockstate A/blockstates/<id>.json, multipart (24 parts): `block/<id>` always; `_unpowered` when powered=false; `_unconnected`/`_left`/`_center`/`_right` when powered=true by side_chain; y rotation by facing.
Models (7): A/models/block/oak_shelf{,_unpowered,_unconnected,_left,_center,_right,_inventory}.json, each `-> block/template_shelf_{body,unpowered,unconnected,left,center,right,inventory} -> block/block`. Keys: `all` = block/oak_shelf (32x32), `particle` = block/stripped_oak_log.
Item def A/items/oak_shelf.json: `minecraft:model` -> block/oak_shelf_inventory. Atlas: blocks (A/atlases/blocks.json). A "design" is just the `all` texture.

**Recipe / loot.**
`D/recipe/oak_shelf.json` lines 1-17:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "group": "shelf",
  "key": {
    "#": "minecraft:stripped_oak_log"
  },
  "pattern": [
    "###",
    "   ",
    "###"
  ],
  "result": {
    "count": 6,
    "id": "minecraft:oak_shelf"
  }
}
```
`D/loot_table/blocks/oak_shelf.json` lines 1-21:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:oak_shelf"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/oak_shelf"
}
```

---

## 2. Chiseled bookshelf

**Block.** `ChiseledBookShelfBlock extends BaseEntityBlock implements SelectableSlotContainer` (block/ChiseledBookShelfBlock:34); `public` ctor (Properties) (:64); CODEC (:35); `MapCodec<ChiseledBookShelfBlock>` (:50). Properties: FACING + SLOT_0..5_OCCUPIED (:159-161).
**Properties** (Blocks:1133-1142): `of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(1.5F).sound(SoundType.CHISELED_BOOKSHELF).ignitedByLava()`.
**Item.** `p.component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)` (Items:383-385).
**Block entity.** CHISELED_BOOKSHELF (BET:232-234); public ctor hard-codes it (V/world/level/block/entity/ChiseledBookShelfBlockEntity.java:32). **Event is enough.** `updateState` uses the current state's slot properties (:35-45), so a subclass works. `stillValid` is generic (:114-115). Item capability per type (CapabilityHooks.java:112).
**Tags.** `mineable/axe` (D/tags/block/mineable/axe.json:55). Behaviour depends on item tag `#minecraft:bookshelf_books` (block/ChiseledBookShelfBlock:86), unchanged. Optional `c:bookshelves` (NeoForge's block list is only `minecraft:bookshelf`).
**Exact-block comparisons.** No behaviour check. Comparator advancement lists only vanilla (V/data/advancements/packs/VanillaAdventureAdvancements.java:749-760), so new ones do not count. Vanilla chiseled bookshelf is not in the enchantment power provider tag setup (V/data/tags/VanillaBlockTagsProvider.java:1282 lists only BOOKSHELF).
**Files.** Blockstate multipart (52 parts): base `block/chiseled_bookshelf` (uvlock) per facing plus occupied/empty model per slot (top/bottom x left/mid/right).
`block/chiseled_bookshelf -> block/block` keys top=block/chiseled_bookshelf_top, side=block/chiseled_bookshelf_side, particle=#top.
`block/chiseled_bookshelf_inventory -> block/block` adds front=block/chiseled_bookshelf_empty.
12 slot models `..._{occupied,empty}_slot_{top,bottom}_{left,mid,right} -> block/template_chiseled_bookshelf_slot_{..}` (no further parent), `texture` = block/chiseled_bookshelf_occupied or _empty.
Item def: `minecraft:model` -> block/chiseled_bookshelf_inventory. Blocks atlas. Paths under A/models/block/.
**Recipe / loot** (silk touch only; no survives_explosion).
`D/recipe/chiseled_bookshelf.json` lines 1-16:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "building",
  "key": {
    "#": "#minecraft:planks",
    "X": "#minecraft:wooden_slabs"
  },
  "pattern": [
    "###",
    "XXX",
    "###"
  ],
  "result": {
    "id": "minecraft:chiseled_bookshelf"
  }
}
```
`D/loot_table/blocks/chiseled_bookshelf.json` lines 1-33:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:match_tool",
          "predicate": {
            "predicates": {
              "minecraft:enchantments": [
                {
                  "enchantments": "minecraft:silk_touch",
                  "levels": {
                    "min": 1
                  }
                }
              ]
            }
          }
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:chiseled_bookshelf"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/chiseled_bookshelf"
}
```

---

## 3. Barrel

**Block.** `BarrelBlock extends BaseEntityBlock` (block/BarrelBlock:27); `public` ctor (:37); CODEC (:28); `MapCodec<BarrelBlock>` (:33). Properties FACING, OPEN (:94-95).
**Properties** (Blocks:5326-5330): `of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(2.5F).sound(SoundType.WOOD).ignitedByLava()`.
**Item.** CONTAINER EMPTY (Items:2069).
**Block entity.** BARREL (BET:214); ctor hard-codes it (V/world/level/block/entity/BarrelBlockEntity.java:56-57). **Event is enough.** Openers counter checks the menu's container, not the block (:46-49). Item capability per type (CapabilityHooks.java:111).
**Job site.** FISHERMAN: `addBlockToPoi(PoiTypes.FISHERMAN, block)`.
**Tags.** `mineable/axe` (D/tags/block/mineable/axe.json:5), `guarded_by_piglins` (D/tags/block/guarded_by_piglins.json:5; used on break, block/Block.java:519-520). Optional `c:barrels/wooden`, `c:villager_job_sites` (N/src/generated/resources/data/c/tags/).
**Exact-block comparisons.** Only POI (PoiTypes.java:126), fuel, loot/recipe datagen. Piglin anger on open is in the class (block/BarrelBlock:49). Sounds are fixed BARREL_OPEN/CLOSE (BarrelBlockEntity.java:31).
**Files.** 12 variants facing x open with x/y rotations (A/blockstates/barrel.json).
`block/barrel` and `block/barrel_open -> block/cube_bottom_top -> block/cube -> block/block`; bottom=block/barrel_bottom, side=block/barrel_side, top=block/barrel_top or barrel_top_open. Item def -> block/barrel. Blocks atlas.
**Recipe / loot.**
`D/recipe/barrel.json` lines 1-16:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "key": {
    "P": "#minecraft:planks",
    "S": "#minecraft:wooden_slabs"
  },
  "pattern": [
    "PSP",
    "P P",
    "PSP"
  ],
  "result": {
    "id": "minecraft:barrel"
  }
}
```
`D/loot_table/blocks/barrel.json` lines 1-30:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "functions": [
            {
              "function": "minecraft:copy_components",
              "include": [
                "minecraft:custom_name"
              ],
              "source": "block_entity"
            }
          ],
          "name": "minecraft:barrel"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/barrel"
}
```

---

## 4. Lectern

**Block.** `LecternBlock extends BaseEntityBlock` (block/LecternBlock:44); ctor `protected` in vanilla (:65), **made public** by N/src/main/resources/META-INF/accesstransformergenerated.cfg:94; CODEC (:45); `MapCodec<LecternBlock>` (:61). Properties FACING, POWERED, HAS_BOOK (:117-118).
**Properties** (Blocks:5370-5374): same as barrel (WOOD, BASS, 2.5F, SoundType.WOOD, ignitedByLava).
**Item.** `registerBlock(Blocks.LECTERN)`, no extra components (Items:869).
**Block entity.** LECTERN (BET:217), op-only NBT (BET:274); ctor hard-codes it (V/world/level/block/entity/LecternBlockEntity.java:131). **Event is enough**; no exact-block checks.
**Menu / book / redstone.** `LecternMenu.stillValid` -> entity's access (V/world/inventory/LecternMenu.java:86-87) -> `Container.stillValidBlockEntity(..) && hasBook()` (LecternBlockEntity.java:95-96): passes. Book insert uses item tag `#lectern_books` (block/LecternBlock:227). Page pulse uses `state.getBlock()` to schedule and notify (block/LecternBlock:155-169): works. Comparator reads the entity (:204). Renderer is per type (BlockEntityRenderers.java:42) and reads LecternBlock properties: works.
**Job site.** LIBRARIAN (PoiTypes.java:129).
**Tags.** `mineable/axe` (D/tags/block/mineable/axe.json:27); item tag `lectern_books` (D/tags/item/lectern_books.json) is about books, unchanged.
**Exact-block comparisons.** POI, fuel (V/world/level/block/entity/FuelValues.java:65), flammability (FireBlock.java:489). Nothing else found.
**Files.** 4 facing variants. `block/lectern -> block/block`; particle=block/lectern_sides, bottom=block/oak_planks, base=block/lectern_base, front=block/lectern_front, sides=block/lectern_sides, top=block/lectern_top (A/models/block/lectern.json:15-22). Item def -> block/lectern. Blocks atlas. The book is entity-rendered from `entity/enchantment/enchanting_table_book` on the **blocks** atlas (V/client/renderer/blockentity/EnchantTableRenderer.java:21; A/atlases/blocks.json); shared, no new file.
**Recipe / loot.**
`D/recipe/lectern.json` lines 1-16:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "redstone",
  "key": {
    "B": "minecraft:bookshelf",
    "S": "#minecraft:wooden_slabs"
  },
  "pattern": [
    "SSS",
    " B ",
    " S "
  ],
  "result": {
    "id": "minecraft:lectern"
  }
}
```
`D/loot_table/blocks/lectern.json` lines 1-21:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:lectern"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/lectern"
}
```

---

## 5. Composter

**Block.** `ComposterBlock extends Block implements WorldlyContainerHolder` (block/ComposterBlock:44); `public` ctor (:195); CODEC (:45); `MapCodec<ComposterBlock>` (:63). Property LEVEL 0-8 (:357-358).
**Properties** (Blocks:5755-5759): `of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(0.6F).sound(SoundType.WOOD).ignitedByLava()`.
**Item.** `registerBlock(Blocks.COMPOSTER)` (Items:2068).
**Block entity.** None.
**Inventory / bone meal.** Vanilla hoppers use `WorldlyContainerHolder.getContainer` (V/world/level/block/entity/HopperBlockEntity.java:375-379; InputContainer is block/ComposterBlock:397, OutputContainer :442). These use `this.state` and static helpers, so a subclass works; extraction produces `Items.BONE_MEAL`. Hand use and `extractProduce` have no block identity check. Compost chances are item-based (NeoForge COMPOSTABLES datamap, N/patches/.../ComposterBlock.java.patch).
**NeoForge capability.** Registered only for `Blocks.COMPOSTER` (CapabilityHooks.java:82-84). `ComposterWrapper.get` is public but its commit step bails for other blocks (ComposterWrapper.java:86; it writes states with flags 0 at :118, so clients and neighbours are not told). Write an own ResourceHandler (or mixin). ComposterWrapper is `@ApiStatus.Internal`.
**Villager.** Job site FARMER (PoiTypes.java:125); behaviour check at WorkAtComposter.java:28 fails (trap 2). NeoForge's patch to that file changes only item selection, adding no block hook. Needs a mixin.
**Tags.** `mineable/axe` (D/tags/block/mineable/axe.json:19). Optional `c:villager_job_sites`.
**Files.** Multipart: always `block/composter`; `_contents1..7` at level 1-7; `_contents_ready` at 8. `block/composter -> block/block`: particle/side=block/composter_side, top=composter_top, bottom/inside=composter_bottom (A/models/block/composter.json:3-9). Contents models have no parent: particle/inside=block/composter_compost (ready: inside=composter_ready). A new wood can reuse the vanilla contents models. Item def -> block/composter. Blocks atlas.
**Recipe / loot.**
`D/recipe/composter.json` lines 1-15:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "key": {
    "#": "#minecraft:wooden_slabs"
  },
  "pattern": [
    "# #",
    "# #",
    "###"
  ],
  "result": {
    "id": "minecraft:composter"
  }
}
```
`D/loot_table/blocks/composter.json` lines 1-40:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "entries": [
        {
          "type": "minecraft:item",
          "functions": [
            {
              "function": "minecraft:explosion_decay"
            }
          ],
          "name": "minecraft:composter"
        }
      ],
      "rolls": 1.0
    },
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "block": "minecraft:composter",
          "condition": "minecraft:block_state_property",
          "properties": {
            "level": "8"
          }
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:bone_meal"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/composter"
}
```

---

## 6. Chest

**Block.** `ChestBlock extends AbstractChestBlock<ChestBlockEntity> implements SimpleWaterloggedBlock` (block/ChestBlock:62). Ctor `protected ChestBlock(Supplier<BlockEntityType<? extends ChestBlockEntity>>, SoundEvent open, SoundEvent close, Properties)` (:136-141), public under NeoForge (accesstransformergenerated.cfg:55). CODEC (open_sound, close_sound, properties) rebuilds a plain ChestBlock with `BlockEntityType.CHEST` (:63-70): a subclass should override `codec()` (`MapCodec<? extends ChestBlock>`, :132). Properties FACING, TYPE, WATERLOGGED (:374-375).
**Properties** (Blocks:1326-1330): factory `new ChestBlock(() -> BlockEntityType.CHEST, SoundEvents.CHEST_OPEN, SoundEvents.CHEST_CLOSE, p)`; `of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(2.5F).sound(SoundType.WOOD).ignitedByLava()`.
**Item.** CONTAINER EMPTY (Items:401).
**Block entity.** CHEST (BET:23-35). `ChestBlockEntity(pos,state)` hard-codes CHEST; a `protected (type,pos,state)` ctor exists (V/world/level/block/entity/ChestBlockEntity.java:64-70). No exact-block checks (sounds use `instanceof ChestBlock`, :35-44). The event works for function but not for textures (trap 5). **Recommended: own BlockEntityType**, supplier pointing to it, override `newBlockEntity` and `codec`; the ticker follows the supplier (block/ChestBlock:327-329).
**Pairing.** `chestCanConnectTo` = `blockState.is(this)` (:187-188): pairs only with the identical block. Correct for per-wood chests, no mixed doubles. NeoForge mirror fix is in the class (N/patches/.../ChestBlock.java.patch).
**Menu.** `ChestMenu.stillValid` -> `container.stillValid` (V/world/inventory/ChestMenu.java:70-71): generic, passes. Openers counter requires a ChestMenu holding this entity (ChestBlockEntity.java:53-60).
**Hopper.** `container instanceof ChestBlockEntity && block instanceof ChestBlock` (HopperBlockEntity.java:385-386): subclass passes, double chests work.
**Capability.** Register `Capabilities.Item.BLOCK` per new block (vanilla list CapabilityHooks.java:86-99; its combiner is private). `VanillaContainerWrapper` already handles doubles by `instanceof ChestBlockEntity` (NJ/transfer/item/VanillaContainerWrapper.java:227-230).
**Rendering.**
- Type -> renderer: CHEST and TRAPPED_CHEST -> ChestRenderer (BlockEntityRenderers.java:38,40). An own type needs a renderer registration.
- Vanilla choice: copper block class, ender entity, Christmas, `instanceof TrappedChestBlockEntity`, else REGULAR (ChestRenderer.java:98-112); sprites in V/client/renderer/Sheets.java:85-87 and `chooseSprite` :173-184.
- NeoForge hook: override `protected getCustomSprite(blockEntity, renderState)` in a ChestRenderer subclass (N/patches/net/minecraft/client/renderer/blockentity/ChestRenderer.java.patch:8,17,32). It overrides Christmas too; return null during `xmasTextures` to keep the seasonal look (ChestRenderer.java:52-54).
- Sprite id: `Sheets.CHEST_MAPPER.apply(Identifier)` (Sheets:54) -> `textures/entity/chest/<name>.png` in your namespace, on atlas `textures/atlas/chest.png` (Sheets:34; A/atlases/chests.json is a directory source for `entity/chest`). Three 64x64 files: `<n>`, `<n>_left`, `<n>_right`.
- Item: special model `{"type":"minecraft:chest","texture":"ns:name"}` resolves through CHEST_MAPPER (V/client/renderer/special/ChestSpecialRenderer.java:88-91). JSON only.
- Non-placed rendering (minecart, held by enderman, display): register in `RegisterBlockModelsEvent` (N/src/client/java/net/neoforged/neoforge/client/event/RegisterBlockModelsEvent.java); vanilla entries at V/client/renderer/block/BuiltInBlockModels.java:154. `createChest(MultiblockChestResources)` is public (accesstransformergenerated.cfg:299); the Christmas variant helper is not listed.
**Exact-block comparisons (new chest "fails" = does not get the behaviour).**
- Cats sit only on `Blocks.CHEST`: V/world/entity/ai/goal/CatSitOnBlockGoal.java:51. **Fails.** (The cat-blocks-lid check is by entity, block/ChestBlock:340-343, but cats will not walk there.)
- Copper golem destination `Blocks.CHEST || Blocks.TRAPPED_CHEST`: V/world/entity/animal/golem/CopperGolemAi.java:44. **Fails.**
- Chested horse/donkey/llama accepts only `Items.CHEST`: V/world/entity/animal/equine/AbstractChestedHorse.java:128,157; dispenser V/core/dispenser/DispenseItemBehavior.java:99-100. **Fails.**
- Vanilla recipes naming `minecraft:chest` (V/data/recipes/packs/VanillaRecipeProvider.java:604-631,1103,1618,1980): NeoForge replaces ingredients with `c:chests/wooden` for hopper, shulker box, chest minecart, chest boats, trapped chest, copper chest (N/src/generated/resources/data/minecraft/recipe/). Tag to opt in (see trap 4). Vanilla recipe files stay untouched.
- Worldgen/structure uses (StructurePiece.java:423,469; MonsterRoomFeature.java:77,84; other features): irrelevant to player blocks.
**Tags.** `mineable/axe` (D/tags/block/mineable/axe.json:15), `guarded_by_piglins` (D/tags/block/guarded_by_piglins.json:6). `features_cannot_replace` (:5) is worldgen only. Optional `c:chests/wooden` (N/src/generated/resources/data/c/tags/block/chests/wooden.json:3; item twin).
**Files.** Blockstate single variant -> `block/chest`, which has only `particle`=block/oak_planks (no parent). Item def A/items/chest.json: `select` on `local_time` MM-dd (12-24..26 -> christmas), fallback `special` with base `item/chest`, texture `minecraft:normal`. `item/chest -> item/template_chest` (display only), particle=block/oak_planks. Entity textures A/textures/entity/chest/normal{,_left,_right}.png.
**Recipe / loot.**
`D/recipe/chest.json` lines 1-15:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "key": {
    "#": "#minecraft:planks"
  },
  "pattern": [
    "###",
    "# #",
    "###"
  ],
  "result": {
    "id": "minecraft:chest"
  }
}
```
`D/loot_table/blocks/chest.json` lines 1-30:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "functions": [
            {
              "function": "minecraft:copy_components",
              "include": [
                "minecraft:custom_name"
              ],
              "source": "block_entity"
            }
          ],
          "name": "minecraft:chest"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/chest"
}
```

---

## 7. Trapped chest

**Block.** `TrappedChestBlock extends ChestBlock` (block/TrappedChestBlock:19); `public` ctor (Properties) (:27) hard-codes `BlockEntityType.TRAPPED_CHEST` (:28); `newBlockEntity` returns `TrappedChestBlockEntity`; CODEC simpleCodec (:20); `codec()` is `MapCodec<TrappedChestBlock>` (:23), so a subclass **cannot** narrow it to its own type (generics are invariant); leave it or use an unchecked cast. Alternative: extend ChestBlock and copy the signal methods. Properties as chest.
**Properties** (Blocks:2859-2863): WOOD, BASS, 2.5F, SoundType.WOOD, ignitedByLava.
**Item.** CONTAINER EMPTY (Items:884).
**Block entity.** TRAPPED_CHEST (BET:36). With the event alone, redstone works but the texture is vanilla trapped. For own textures with an own type: `TrappedChestBlockEntity` has only a fixed-type ctor (V/world/level/block/entity/TrappedChestBlockEntity.java:13-15). Either extend `ChestBlockEntity` (protected ctor) and copy `signalOpenCount` (:22-33), or subclass the trapped entity and override `getType()` (not final, BlockEntity.java:258; NeoForge validates through `getType()`, N/patches/.../BlockEntity.java.patch). The override route is UNCONFIRMED in practice (it runs during the super constructor).
**Pairing, menu, hopper, capability, rendering.** As chest; vanilla trapped capability entry is CapabilityHooks.java:90. Does not pair with the plain chest.
**Exact-block comparisons.** CopperGolemAi.java:44 (fails). Fuel/loot only otherwise. Cats never sit on vanilla trapped chests either.
**Tags.** `mineable/axe` (D/tags/block/mineable/axe.json:35), `guarded_by_piglins` (:9 of that tag). `c:chests/trapped` AND `c:chests/wooden`, or neither.
**Files.** As chest: `block/trapped_chest` (particle oak_planks), `item/trapped_chest -> item/template_chest`, texture `minecraft:trapped`; A/textures/entity/chest/trapped{,_left,_right}.png.
**Recipe / loot.** Vanilla JSON below; NeoForge's override is in trap 4.
`D/recipe/trapped_chest.json` lines 1-11:
```json
{
  "type": "minecraft:crafting_shapeless",
  "category": "redstone",
  "ingredients": [
    "minecraft:chest",
    "minecraft:tripwire_hook"
  ],
  "result": {
    "id": "minecraft:trapped_chest"
  }
}
```
`D/loot_table/blocks/trapped_chest.json` lines 1-30:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "functions": [
            {
              "function": "minecraft:copy_components",
              "include": [
                "minecraft:custom_name"
              ],
              "source": "block_entity"
            }
          ],
          "name": "minecraft:trapped_chest"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/trapped_chest"
}
```

---

## 8. Hanging signs (dark oak and mangrove designs)

**Blocks.** `CeilingHangingSignBlock extends SignBlock implements HangingSignBlock` (block/CeilingHangingSignBlock:44), `public (WoodType, Properties)` (:61), CODEC with `wood_type` (:45-46), properties ROTATION, ATTACHED, WATERLOGGED (:169-170). `WallHangingSignBlock` (:39), `public (WoodType, Properties)` (:54), CODEC (:40-41), FACING, WATERLOGGED (:168-169). Both ctors apply `type.hangingSignSoundType()` (:62 / :55).
**Properties.** Dark oak ceiling (Blocks:1658-1668) and mangrove (:1690-1700): `of().mapColor(<LOG>.defaultMapColor()).forceSolidOn().instrument(NoteBlockInstrument.BASS).noCollision().strength(1.0F).ignitedByLava()`. Wall (:1778-1788, :1800-1810): `wallVariant(standing, true)` + the same chain. `wallVariant` = `of().overrideLootTable(standing.getLootTable()).overrideDescription(standing.getDescriptionId())` (Blocks:7023-7029).
**Item.** `new HangingSignItem(block, wallBlock, p)` with `new Item.Properties().stacksTo(16)` (Items:1296-1304).
**Block entity.** HANGING_SIGN (BET:69-96); `HangingSignBlockEntity` ctor hard-codes it (V/world/level/block/entity/HangingSignBlockEntity.java:13). **Event is enough** for both blocks (common superclass SignBlock).
**WoodType.** Record + static registry; `CODEC` resolves by name (V/world/level/block/state/properties/WoodType.java:11-15). `register` is public under NeoForge (accesstransformer.cfg:252; vanilla private :69). Use namespaced names such as `ns:birch_darkoak`.
**Rendering by WoodType.**
- Renderer builds models for every `WoodType.values()` (V/client/renderer/blockentity/HangingSignRenderer.java:54-59) and picks sprite by type (:122-125); layer definitions likewise (V/client/model/geom/LayerDefinitions.java:558-564). Geometry does not depend on wood (:139-176), so the two "designs" are textures only.
- Sprite maps are built when Sheets loads (Sheets:65-67). Call `Sheets.addWoodType` in client setup, enqueued (N/patches/net/minecraft/client/renderer/Sheets.java.patch:26, note "Not threadsafe").
- NeoForge parses the name as an Identifier (Sheets.java.patch:8,13; ModelLayers.java.patch:8-20).
- Textures: `assets/<ns>/textures/entity/signs/hanging/<name>.png` (64x32) on atlas `textures/atlas/signs.png` (A/atlases/signs.json: directory `entity/signs`); edit screen `textures/gui/hanging_signs/<name>.png` (16x16) (N/patches/.../HangingSignEditScreen.java.patch).
- Non-placed rendering: vanilla registers per wood (BuiltInBlockModels.java:141-152, 295-302); `createSigns` / `createCeilingHangingSign` / `createWallHangingSign` are public (accesstransformergenerated.cfg:298,312,316); register through `RegisterBlockModelsEvent`.
**Exact-block comparisons.** None behavioural. Attachment uses tags: `WALL_HANGING_SIGNS` (block/WallHangingSignBlock:111), `ALL_HANGING_SIGNS` (block/CeilingHangingSignBlock:101). Item uses `instanceof WallHangingSignBlock` (V/world/item/HangingSignItem.java). UpgradeData.java:301-314 lists vanilla signs for old-chunk fixing; irrelevant.
**Tags (required).** Block `ceiling_hanging_signs` (D/tags/block/ceiling_hanging_signs.json:9 dark oak, :13 mangrove), `wall_hanging_signs` (D/tags/block/wall_hanging_signs.json:9, :13); they feed `all_hanging_signs`, `all_signs`, `mineable/axe`. Item `hanging_signs` (D/tags/item/hanging_signs.json:9, :13), gives fuel.
**Files** (dark oak; mangrove identical in shape). Blockstates `dark_oak_hanging_sign` and `dark_oak_wall_hanging_sign`, both single variant -> `block/dark_oak_hanging_sign` (no parent, only particle=block/stripped_dark_oak_log). Item def (standing only) -> `item/dark_oak_hanging_sign -> item/generated -> builtin/generated`, layer0=item/dark_oak_hanging_sign (items atlas; A/atlases/items.json).
**Recipe / loot** (wall variants have no loot file).
`D/recipe/dark_oak_hanging_sign.json` lines 1-18:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "group": "hanging_sign",
  "key": {
    "#": "minecraft:stripped_dark_oak_log",
    "X": "minecraft:iron_chain"
  },
  "pattern": [
    "X X",
    "###",
    "###"
  ],
  "result": {
    "count": 6,
    "id": "minecraft:dark_oak_hanging_sign"
  }
}
```
`D/recipe/mangrove_hanging_sign.json` lines 1-18:
```json
{
  "type": "minecraft:crafting_shaped",
  "category": "misc",
  "group": "hanging_sign",
  "key": {
    "#": "minecraft:stripped_mangrove_log",
    "X": "minecraft:iron_chain"
  },
  "pattern": [
    "X X",
    "###",
    "###"
  ],
  "result": {
    "count": 6,
    "id": "minecraft:mangrove_hanging_sign"
  }
}
```
`D/loot_table/blocks/dark_oak_hanging_sign.json` lines 1-21:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:dark_oak_hanging_sign"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/dark_oak_hanging_sign"
}
```
`D/loot_table/blocks/mangrove_hanging_sign.json` lines 1-21:
```json
{
  "type": "minecraft:block",
  "pools": [
    {
      "bonus_rolls": 0.0,
      "conditions": [
        {
          "condition": "minecraft:survives_explosion"
        }
      ],
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:mangrove_hanging_sign"
        }
      ],
      "rolls": 1.0
    }
  ],
  "random_sequence": "minecraft:blocks/mangrove_hanging_sign"
}
```

---

## Difficulty

| Product | Rating (1-5) | Why |
|---|---|---|
| Shelf | 1 | Event + tags + JSON + textures. Recipe design for 12 designs is the only snag. |
| Chiseled bookshelf | 1-2 | Same pattern; many models. |
| Barrel | 1-2 | Plus POI. |
| Lectern | 2 | Plus POI; access-widened ctor (NeoForge provides it). |
| Hanging signs | 3 | WoodType per wood x design, client registration, two blocks each. |
| Composter | 4 | Mixin for farmer, own capability handler, loot rename. |
| Chest | 4 | Own BE type, renderer, 3 textures, capability; mixins for cats/golem/donkey parity. |
| Trapped chest | 4 | Chest work plus the fixed-type entity and tag/recipe trap. |

## UNCONFIRMED
- No in-game or compile verification of anything.
- Recipe-collision resolution order.
- The `getType()` override route for a trapped chest entity.
- Whether custom block codecs must also be registered in the block type registry (not checked).
- "Nothing else compares the specific block" rests on text searches for `Blocks.<NAME>`, `Items.<NAME>`, `BlockEntityType.<NAME>` and `instanceof`; data-driven checks in structure/advancement JSON were only partly reviewed.
