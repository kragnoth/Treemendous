package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.ModBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.CreakingHeartBlock;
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
    private static final double PENDANT_CHANCE = 0.05;
    /** Fewer on hemlock: its tiers show every one, and a row of them reads as decorations on a Christmas tree. */
    private static final double CONE_CHANCE = 0.03;
    private static final double AERIAL_ROOT_CHANCE = 0.25;
    private static final int MAX_AERIAL_ROOTS = 6;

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
    /** Creaking hearts the decorators put in the trunk. */
    private final Set<BlockPos> hearts = new HashSet<>();
    /**
     * The faces each branch is joined on: only the way it grew, never every touching neighbour, so limbs that run
     * side by side stay separate instead of closing into rings.
     */
    private final Map<BlockPos, Set<Direction>> links = new HashMap<>();
    /** Branches already joined to the tree. Full logs count as joined too. */
    private final Set<BlockPos> attached = new HashSet<>();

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
        Set<BlockPos> hearts = new HashSet<>();
        for (BlockPos pos : trunkPositions) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CreakingHeartBlock) {
                hearts.add(pos.immutable());
                continue;
            }
            BranchSet found = BranchSet.forLog(state.getBlock());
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
        converter.hearts.addAll(hearts);
        logs.addAll(hearts);
        converter.run(logs);
    }

    private void run(final Set<BlockPos> all) {
        Set<BlockPos> trunk = findTrunk(all);
        // a creaking heart sits in the trunk and only works between two logs along its axis: keep all three whole
        for (BlockPos heart : this.hearts) {
            trunk.add(heart);
            for (Direction direction : this.level.getBlockState(heart).getValue(CreakingHeartBlock.AXIS).getDirections()) {
                if (all.contains(heart.relative(direction))) {
                    trunk.add(heart.relative(direction));
                }
            }
        }
        if (this.set.style == BranchSet.Style.SHRUB) {
            this.branches.addAll(trunk);
            this.linkShrubStems(trunk);
        } else {
            this.logs.addAll(trunk);
        }
        this.thinLimbs(all, trunk);
        if (this.ownLeaves) {
            this.addOffshoots();
        }
        if (this.set.name.equals("banyan")) {
            this.addAerialRoots();
        }
        for (BlockPos pos : this.branches) {
            this.setter.accept(pos, this.branchState(pos));
        }
        this.clearStranded();
        if (this.ownLeaves) {
            this.addTwigs();
            this.addPendants();
        }
    }

    /**
     * Every column that rises unbroken from the lowest log layer, plus any 2x2 section that a 2x2 section above or
     * below overlaps, so leaning dark oak trunks stay whole. Leaning 1x1 tops and side logs are limbs, and so are two
     * limbs that happen to lie side by side: a flat 2x2 in the canopy is not a trunk.
     */
    private static Set<BlockPos> findTrunk(final Set<BlockPos> all) {
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : all) {
            bottom = Math.min(bottom, pos.getY());
        }
        Set<BlockPos> trunk = new HashSet<>();
        Set<BlockPos> squares = new HashSet<>(); // north-west corners of 2x2 sections
        for (BlockPos pos : all) {
            if (pos.getY() == bottom) {
                for (BlockPos at = pos; all.contains(at); at = at.above()) {
                    trunk.add(at);
                }
            }
            if (all.contains(pos.east()) && all.contains(pos.south()) && all.contains(pos.east().south())) {
                squares.add(pos);
            }
        }
        for (BlockPos corner : squares) {
            if (overlapsSquare(squares, corner.above()) || overlapsSquare(squares, corner.below())) {
                trunk.addAll(List.of(corner, corner.east(), corner.south(), corner.east().south()));
            }
        }
        return trunk;
    }

    /** True if a 2x2 section with its corner within one block of {@code corner}, on that layer, shares a column. */
    private static boolean overlapsSquare(final Set<BlockPos> squares, final BlockPos corner) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (squares.contains(corner.offset(dx, 0, dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Vines, hanging moss and the like need a full face, and a thin branch has none. Whatever the tree's decorators
     * hung on a log we thinned goes now, with anything hanging from it, instead of popping off at the next update.
     */
    private void clearStranded() {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos pos : sorted(this.branches)) {
            for (Direction direction : DIRECTIONS) {
                BlockPos neighbour = pos.relative(direction);
                if (!this.isWood(neighbour) && seen.add(neighbour)) {
                    queue.add(neighbour);
                }
            }
        }
        // a removal can strand a neighbour that was checked and passed earlier (the moss below the moss), so every
        // removal re-checks its neighbours, seen or not; each block is removed at most once, so this ends
        Set<BlockPos> removed = new HashSet<>();
        for (int steps = 0; !queue.isEmpty() && steps < 4096; steps++) {
            BlockPos pos = queue.remove();
            BlockState state = this.level.getBlockState(pos);
            if (state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.canSurvive(this.level, pos)) {
                continue;
            }
            this.setter.accept(pos, state.getFluidState().createLegacyBlock());
            removed.add(pos);
            for (Direction direction : DIRECTIONS) {
                BlockPos next = pos.relative(direction);
                if (!this.isWood(next) && !removed.contains(next)) {
                    queue.add(next);
                }
            }
        }
    }

    /** Joins a shrub's thin stems from the ground up, upwards first, so each stem reads as one piece. */
    private void linkShrubStems(final Set<BlockPos> trunk) {
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : trunk) {
            bottom = Math.min(bottom, pos.getY());
        }
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos pos : sorted(trunk)) {
            if (pos.getY() == bottom) {
                this.attached.add(pos);
                queue.add(pos);
            }
        }
        Direction[] order = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN};
        while (!queue.isEmpty()) {
            BlockPos from = queue.remove();
            for (Direction direction : order) {
                BlockPos to = from.relative(direction);
                if (trunk.contains(to) && this.attach(from, to)) {
                    queue.add(to);
                }
            }
        }
        for (BlockPos pos : trunk) {
            this.attached.add(pos); // a stem piece with no way down still counts, so limbs can join it
        }
    }

    /**
     * Joins {@code child} to {@code parent} if the child is not part of the tree yet. Everything joined is already
     * connected to the trunk, so a second join would only close a loop.
     */
    private boolean attach(final BlockPos parent, final BlockPos child) {
        if (this.logs.contains(child) || !this.attached.add(child)) {
            return false;
        }
        Direction direction = null;
        for (Direction d : DIRECTIONS) {
            if (parent.relative(d).equals(child)) {
                direction = d;
            }
        }
        if (direction == null) {
            throw new IllegalArgumentException("not neighbours: " + parent + " " + child);
        }
        this.links.computeIfAbsent(parent, p -> EnumSet.noneOf(Direction.class)).add(direction);
        this.links.computeIfAbsent(child, p -> EnumSet.noneOf(Direction.class)).add(direction.getOpposite());
        return true;
    }

    /**
     * Walks outwards from the trunk. Branches need shared faces, so everything that can be reached through faces is
     * reached that way first; only logs that touch the rest of the tree at an edge or corner alone (vanilla limbs often
     * do) are bridged, and anything that cannot be bridged stays a full log. Bridging a log that a face path reaches
     * anyway would only add a parallel block beside the limb.
     */
    private void thinLimbs(final Set<BlockPos> all, final Set<BlockPos> trunk) {
        Set<BlockPos> seen = new HashSet<>(trunk);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(sorted(trunk));
        while (true) {
            while (!queue.isEmpty()) {
                BlockPos from = queue.remove();
                if (this.hearts.contains(from)) {
                    continue; // not wood: limbs grow from the logs around it
                }
                for (Direction direction : DIRECTIONS) {
                    BlockPos to = from.relative(direction);
                    if (all.contains(to) && seen.add(to)) {
                        this.branches.add(to);
                        this.attach(from, to);
                        queue.add(to);
                    }
                }
            }
            BlockPos[] step = this.nextCornerStep(all, seen);
            if (step == null) {
                break;
            }
            BlockPos from = step[0];
            BlockPos to = step[1];
            seen.add(to);
            if (this.bridge(from, to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ())) {
                this.branches.add(to);
            } else {
                this.logs.add(to);
            }
            queue.add(to);
        }
        for (BlockPos pos : all) {
            if (!seen.contains(pos)) {
                this.logs.add(pos);
            }
        }
    }

    /** The first unreached log touching the reached wood at an edge (preferred) or a corner, with the block it touches. */
    private BlockPos @org.jspecify.annotations.Nullable [] nextCornerStep(final Set<BlockPos> all, final Set<BlockPos> seen) {
        for (int reach = 2; reach <= 3; reach++) {
            for (BlockPos from : sorted(seen)) {
                if (this.hearts.contains(from)) {
                    continue;
                }
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != reach) {
                                continue;
                            }
                            BlockPos to = from.offset(dx, dy, dz);
                            if (all.contains(to) && !seen.contains(to)) {
                                return new BlockPos[] {from, to};
                            }
                        }
                    }
                }
            }
        }
        return null;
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
                BlockPos parent = from;
                for (BlockPos step : order) {
                    if (step.equals(from) || step.equals(to) || step.equals(parent)) {
                        continue;
                    }
                    if (!this.logs.contains(step)) {
                        this.branches.add(step);
                    }
                    this.attach(parent, step);
                    parent = step;
                }
                this.attach(parent, to);
                return true;
            }
        }
        return false;
    }

    private boolean canTake(final BlockPos pos) {
        if (this.leaves.contains(pos)) {
            return this.ownLeaves && !this.holdsSomething(pos);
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
            if (this.isWood(start) || !this.isVisibleFromBelow(start) || this.holdsSomething(start)) {
                continue;
            }
            Direction out = this.onlyWoodNeighbour(start);
            if (out == null) {
                continue;
            }
            BlockPos parent = start.relative(out);
            out = out.getOpposite();
            BlockPos pos = start;
            for (int length = 1 + this.random.nextInt(3); length > 0; length--) {
                if (!this.leaves.contains(pos) || this.isWood(pos) || this.onlyWoodNeighbour(pos) == null || this.holdsSomething(pos)) {
                    break;
                }
                this.branches.add(pos);
                this.attach(parent, pos);
                parent = pos;
                if (this.random.nextFloat() < 0.3F) {
                    out = this.random.nextBoolean() || out.getAxis().isVertical() ? Direction.UP : out.getClockWise();
                }
                pos = pos.relative(out);
            }
            wanted--;
        }
    }

    /**
     * True if a decoration hangs from or clings to this leaf (mangrove propagules, vines, bee nests). Those check for
     * leaves, so turning the leaf into a branch would make them pop off later.
     */
    private boolean holdsSomething(final BlockPos pos) {
        for (Direction direction : DIRECTIONS) {
            BlockPos neighbour = pos.relative(direction);
            if (this.leaves.contains(neighbour) || this.isWood(neighbour)) {
                continue;
            }
            BlockState state = this.level.getBlockState(neighbour);
            if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS) && state.getFluidState().isEmpty()
                && !state.isFaceSturdy(this.level, neighbour, direction.getOpposite())) {
                return true;
            }
        }
        return false;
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
        Set<Direction> joined = this.links.getOrDefault(pos, Set.of());
        for (Direction direction : DIRECTIONS) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), joined.contains(direction));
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
                    this.twig(pos, side, 0.025 * density, used);
                }
            }
        }
        Set<BlockPos> foliage = new HashSet<>(this.leaves);
        foliage.addAll(this.branches);
        for (BlockPos pos : sorted(foliage)) {
            if (!BranchBlock.isFoliage(this.level.getBlockState(pos))) {
                continue; // bare branches are too thin to hold a twig
            }
            for (Direction side : DIRECTIONS) {
                double chance = side == Direction.UP ? 0.015 : side == Direction.DOWN ? (hanging ? 0.10 : 0.025) : 0.03;
                this.twig(pos, side, chance * density, used);
            }
        }
    }

    /**
     * Catkins or cones under the leaves of the species that carry them, sparse like the twigs: an eye-level glimpse,
     * not a fringe. They need two clear blocks below, so they never rest on the ground or block a path at head height.
     */
    private void addPendants() {
        var pendant = ModBlocks.PENDANTS.get(this.set.name);
        if (pendant == null) {
            return;
        }
        Set<BlockPos> foliage = new HashSet<>(this.leaves);
        foliage.addAll(this.branches);
        for (BlockPos pos : sorted(foliage)) {
            BlockPos below = pos.below();
            if (BranchBlock.isFoliage(this.level.getBlockState(pos)) && this.level.isEmptyBlock(below) && this.level.isEmptyBlock(below.below())
                && this.random.nextDouble() < (this.set.name.equals("hemlock") ? CONE_CHANCE : PENDANT_CHANCE)) {
                this.setter.accept(below, pendant.get().defaultBlockState());
            }
        }
    }

    /**
     * Banyan: thin roots hanging from the underside of its limbs, as the tree drops aerial roots. They stop short of the
     * ground: a root that reached it would hold the whole limb up once the trunk is cut (any branch standing on ground
     * counts as supported), so felling would leave the crown hanging. Spaced so they do not form curtains.
     */
    private void addAerialRoots() {
        List<BlockPos> roots = new ArrayList<>();
        for (BlockPos limb : this.shuffled(this.branches)) {
            if (roots.size() >= MAX_AERIAL_ROOTS) {
                break;
            }
            if (this.random.nextDouble() >= AERIAL_ROOT_CHANCE || roots.stream().anyMatch(r -> r.distManhattan(limb) < 4)) {
                continue;
            }
            // the drop to the ground, through air only
            int drop = 0;
            BlockPos at = limb.below();
            while (drop < 24 && this.level.isEmptyBlock(at) && !this.branches.contains(at)) {
                at = at.below();
                drop++;
            }
            BlockState ground = this.level.getBlockState(at);
            if (drop < 4 || !ground.isFaceSturdy(this.level, at, Direction.UP) || ground.is(BlockTags.LOGS)) {
                continue;
            }
            int length = Math.min(drop - 2, 2 + this.random.nextInt(drop - 2));
            BlockPos parent = limb;
            for (int i = 1; i <= length; i++) {
                BlockPos root = limb.below(i);
                if (!this.attach(parent, root)) {
                    break;
                }
                this.branches.add(root);
                parent = root;
            }
            roots.add(limb);
        }
    }

    private void twig(final BlockPos on, final Direction side, final double chance, final Set<BlockPos> used) {
        BlockPos pos = on.relative(side);
        if (this.random.nextDouble() < chance && this.level.ensureCanWrite(pos) && this.level.getBlockState(pos).isAir()
            && !touchesTwig(pos, used) && used.add(pos)) {
            this.setter.accept(pos, this.set.twigs.get().defaultBlockState().setValue(TwigsBlock.FACING, side));
        }
    }

    /**
     * Twigs keep a block of space between them, corners included: clumps read as spam, and Falling Trees refuses
     * trees with clumps of unknown blocks on them.
     */
    private static boolean touchesTwig(final BlockPos pos, final Set<BlockPos> used) {
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
            if (used.contains(near)) {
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
