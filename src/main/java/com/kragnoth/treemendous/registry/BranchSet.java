package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jspecify.annotations.Nullable;

/** Branch, leafy branch and twigs for one wood, ours or vanilla. */
public final class BranchSet {
    /** Fully grown from branches, trunk included. */
    public enum Style { TREE, SHRUB }

    public static final List<BranchSet> ALL = new ArrayList<>();
    private static @Nullable Map<Block, BranchSet> byLog;

    public final String name;
    public final boolean vanilla;
    public final Style style;
    public final Supplier<? extends Block> log;
    /** The leaves our leafy branch and twigs are drawn with. */
    public final Supplier<? extends Block> leaves;
    public final DeferredBlock<BranchBlock> branch;
    public final DeferredBlock<BranchBlock> leafyBranch;
    public final DeferredBlock<TwigsBlock> twigs;

    public BranchSet(final String name, final boolean vanilla, final Style style, final Supplier<? extends Block> log,
        final Supplier<? extends Block> leaves) {
        this.name = name;
        this.vanilla = vanilla;
        this.style = style;
        this.log = log;
        this.leaves = leaves;
        this.branch = ModBlocks.withItem(name + "_branch", BranchBlock::new, ModBlocks::branchProperties);
        this.leafyBranch = ModBlocks.withItem(name + "_leafy_branch", BranchBlock::new, ModBlocks::leafyBranchProperties);
        this.twigs = ModBlocks.withItem(name + "_twigs", TwigsBlock::new, ModBlocks::twigProperties);
        ALL.add(this);
    }

    /** The set for a full log block, or null if we have no branches for that wood. */
    public static @Nullable BranchSet forLog(final Block log) {
        Map<Block, BranchSet> map = byLog;
        if (map == null) {
            map = new IdentityHashMap<>();
            for (BranchSet set : ALL) {
                map.put(set.log.get(), set);
            }
            byLog = map; // worldgen threads may race here; they all build the same map
        }
        return map.get(log);
    }
}
