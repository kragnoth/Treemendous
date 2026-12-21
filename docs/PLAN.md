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
| Undecided | Crafting tables | Probably skip, same reason as lecterns |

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
- **Crafting table, if it is ever wanted:** `CraftingMenu.stillValid` only accepts the vanilla block, so it needs a menu subclass.
