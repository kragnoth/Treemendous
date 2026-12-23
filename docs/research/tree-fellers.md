# Tree-felling compatibility for Treemendous branches

Source read 2026-12-21. Statements are from source unless marked **(page)** = mod page only, or **(unverified)**. Nothing was run in game. No code copied.

Design tested: branch + leafy branch in block tag `#minecraft:logs` (not the item tag); leafy also in block `#minecraft:leaves`; twigs in neither; not `RotatedPillarBlock`; no `persistent`/`distance`; unsupported branches break one tick later and drop one log.

## Verdicts

| Mod | Reach | MC (evidence) | Licence | Verdict |
|---|---|---|---|---|
| FallingTree | 73.6M CF | 1.21.1, 26.1.2 (branches; page) | LGPL-3 | **Works**, limbs fall through our support check. One quirk when a limb itself is hit |
| Tree Harvester (+Collective) | 35.2M CF | 1.21.1, 26.1.2 (branches; page) | ARR | **Works fully**; each branch costs axe durability, hunger and break time |
| Panda's Falling Trees | 16.4M CF | Source on master is a 1.0.0 rewrite for 26.2; page lists up to 1.21.x, no 26.1 | GPL-3 | **Works, and only because branches are in the logs tag** (rewrite; older releases unverified) |
| HT's TreeChop | page not fetched | 1.21.1 (gradle.properties); no 26.1 branch seen | MIT | **Works**; branches raise the number of chops needed |
| FTB Ultimine | page not fetched | 1.21.1 branch; main = 26.1-26.1.2 | ARR | **Works**, limbs fall through support check |
| Veinminer (Miraculixx) | - | `backport/1.21.1`, `ver/26.1` (read main, 26.4) | AGPL-3 (gradle.properties) | **Works** if the server adds its "Logs" preset; ores only by default |
| Vein Mining (enchantment, Illusive) | page not fetched | 1.21.x branch (last commit 2024-07); 26.1 unverified | LGPL-3 | **Works**, limbs fall through support check |
| Profet's Timber + Enchanted Timber | 9.5K / 5.6K CF | 26.x and 1.21.x (page) | ARR-style | **Partly**: tree falls, limbs pop separately. Tag fixes our 13 woods, not vanilla woods |
| Dynamic Trees | - | 1.21.1, `develop/26.1.2` | MIT | **No interaction**: its trees are its own blocks, so our converter's output is not involved |
| Server Tree Feller | 20K MR | 1.21.1, 26.1.2 (page) | LGPL-3 | Expected to work: uses `#minecraft:logs` **(page)** |
| Tree Capitator enchantment | 1.7K CF | 1.21.1 (page) | MIT | Expected to work: logs + leaves tags **(page)**; its anti-build shape checks are unverified |
| ChopChopChop | 950 MR | 1.21.1 (page) | MIT | Logs tag **(page)**; default 64-log animation limit reached sooner |
| timberrr! | 284 MR | 1.21.1 (page) | CC0 | Works on "any log" **(page)**; side-chipping on a thin branch unverified |
| Veinminer++ | 20K CF | 26.1.x (page) | MIT | "Fells only with leaves attached" **(page)**; matching unverified |
| All-in-One VeinMiner & TreeFeller | 302K CF | 26.1.2 (page) | ARR | **Unverified**, no source or method published |
| Timber: Enchantment addon (datapack) | 40K MR | 1.21.x, 26.1.x (page) | ARR | **Unverified**; 500-block default limit includes branches if it uses the logs tag |

No mod read casts a log to `RotatedPillarBlock` or reads `persistent`/`distance` without a `hasProperty`/optional check, so **no crash was found**. No path gives **double drops**.

## Why there are no double drops
All readers remove the block in the same tick they drop it (or skip a position whose block changed). Our check runs a tick later, and vanilla does not tick a block that is no longer there. Delayed vein miners (Veinminer) re-check the block before breaking, so a branch that already popped is skipped.

## Per mod

### FallingTree (`TreeBuilder`, `FallingTreeCommonsImpl`, `InstantaneousTreeBreakingHandler`)
- Log = default non-stripped logs set + config; leaf = `#minecraft:leaves`. Log is tested before leaf, so a leafy branch counts as a log.
- 26 neighbours, scan limit 500, break limit 100 (over = abort). `allowMixedLogs` is **false by default**, so only the exact block hit is followed: hitting oak_log never collects oak_branch.
- Needs 1 leaf-tag block around the top log; persistent leaves count by default. Leafy branches satisfy it safely (persistent flag read as optional).
- Durability per collected block. Result: trunk logs are paid for, limbs drop free via our support check.
- Quirk: hitting a plain branch makes the *branch network* the "tree": connected same-type branches break, 1 durability each, trunk stays.
- With `allowMixedLogs=true` branches are felled directly, and count toward the 100 limit.
- `FALL_BLOCK` modes turn leaf-tagged blocks near logs into falling blocks, so a leafy branch may land as a block (unverified in game).

### Tree Harvester (`Util`, `TreeProcessing`, `LeafProcessing`)
- Log = `#minecraft:logs` (or an axe-mineable pillar), name must not contain "stripped". Leaf = `#minecraft:leaves` or `LeavesBlock`.
- Same wood = first word of the **translated display name** matches, else both blocks share a tag ending `_logs` whose wood name is in both description ids. English names match ("Oak Log"/"Oak Branch"). In languages where the wood is not the first word this fails unless the shared tag exists.
- 26 neighbours plus a scan two blocks up, no log cap by default. Needs more than 8 leaves within 2 blocks of the trunk; leafy branches count as leaves here. Any *persistent* leaf there cancels felling; leafy branches have no such property, so they are fine.
- Drops through the loot table with the tool, then removes. 1 durability and exhaustion per log; break time grows 0.2x per log counted in the 5x5 column.
- "Connected to a building" looks for planks/stairs/slabs/doors/trapdoors only: twigs and branches do not trigger it.

### Panda's Falling Trees (rewrite: `MinecraftTreeWorld`, `TrunkGraph`, `Canopy`, `Structures`, `TreeFeller`)
- Log = `#minecraft:logs`, tested before leaves. 26 neighbours, max 256 logs, 512 leaves, needs 3 leaves.
- Any non-log, non-leaf, non-decoration block touching the tree is "foreign". A face-connected group of **6 or more** means a player build and the tree refuses to fall. So **plain branches outside the logs tag would stop trees falling**.
- Twigs are foreign, but separate twigs are separate groups. Only 6+ twigs touching face to face would block felling.
- Rejects any 3x3 sheet of logs. Offshoots clustered around a 2x2 trunk could in theory form one.
- By default the whole cut section must be separated from the ground; a branch resting on soil counts as a root and keeps the tree standing.
- Drops collected before removal, updates only after everything is gone: no doubles. 1 durability per log.

### HT's TreeChop (`ChopUtil`, `LazyTreeData`, `FellTreeResult`, `TreeLeavesBehavior`)
- Log = config list, default `#minecraft:logs`; leaves default `#minecraft:leaves`. Max 1024 each. Leafy branches sit in both sets; second visit finds air, so no double drop.
- Every log adds support mass 1, so branches raise required chops. Can be softened through its API (`IFellableBlock.getSupportFactor`).
- Chopping a branch turns it into a chopped-log block holding the original state; drops use the original's loot table. A thin branch will look like a full log while chopped.
- Chopped logs are added to `#minecraft:logs_that_burn`, so branches stay supported and connected while the trunk is being chopped.
- Distance is read as optional; a leaf-like block with no distance is treated as matching.

### FTB Ultimine (`BlockMatchers`, `ShapelessShape`, `FTBUltimine`)
- Shapeless matches the same block, unless both share a tag in `merge_tags` (default: base stone and ores, not logs). 26 neighbours. Breaks with the vanilla player break, skips changed positions.
- Trunk goes, limbs pop a tick later at their own position instead of being gathered with the mined drops. Adding `minecraft:logs` to `merge_tags` includes them.

### Veinminer (Miraculixx) (`VeinMinerEvent`, `VeinminerCommand`)
- Groups are config; default is ores + pickaxes. The built-in "Logs" preset is `#minecraft:logs` + axes, and picks up branches. Searches a cube of the configured radius, breaks in delayed layers, re-checks the block each time.
- Its separate "Leaves" preset (hoes, shears) will also take leafy branches.

### Vein Mining enchantment (`BlockProcessor`, `BlockGroups`)
- Allowed list defaults include `#minecraft:logs`. Same block only, unless a datapack groups file (`data/<ns>/veinmining/groups.json`) joins them. Limit rises with level. Normal drops, 1 durability each.

### Profet's Timber (`Wood`, `TreeScan`, `TreeType`, `Support`)
- Built with branch blocks in mind: a block named `<wood>_branch`, or in `#timber:branches`, joins the trunk, but **only when it has the same mod namespace as the log**.
- Our woods: `ash_branch` joins by name; `ash_leafy_branch` does not (read as wood "ash_leafy") until it is in `#timber:branches`.
- Vanilla and modded woods: the namespace rule keeps `treemendous:oak_branch` from joining `minecraft:oak_log`. Then Timber sees a bare pole and refuses to fell the tree unless leaves touch the trunk itself (24 of 58 acacias in one savanna). `mixin/timber/WoodMixin` answers "same wood" for our branches; test `odd_felled_by_timber`.
- Any block it does not know counts as ground, and a branch above ground starts another tree. Twigs and pendants are in `#timber:passable` (part of `not_ground`) for that; with the leafy branches there too, a falling tree sweeps through a neighbour's crown.
- `Wood.sameWood` takes everything in `#timber:branches` for a log of the same namespace, so our ash used to take our oak's limbs. The mixin answers no for the wrong wood; test `odd_timber_spares_neighbour`.
- Natural leaves require a `persistent` property, so leafy branches are not counted as crown.
- Twigs are collected and fall with the tree, because it asks `canSurvive` against a read-only view. Our `canSurvive` only uses block states, so it works there.
- Enchanted Timber only gates Timber on the enchantment.

### Dynamic Trees
- Adds its own branch blocks to `#minecraft:logs`, so ours would visually connect to them if placed side by side.

## Changes, ranked
1. **Keep both branch blocks in `#minecraft:logs`.** Required by Panda's (16.4M); everything else tolerates it.
2. **Keep the "full log" test in the support check** (logs tag minus our branches). Without it branches support each other forever and nothing falls after felling. Current repo code already does this.
3. **Add branch and leafy branch to their wood's `_logs` block tag**: `#minecraft:oak_logs` etc. and `#treemendous:ash_logs` etc. Fixes Tree Harvester in non-English languages. Block tag only. Those tags already feed `logs_that_burn`.
4. **Ship `data/timber/tags/block/branches.json`** with all branches and leafy branches. Harmless without Timber; makes our 13 woods fall whole.
5. **Do not give leafy branches a `persistent` property set to true**: Tree Harvester and Panda's treat it as player-placed. Having no property is safe everywhere read.
6. **Keep `canSurvive` free of level casts**, for Timber's read-only view.
7. **Converter limits**: no 3x3 sheets of logs/branches, no 6 or more face-touching twigs, no generated limb resting on soil (except shrub stems).
8. **Watch branch count.** Every branch is a full log drop and, in Tree Harvester, Panda's and Timber, 1 durability. Trees now yield more wood than vanilla. If that is unwanted, make the drop a chance rather than adding an item.
9. Optional: a Vein Mining groups file joining each wood's log and branches; TreeChop support factor below 1 for branches.
10. Document for pack makers: FallingTree `allowMixedLogs`, Ultimine `merge_tags` + `minecraft:logs`.

## Not covered
- TreeChop, FTB Ultimine and Vein Mining CurseForge pages were not fetched (blocked pending permission), so their downloads are missing.
- Ore Excavation's public repo is empty; not analysed. Closed-source mods above are judged from pages only.
- "Tree Vein Miner" was not found as a distinct project.
