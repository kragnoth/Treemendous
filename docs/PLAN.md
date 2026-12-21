# Wood products plan

Rules for every step
- Only add. Base recipes stay exactly as they are (a plain ladder is still just sticks); wood variants get extra recipes.
- One entry per design in JEI and creative, folded into its base item, with the Shift tooltip and a design tag.
- Fold only our own items. If another mod already has a wood's version of something, do not add ours.

| Step | Products | State |
|---|---|---|
| 1 | Doors, trapdoors: 12 designs x 25 woods | Written, not compiled or tested |
| 2 | Slatted fences and gates, ladders, bookshelves, crafting tables, mosaic planks | Next |
| 3 | Shelves (all designs), chiseled bookshelves, barrels, lecterns, composters | |
| 4 | Chests, trapped chests, hanging sign designs | |

Later: gap-filling and designs for supported modded woods.

## Step 2 notes (from reading the 26.1.2 source)
- **Crafting table:** `CraftingMenu.stillValid` only accepts the vanilla block, so the screen would close at once. Use a menu subclass.
- **Recipes that would collide with base ones:** a wood's normal fence, gate, bookshelf and crafting table patterns are
  already taken. Get the wood variants from the stonecutter, or from the finished vanilla item plus planks.
- **Ladder:** extend `LadderBlock` and add `#minecraft:climbable`, or climbing through a trapdoor above it fails.
- **Bookshelf:** `#minecraft:enchantment_power_provider` is enough for enchanting.
- **Fences:** need `#minecraft:wooden_fences`; gates need `#minecraft:fence_gates` and `#c:fence_gates/wooden`.
- **Mosaic slabs and stairs:** keep them out of `wooden_slabs` and `wooden_stairs`, as vanilla does.
- **Burning:** fuel is per item (data map) and flammability is per block; ladders, bookshelves, tables and mosaic need both.

## Step 3 and 4 notes (from reading the 26.1.2 source)
Effort: shelf 1, chiseled bookshelf and barrel 1-2, lectern 2, hanging signs 3, composter 4, chests 4 (out of 5).
- **Recipes:** the base chest, barrel, composter, bookshelf and lectern recipes accept any planks or slabs, so wood
  variants need another route, as in step 2. Extra shelf and sign designs would also clash on the same stripped log.
- **Block entities:** `BlockEntityTypeAddBlocksEvent` is enough for all of them. Chests also need their own type, because
  the chest texture follows the block entity type.
- **Composter:** farmers only use the vanilla block, and NeoForge's hopper wrapper rejects others. Its loot table names
  `minecraft:composter`.
- **Trapped chest:** tag it both `c:chests/wooden` and `c:chests/trapped`, or neither.
- **Register by hand:** villager job sites, chest and composter item capabilities, fuel, flammability.
- **Chests:** cats, copper golems and donkeys only recognise vanilla's.
