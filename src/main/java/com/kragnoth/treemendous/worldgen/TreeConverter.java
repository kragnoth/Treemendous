package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Rewrites a finished tree: logs outside the trunk become thin branches (leafy inside the canopy), a few leafy
 * offshoots are added where they can be seen, and twigs go on the outside. Called from TreeFeatureMixin after the
 * tree's own decorators, for every TreeFeature tree whose log has a BranchSet, worldgen and saplings alike.
 */
public final class TreeConverter {
    private static final Direction[] DIRECTIONS = Direction.values();
    /** Trunks shorter than this have no meaningful trunk/limb split. */
    private static final int MIN_LOGS = 3;

    private final WorldGenLevel level;
    private final RandomSource random;
    private final BiConsumer<BlockPos, BlockState> setter;
    private final BranchSet set;
    /** Full logs that stay. */
    private final Set<BlockPos> logs = new HashSet<>();
    private final Set<BlockPos> leaves = new HashSet<>();
    /**
     * False when the crown is not this wood's own leaves, e.g. azalea on oak logs or a mod's maple. Then only bare
     * branches are used and the crown is left alone, because our leafy blocks would show the wrong foliage.
     */
    private boolean ownLeaves = true;
    /** New branch positions. */
    private final Set<BlockPos> branches = new HashSet<>();

    private TreeConverter(final WorldGenLevel level, final RandomSource random, final BiConsumer<BlockPos, BlockState> setter, final BranchSet set) {
        this.level = level;
        this.random = random;
        this.setter = setter;
        this.set = set;
    }

    public static void convert(final WorldGenLevel level, final RandomSource random, final Collection<BlockPos> trunkPositions,
        final Collection<BlockPos> foliage, final BiConsumer<BlockPos, BlockState> setter) {
        // trunkPositions also holds the dirt placed under the trunk, so look at what is really there
        BranchSet set = null;
        Set<BlockPos> logs = new HashSet<>();
        for (BlockPos pos : trunkPositions) {
            BranchSet found = BranchSet.forLog(level.getBlockState(pos).getBlock());
            if (found != null && (set == null || set == found)) {
                set = found;
                logs.add(pos.immutable());
            }
        }
        if (set == null || logs.size() < MIN_LOGS || !(set.vanilla ? Config.CONVERT_VANILLA : Config.CONVERT_OWN).get()) {
            return;
        }
        TreeConverter converter = new TreeConverter(level, random, setter, set);
        for (BlockPos pos : foliage) {
            BlockState leaf = level.getBlockState(pos);
            if (leaf.is(BlockTags.LEAVES)) {
                converter.leaves.add(pos.immutable());
                converter.ownLeaves &= leaf.is(set.leaves.get());
            }
        }
        converter.run(logs);
    }

    private void run(final Set<BlockPos> all) {
        Set<BlockPos> trunk = findTrunk(all);
        if (this.set.style == BranchSet.Style.SHRUB) {
            this.branches.addAll(trunk);
        } else {
            this.logs.addAll(trunk);
        }
        this.thinLimbs(all, trunk);
        if (this.ownLeaves) {
            this.addOffshoots();
        }
        for (BlockPos pos : this.branches) {
            this.setter.accept(pos, this.branchState(pos));
        }
        if (this.ownLeaves) {
            this.addTwigs();
        }
    }

    /**
     * Every column that rises unbroken from the lowest log layer, plus any 2x2 section, so leaning dark oak trunks
     * stay whole. Leaning 1x1 tops and side logs are limbs.
     */
    private static Set<BlockPos> findTrunk(final Set<BlockPos> all) {
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : all) {
            bottom = Math.min(bottom, pos.getY());
        }
        Set<BlockPos> trunk = new HashSet<>();
        for (BlockPos pos : all) {
            if (pos.getY() == bottom) {
                for (BlockPos at = pos; all.contains(at); at = at.above()) {
                    trunk.add(at);
                }
            }
            BlockPos x = pos.east();
            BlockPos z = pos.south();
            if (all.contains(x) && all.contains(z) && all.contains(x.south())) {
                trunk.addAll(List.of(pos, x, z, x.south()));
            }
        }
        return trunk;
    }

    /**
     * Walks outwards from the trunk through all 26 neighbours, because vanilla limbs often touch only at corners.
     * Branches need shared faces, so corner steps are bridged. Anything that cannot be bridged stays a full log.
     */
    private void thinLimbs(final Set<BlockPos> all, final Set<BlockPos> trunk) {
        Set<BlockPos> seen = new HashSet<>(trunk);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(sorted(trunk));
        while (!queue.isEmpty()) {
            BlockPos from = queue.remove();
            for (int reach = 1; reach <= 3; reach++) { // faces first, then edges, then corners
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != reach) {
                                continue;
                            }
                            BlockPos to = from.offset(dx, dy, dz);
                            if (!all.contains(to) || !seen.add(to)) {
                                continue;
                            }
                            queue.add(to);
                            if (reach == 1 || this.bridge(from, dx, dy, dz)) {
                                this.branches.add(to);
                            } else {
                                this.logs.add(to);
                            }
                        }
                    }
                }
            }
        }
        for (BlockPos pos : all) {
            if (!seen.contains(pos)) {
                this.logs.add(pos);
            }
        }
    }

    private boolean bridge(final BlockPos from, final int dx, final int dy, final int dz) {
        // sideways before up looks like a real fork; fall back to other orders if blocked
        BlockPos[][] orders = {
            {from.offset(dx, 0, 0), from.offset(dx, 0, dz)}, {from.offset(0, 0, dz), from.offset(dx, 0, dz)},
            {from.offset(0, dy, 0), from.offset(dx, dy, 0)}, {from.offset(0, dy, 0), from.offset(0, dy, dz)},
            {from.offset(dx, 0, 0), from.offset(dx, dy, 0)}, {from.offset(0, 0, dz), from.offset(0, dy, dz)}
        };
        BlockPos to = from.offset(dx, dy, dz);
        for (BlockPos[] order : orders) {
            BlockPos previous = from;
            boolean open = true;
            for (BlockPos step : order) {
                if (step.equals(from) || step.equals(to) || step.equals(previous)) {
                    continue;
                }
                open &= step.distManhattan(previous) == 1 && this.canTake(step);
                previous = step;
            }
            if (open && previous.distManhattan(to) == 1) {
                for (BlockPos step : order) {
                    if (!step.equals(from) && !step.equals(to) && !this.logs.contains(step)) {
                        this.branches.add(step);
                    }
                }
                return true;
            }
        }
        return false;
    }

    private boolean canTake(final BlockPos pos) {
        if (this.leaves.contains(pos)) {
            return this.ownLeaves;
        }
        return this.isWood(pos) || this.level.ensureCanWrite(pos) && this.level.getBlockState(pos).isAir();
    }

    private boolean isWood(final BlockPos pos) {
        return this.logs.contains(pos) || this.branches.contains(pos);
    }

    /** Short leafy side shoots that touch exactly one piece of wood, so they never build lattices. */
    private void addOffshoots() {
        int wanted = (int) Math.round(this.leaves.size() * Config.OFFSHOOTS.get());
        List<BlockPos> candidates = shuffled(this.leaves);
        for (BlockPos start : candidates) {
            if (wanted <= 0) {
                return;
            }
            if (this.isWood(start) || !this.isVisibleFromBelow(start)) {
                continue;
            }
            Direction out = this.onlyWoodNeighbour(start);
            if (out == null) {
                continue;
            }
            out = out.getOpposite();
            BlockPos pos = start;
            for (int length = 1 + this.random.nextInt(3); length > 0; length--) {
                if (!this.leaves.contains(pos) || this.isWood(pos) || this.onlyWoodNeighbour(pos) == null) {
                    break;
                }
                this.branches.add(pos);
                if (this.random.nextFloat() < 0.3F) {
                    out = this.random.nextBoolean() || out.getAxis().isVertical() ? Direction.UP : out.getClockWise();
                }
                pos = pos.relative(out);
            }
            wanted--;
        }
    }

    private boolean isVisibleFromBelow(final BlockPos pos) {
        for (Direction direction : DIRECTIONS) {
            BlockPos neighbour = pos.relative(direction);
            if (direction != Direction.UP && !this.leaves.contains(neighbour) && !this.isWood(neighbour)) {
                return true;
            }
        }
        return false;
    }

    private @org.jspecify.annotations.Nullable Direction onlyWoodNeighbour(final BlockPos pos) {
        Direction found = null;
        for (Direction direction : DIRECTIONS) {
            if (this.isWood(pos.relative(direction))) {
                if (found != null) {
                    return null;
                }
                found = direction;
            }
        }
        return found;
    }

    private BlockState branchState(final BlockPos pos) {
        int leafy = 0;
        for (Direction direction : DIRECTIONS) {
            if (this.leaves.contains(pos.relative(direction))) {
                leafy++;
            }
        }
        boolean inCanopy = this.ownLeaves && (this.leaves.contains(pos) || leafy >= 2);
        BlockState state = (inCanopy ? this.set.leafyBranch : this.set.branch).get().defaultBlockState();
        for (Direction direction : DIRECTIONS) {
            BlockPos neighbour = pos.relative(direction);
            boolean connected = this.isWood(neighbour) || this.level.getBlockState(neighbour).is(BlockTags.LOGS);
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), connected);
        }
        return state;
    }

    private void addTwigs() {
        double density = Config.TWIGS.get();
        if (density <= 0.0) {
            return;
        }
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : this.logs) {
            bottom = Math.min(bottom, pos.getY());
        }
        boolean hanging = this.set.name.equals("willow") || this.set.name.equals("mangrove");
        Set<BlockPos> used = new HashSet<>();
        for (BlockPos pos : sorted(this.logs)) {
            if (pos.getY() >= bottom + 2) { // keep the first two blocks clear for the player
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    this.twig(pos, side, 0.05 * density, used);
                }
            }
        }
        Set<BlockPos> foliage = new HashSet<>(this.leaves);
        foliage.addAll(this.branches);
        for (BlockPos pos : sorted(foliage)) {
            if (!this.level.getBlockState(pos).is(BlockTags.LEAVES)) {
                continue; // bare branches are too thin to hold a twig
            }
            for (Direction side : DIRECTIONS) {
                double chance = side == Direction.UP ? 0.05 : side == Direction.DOWN ? (hanging ? 0.20 : 0.06) : 0.085;
                this.twig(pos, side, chance * density, used);
            }
        }
    }

    private void twig(final BlockPos on, final Direction side, final double chance, final Set<BlockPos> used) {
        BlockPos pos = on.relative(side);
        if (this.random.nextDouble() < chance && this.level.ensureCanWrite(pos) && this.level.getBlockState(pos).isAir()
            && !touchesTwig(pos, used) && used.add(pos)) {
            this.setter.accept(pos, this.set.twigs.get().defaultBlockState().setValue(TwigsBlock.FACING, side));
        }
    }

    /** Twigs never touch: it looks better, and Falling Trees refuses trees with clumps of unknown blocks on them. */
    private static boolean touchesTwig(final BlockPos pos, final Set<BlockPos> used) {
        for (Direction direction : DIRECTIONS) {
            if (used.contains(pos.relative(direction))) {
                return true;
            }
        }
        return false;
    }

    /** HashSet order depends on nothing random, but sorting keeps the same seed giving the same tree everywhere. */
    private static List<BlockPos> sorted(final Collection<BlockPos> positions) {
        List<BlockPos> list = new ArrayList<>(positions);
        list.sort(null);
        return list;
    }

    private List<BlockPos> shuffled(final Collection<BlockPos> positions) {
        List<BlockPos> list = sorted(positions);
        for (int i = list.size() - 1; i > 0; i--) {
            java.util.Collections.swap(list, i, this.random.nextInt(i + 1));
        }
        return list;
    }
}
