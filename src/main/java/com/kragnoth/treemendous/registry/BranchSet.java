package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Branch, leafy branch and twigs for one log with one kind of leaves. Our woods and vanilla's have one set each. Other
 * mods' woods (compat/trees/ModdedTrees) can have several, e.g. maple with red, orange and yellow leaves: those share
 * the branch, and sets with the same leaves share the twigs.
 */
public final class BranchSet {
    /** Fully grown from branches, trunk included. */
    public enum Style { TREE, SHRUB }

    /** Whose log it is; each has its own config switch. */
    public enum Origin { OURS, VANILLA, MODDED }

    /** Our woods and vanilla's. */
    public static final List<BranchSet> ALL = new ArrayList<>();
    /** Sets made at startup for other mods' trees. */
    public static final List<BranchSet> MODDED = new ArrayList<>();
    private static final Map<Block, Block> VARIANTS = new IdentityHashMap<>();
    private static volatile @Nullable Index index;

    public final String name;
    public final Origin origin;
    public final Style style;
    public final Supplier<? extends Block> log;
    /** The leaves our leafy branch and twigs are drawn with. */
    public final Supplier<? extends Block> leaves;
    public final Supplier<BranchBlock> branch;
    public final Supplier<BranchBlock> leafyBranch;
    public final Supplier<TwigsBlock> twigs;

    public BranchSet(final String name, final Origin origin, final Style style, final Supplier<? extends Block> log,
        final Supplier<? extends Block> leaves) {
        this.name = name;
        this.origin = origin;
        this.style = style;
        this.log = log;
        this.leaves = leaves;
        this.branch = ModBlocks.withItem(name + "_branch", BranchBlock::new, ModBlocks::branchProperties);
        this.leafyBranch = ModBlocks.withItem(name + "_leafy_branch", BranchBlock::new, ModBlocks::leafyBranchProperties);
        this.twigs = ModBlocks.withItem(name + "_twigs", TwigsBlock::new, ModBlocks::twigProperties);
        ALL.add(this);
    }

    /** A set for another mod's log or leaves, from blocks that exist already. */
    public BranchSet(final String name, final Block log, final Block leaves, final BranchBlock branch, final BranchBlock leafyBranch, final TwigsBlock twigs) {
        this.name = name;
        this.origin = Origin.MODDED;
        this.style = Style.TREE;
        this.log = () -> log;
        this.leaves = () -> leaves;
        this.branch = () -> branch;
        this.leafyBranch = () -> leafyBranch;
        this.twigs = () -> twigs;
    }

    /** Lets {@code variant}, a special log mixed into a trunk, thin into the branches of the plain {@code log}. */
    public static void addVariant(final Block variant, final Block log) {
        VARIANTS.put(variant, log);
    }

    /** Call after adding sets. */
    public static void rebuildIndex() {
        index = null;
    }

    /** A set for a full log block (its branch is the same in all of them), or null if we have no branches for that wood. */
    public static @Nullable BranchSet forLog(final Block log) {
        return index().byLog.get(log);
    }

    /** Any set with these leaves: its twigs are the same in all of them. */
    public static @Nullable BranchSet forLeaves(final Block leaves) {
        return index().byLeaves.get(leaves);
    }

    /** The set for these leaves on this log, or null if they do not grow together. */
    public static @Nullable BranchSet forPair(final Block log, final Block leaves) {
        Index at = index();
        return at.byPair.getOrDefault(at.variants.getOrDefault(log, log), Map.of()).get(leaves);
    }

    /**
     * Whether {@code branch} is the bare or a leafy branch of the wood {@code trunk} is made of. The trunk can be a log,
     * its wood or stripped form, or a branch itself (shrubs, or a limb being chopped).
     */
    public static boolean isBranchOf(final Block trunk, final Block branch) {
        Index at = index();
        if (trunk instanceof BranchBlock) {
            return trunk == branch || at.byPair.values().stream().anyMatch(sets -> has(sets, trunk) && has(sets, branch));
        }
        Block log = at.variants.getOrDefault(trunk, trunk);
        if (!at.byPair.containsKey(log)) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(trunk);
            log = BuiltInRegistries.BLOCK.get(id.withPath(path -> path.replaceFirst("^stripped_", "").replaceFirst("_wood$", "_log")));
        }
        return has(at.byPair.getOrDefault(log, Map.of()), branch);
    }

    private static boolean has(final Map<Block, BranchSet> sets, final Block branch) {
        for (BranchSet set : sets.values()) {
            if (set.branch.get() == branch || set.leafyBranch.get() == branch) {
                return true;
            }
        }
        return false;
    }

    private static Index index() {
        Index at = index;
        if (at == null) {
            at = new Index(); // worldgen threads may race here; they all build the same maps
            index = at;
        }
        return at;
    }

    private static final class Index {
        final Map<Block, BranchSet> byLog = new IdentityHashMap<>();
        final Map<Block, BranchSet> byLeaves = new IdentityHashMap<>();
        final Map<Block, Map<Block, BranchSet>> byPair = new IdentityHashMap<>();
        final Map<Block, Block> variants = new IdentityHashMap<>(VARIANTS);

        Index() {
            for (List<BranchSet> sets : List.of(ALL, MODDED)) {
                for (BranchSet set : sets) {
                    this.byLog.putIfAbsent(set.log.get(), set);
                    this.byLeaves.putIfAbsent(set.leaves.get(), set);
                    this.byPair.computeIfAbsent(set.log.get(), log -> new IdentityHashMap<>()).put(set.leaves.get(), set);
                }
            }
            this.variants.forEach((variant, log) -> {
                BranchSet set = this.byLog.get(log);
                if (set != null) {
                    this.byLog.putIfAbsent(variant, set);
                }
            });
        }
    }
}
