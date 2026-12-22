package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.block.PendantBlock;
import com.kragnoth.treemendous.block.RootBlock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class ModBlocks {
    public static final WoodSet ALDER = wood("alder", MapColor.TERRACOTTA_ORANGE, MapColor.PODZOL);
    public static final WoodSet ASH = wood("ash", MapColor.SAND, MapColor.STONE);
    public static final WoodSet ASPEN = wood("aspen", MapColor.QUARTZ, MapColor.SAND);
    public static final WoodSet BANYAN = wood("banyan", MapColor.TERRACOTTA_YELLOW, MapColor.STONE);
    public static final WoodSet BLACKTHORN = shrub("blackthorn", MapColor.TERRACOTTA_PURPLE, MapColor.COLOR_BLACK);
    public static final WoodSet CEDAR = wood("cedar", MapColor.TERRACOTTA_ORANGE, MapColor.TERRACOTTA_RED);
    public static final WoodSet EBONY = wood("ebony", MapColor.COLOR_BLACK, MapColor.COLOR_BLACK);
    public static final WoodSet ELDER = wood("elder", MapColor.SAND, MapColor.PODZOL);
    public static final WoodSet HAZEL = shrub("hazel", MapColor.COLOR_ORANGE, MapColor.PODZOL);
    public static final WoodSet HEMLOCK = wood("hemlock", MapColor.TERRACOTTA_LIGHT_GREEN, MapColor.TERRACOTTA_BROWN);
    public static final WoodSet IRONWOOD = wood("ironwood", MapColor.TERRACOTTA_WHITE, MapColor.COLOR_BLACK);
    public static final WoodSet OLIVE = wood("olive", MapColor.GOLD, MapColor.STONE);
    public static final WoodSet POPLAR = wood("poplar", MapColor.SAND, MapColor.QUARTZ);
    public static final WoodSet ROWAN = wood("rowan", MapColor.TERRACOTTA_RED, MapColor.STONE);
    public static final WoodSet SILVERBELL = wood("silverbell", MapColor.TERRACOTTA_LIGHT_GRAY, MapColor.TERRACOTTA_BROWN);
    public static final WoodSet WILLOW = wood("willow", MapColor.TERRACOTTA_LIGHT_GREEN, MapColor.TERRACOTTA_GREEN);
    public static final WoodSet YEW = wood("yew", MapColor.COLOR_ORANGE, MapColor.TERRACOTTA_RED);

    static {
        vanilla("oak", () -> Blocks.OAK_LOG, () -> Blocks.OAK_LEAVES);
        vanilla("spruce", () -> Blocks.SPRUCE_LOG, () -> Blocks.SPRUCE_LEAVES);
        vanilla("birch", () -> Blocks.BIRCH_LOG, () -> Blocks.BIRCH_LEAVES);
        vanilla("jungle", () -> Blocks.JUNGLE_LOG, () -> Blocks.JUNGLE_LEAVES);
        vanilla("acacia", () -> Blocks.ACACIA_LOG, () -> Blocks.ACACIA_LEAVES);
        vanilla("dark_oak", () -> Blocks.DARK_OAK_LOG, () -> Blocks.DARK_OAK_LEAVES);
        vanilla("mangrove", () -> Blocks.MANGROVE_LOG, () -> Blocks.MANGROVE_LEAVES);
        vanilla("cherry", () -> Blocks.CHERRY_LOG, () -> Blocks.CHERRY_LEAVES);
        vanilla("pale_oak", () -> Blocks.PALE_OAK_LOG, () -> Blocks.PALE_OAK_LEAVES);
    }

    /** What hangs under a species' leaves, by wood name; the tree converter hangs them (worldgen/TreeConverter). */
    public static final Map<String, DeferredBlock<PendantBlock>> PENDANTS = new LinkedHashMap<>();

    static {
        PENDANTS.put("hazel", withItem("hazel_catkins", PendantBlock::new, ModBlocks::twigProperties));
        PENDANTS.put("alder", withItem("alder_catkins", PendantBlock::new, ModBlocks::twigProperties));
        PENDANTS.put("silverbell", withItem("silverbells", PendantBlock::new, ModBlocks::twigProperties));
        PENDANTS.put("hemlock", withItem("hemlock_cones", PendantBlock::new, ModBlocks::twigProperties));
    }

    /** Roots at the foot of a trunk, by wood name. Without items: only trees grow them. */
    public static final Map<String, DeferredBlock<RootBlock>> ROOTS = new LinkedHashMap<>();

    static {
        for (String wood : new String[] {"alder", "willow"}) {
            ROOTS.put(wood, ModRegistries.BLOCKS.registerBlock(wood + "_root", RootBlock::new, () -> branchProperties()));
        }
    }

    private ModBlocks() {}

    /** Loads the class so everything above is queued before the registers are attached. */
    public static void init() {}

    private static WoodSet wood(final String name, final MapColor planks, final MapColor bark) {
        return wood(name, planks, bark, BranchSet.Style.TREE);
    }

    private static WoodSet shrub(final String name, final MapColor planks, final MapColor bark) {
        return wood(name, planks, bark, BranchSet.Style.SHRUB);
    }

    private static WoodSet wood(final String name, final MapColor planks, final MapColor bark, final BranchSet.Style style) {
        WoodSet set = new WoodSet(name, planks, bark);
        new BranchSet(name, BranchSet.Origin.OURS, style, set.log, set.leaves);
        return set;
    }

    private static void vanilla(final String name, final Supplier<Block> log, final Supplier<Block> leaves) {
        new BranchSet(name, BranchSet.Origin.VANILLA, BranchSet.Style.TREE, log, leaves);
    }

    static <B extends Block> DeferredBlock<B> withItem(final String id, final Function<BlockBehaviour.Properties, B> factory,
        final Supplier<BlockBehaviour.Properties> properties) {
        DeferredBlock<B> block = ModRegistries.BLOCKS.registerBlock(id, factory, properties);
        ModRegistries.ITEMS.registerSimpleBlockItem(id, block);
        return block;
    }

    static BlockBehaviour.Properties branchProperties() {
        return branchProperties(true);
    }

    public static BlockBehaviour.Properties branchProperties(final boolean burns) {
        return burning(burns, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS)
            .strength(1.0F).sound(SoundType.WOOD).noOcclusion());
    }

    private static BlockBehaviour.Properties burning(final boolean burns, final BlockBehaviour.Properties properties) {
        return burns ? properties.ignitedByLava() : properties;
    }

    static BlockBehaviour.Properties leafLike(final SoundType sound) {
        return unburntLeafLike(sound).ignitedByLava();
    }

    private static BlockBehaviour.Properties unburntLeafLike(final SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.2F).sound(sound).noOcclusion()
            .isValidSpawn((state, level, pos, type) -> false)
            .isSuffocating((state, level, pos) -> false)
            .isViewBlocking((state, level, pos) -> false)
            .isRedstoneConductor((state, level, pos) -> false)
            .pushReaction(PushReaction.DESTROY);
    }

    /** Like leaves, but it never decays by itself, so no random ticks. */
    static BlockBehaviour.Properties leafyBranchProperties() {
        return leafyBranchProperties(true);
    }

    public static BlockBehaviour.Properties leafyBranchProperties(final boolean burns) {
        return burning(burns, unburntLeafLike(SoundType.GRASS).strength(0.6F));
    }

    static BlockBehaviour.Properties twigProperties() {
        return twigProperties(true);
    }

    public static BlockBehaviour.Properties twigProperties(final boolean burns) {
        return burning(burns, BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollision().instabreak()
            .sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
    }
}
