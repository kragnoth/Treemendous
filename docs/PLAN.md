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
