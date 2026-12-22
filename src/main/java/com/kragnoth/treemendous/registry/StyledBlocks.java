package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.Config;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jspecify.annotations.Nullable;

/**
 * Every vanilla door and trapdoor design in every wood. Ids are {@code <wood>_<design>_style_door}. The textures are
 * made while resources load (see WoodStyleSprites), so they follow the player's resource packs.
 */
public final class StyledBlocks {
    /** @param design the vanilla design this wood's own door already uses */
    private record Wood(String name, String design, BlockSetType set, Supplier<? extends Block> door, Supplier<? extends Block> trapdoor) {}

    /** One design across all woods. {@code base} is the vanilla original, which stands for the group in lists. */
    public static final class Group {
        public final String design;
        public final Supplier<? extends Block> base;
        private final boolean doors;
        private final List<Supplier<? extends Block>> variants = new ArrayList<>();

        private Group(final String design, final boolean doors, final Supplier<? extends Block> base) {
            this.doors = doors;
            this.design = design;
            this.base = base;
        }

        /** Whether the config offers these designs. */
        public boolean isOn() {
            return (this.doors ? Config.DOOR_STYLES : Config.TRAPDOOR_STYLES).get();
        }

        /** Our blocks in this group. The base is not included. */
        public List<Supplier<? extends Block>> variants() {
            return Collections.unmodifiableList(this.variants);
        }
    }

    private static final List<Wood> WOODS = new ArrayList<>();
    public static final List<Group> GROUPS = new ArrayList<>();
    private static @Nullable Map<Item, Group> byItem;

    static {
        vanilla("oak", BlockSetType.OAK, Blocks.OAK_DOOR, Blocks.OAK_TRAPDOOR);
        vanilla("spruce", BlockSetType.SPRUCE, Blocks.SPRUCE_DOOR, Blocks.SPRUCE_TRAPDOOR);
        vanilla("birch", BlockSetType.BIRCH, Blocks.BIRCH_DOOR, Blocks.BIRCH_TRAPDOOR);
        vanilla("jungle", BlockSetType.JUNGLE, Blocks.JUNGLE_DOOR, Blocks.JUNGLE_TRAPDOOR);
        vanilla("acacia", BlockSetType.ACACIA, Blocks.ACACIA_DOOR, Blocks.ACACIA_TRAPDOOR);
        vanilla("dark_oak", BlockSetType.DARK_OAK, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR);
        vanilla("mangrove", BlockSetType.MANGROVE, Blocks.MANGROVE_DOOR, Blocks.MANGROVE_TRAPDOOR);
        vanilla("cherry", BlockSetType.CHERRY, Blocks.CHERRY_DOOR, Blocks.CHERRY_TRAPDOOR);
        vanilla("pale_oak", BlockSetType.PALE_OAK, Blocks.PALE_OAK_DOOR, Blocks.PALE_OAK_TRAPDOOR);
        vanilla("bamboo", BlockSetType.BAMBOO, Blocks.BAMBOO_DOOR, Blocks.BAMBOO_TRAPDOOR);
        vanilla("crimson", BlockSetType.CRIMSON, Blocks.CRIMSON_DOOR, Blocks.CRIMSON_TRAPDOOR);
        vanilla("warped", BlockSetType.WARPED, Blocks.WARPED_DOOR, Blocks.WARPED_TRAPDOOR);
        List<Wood> designs = List.copyOf(WOODS);
        for (WoodSet wood : WoodSet.ALL) {
            WOODS.add(new Wood(wood.name, "oak", wood.woodType.setType(), wood.door, wood.trapdoor));
        }
        for (Wood design : designs) {
            Group doors = new Group(design.name, true, design.door);
            Group trapdoors = new Group(design.name, false, design.trapdoor);
            for (Wood wood : WOODS) {
                if (wood == design) {
                    continue;
                }
                if (wood.design.equals(design.name)) { // our own standard door already has this look
                    doors.variants.add(wood.door);
                    trapdoors.variants.add(wood.trapdoor);
                    continue;
                }
                String id = wood.name + "_" + design.name + "_style_";
                DeferredBlock<DoorBlock> door = ModRegistries.BLOCKS.registerBlock(id + "door",
                    p -> new DoorBlock(wood.set, p) {}, () -> BlockBehaviour.Properties.ofFullCopy(wood.door.get()));
                ModRegistries.ITEMS.registerItem(id + "door", p -> new DoubleHighBlockItem(door.get(), p.useBlockDescriptionPrefix()));
                doors.variants.add(door);
                trapdoors.variants.add(ModBlocks.withItem(id + "trapdoor",
                    p -> new TrapDoorBlock(wood.set, p) {}, () -> BlockBehaviour.Properties.ofFullCopy(wood.trapdoor.get())));
            }
            GROUPS.add(doors);
            GROUPS.add(trapdoors);
        }
    }

    private StyledBlocks() {}

    /** Loads the class. Must run after ModBlocks so our own doors exist to copy from. */
    public static void init() {}

    private static void vanilla(final String name, final BlockSetType set, final Block door, final Block trapdoor) {
        WOODS.add(new Wood(name, name, set, () -> door, () -> trapdoor));
    }

    /** The design group an item belongs to, as base or variant. */
    public static @Nullable Group groupOf(final Item item) {
        Map<Item, Group> map = byItem;
        if (map == null) {
            map = new IdentityHashMap<>();
            for (Group group : GROUPS) {
                map.put(group.base.get().asItem(), group);
                for (Supplier<? extends Block> variant : group.variants) {
                    map.put(variant.get().asItem(), group);
                }
            }
            byItem = map;
        }
        return map.get(item);
    }

    /** A design in another wood, as opposed to a wood's normal door. */
    public static boolean isStyled(final Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath().contains("_style_");
    }

    /** True for our blocks that lists fold into the group's vanilla original. Never true for another mod's item. */
    public static boolean isFolded(final Item item) {
        Group group = groupOf(item);
        return group != null && group.isOn() && group.base.get().asItem() != item;
    }
}
