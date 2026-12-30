package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.RootBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Rewrites a finished tree: logs outside the trunk become thin branches (leafy inside the canopy), a few leafy
 * offshoots are added where they can be seen, and twigs go on the outside. Called from TreeFeatureMixin after the
 * tree's own decorators, for every TreeFeature tree whose log has a BranchSet, worldgen and saplings alike.
 */
public final class TreeConverter {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<Block> UNKNOWN = ConcurrentHashMap.newKeySet();
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ResourceLocation CREAKING_HEART = ResourceLocation.withDefaultNamespace("creaking_heart");
    /** Trunks shorter than this have no meaningful trunk/limb split. */
    private static final int MIN_LOGS = 3;
    /** How far below the trunk's base roots may reach. */
    private static final int MAX_ROOT_DEPTH = 2;
    private static final double PENDANT_CHANCE = 0.05;
    /** Fewer on hemlock: its tiers show every one, and a row of them reads as decorations on a Christmas tree. */
    private static final double CONE_CHANCE = 0.03;
    private static final double AERIAL_ROOT_CHANCE = 0.25;
    private static final int MAX_AERIAL_ROOTS = 6;
    private static final double ROOT_CHANCE = 0.65;

    private final WorldGenLevel level;
    private final RandomSource random;
    private final BiConsumer<BlockPos, BlockState> setter;
    /** For the log most of the tree is made of. */
    private final BranchSet set;
    /** The log each part of the tree is made of; a tree can mix several. */
    private final Map<BlockPos, Block> woods = new HashMap<>();
    /** Full logs that stay. */
    private final Set<BlockPos> logs = new HashSet<>();
    /** Logs we have no branch for (aura nodes, stripped or carved logs): part of the tree, never replaced. */
    private final Set<BlockPos> special = new HashSet<>();
    private final Set<BlockPos> leaves = new HashSet<>();
    /**
     * The set to use where a leaf is. Leaves that are missing here have no leafy branch on this log, e.g. azalea on oak
     * logs. That part of the crown is left alone and its branches stay bare, because ours would show the wrong foliage.
     */
    private final Map<BlockPos, BranchSet> foliage = new HashMap<>();
    /** Which leaves each leafy branch carries. */
    private final Map<BlockPos, BranchSet> leafyAt = new HashMap<>();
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
        // go by the block that is really there: trunkPositions also holds the dirt placed under the trunk, and some
        // mods hand over logs and leaves in the wrong set
        Map<BlockPos, Block> woods = new HashMap<>();
        Map<BranchBlock, Integer> counts = new HashMap<>();
        Map<BranchBlock, BranchSet> sets = new HashMap<>();
        Set<BlockPos> hearts = new HashSet<>();
        Set<BlockPos> special = new HashSet<>();
        Map<BlockPos, Block> leaves = new HashMap<>();
        for (Collection<BlockPos> positions : List.of(trunkPositions, foliage)) {
            for (BlockPos at : positions) {
                BlockPos pos = at.immutable();
                BlockState state = level.getBlockState(pos);
                if (isCreakingHeart(state)) {
                    hearts.add(pos);
                } else if (state.getBlock() instanceof BranchBlock) {
                    return; // done already
                } else if (state.is(BlockTags.LEAVES)) {
                    leaves.put(pos, state.getBlock());
                } else if (state.is(BlockTags.LOGS)) {
                    BranchSet found = BranchSet.forLog(state.getBlock());
                    if (found == null) {
                        special.add(pos);
                    } else if (woods.put(pos, state.getBlock()) == null) {
                        counts.merge(found.branch.get(), 1, Integer::sum);
                        sets.putIfAbsent(found.branch.get(), found);
                    }
                }
            }
        }
        if (counts.isEmpty()) {
            if (!special.isEmpty()) {
                reportUnknown(level.getBlockState(special.iterator().next()).getBlock());
            }
            return;
        }
        BranchBlock most = null;
        for (Map.Entry<BranchBlock, Integer> entry : counts.entrySet()) {
            if (most == null || entry.getValue() > counts.get(most)
                || entry.getValue().equals(counts.get(most)) && entry.getKey().getDescriptionId().compareTo(most.getDescriptionId()) < 0) {
                most = entry.getKey();
            }
        }
        BranchSet set = sets.get(most);
        boolean wanted = (switch (set.origin) {
            case OURS -> Config.CONVERT_OWN;
            case VANILLA -> Config.CONVERT_VANILLA;
            case MODDED -> Config.CONVERT_MODDED;
        }).get();
        if (!wanted || woods.size() < MIN_LOGS || isExcluded(set, false)) {
            return;
        }
        TreeConverter converter = new TreeConverter(level, random, setter, set);
        converter.woods.putAll(woods);
        converter.special.addAll(special);
        converter.leaves.addAll(leaves.keySet());
        Block mainLog = set.log.get();
        leaves.forEach((pos, leaf) -> {
            BranchSet leafy = BranchSet.forPair(mainLog, leaf);
            if (leafy != null && !isExcluded(leafy, true)) {
                converter.foliage.put(pos, leafy);
            }
        });
        Set<BlockPos> logs = new HashSet<>(woods.keySet());
        logs.addAll(special);
        logs.addAll(hearts);
        converter.hearts.addAll(hearts);
        converter.run(logs);
    }

    /** Whether the config leaves this wood's trees, or these leaves on them, alone. */
    private static boolean isExcluded(final BranchSet set, final boolean leaves) {
        List<? extends String> excluded = Config.NO_BRANCHES.get();
        if (excluded.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(leaves ? set.leaves.get() : set.log.get());
        return excluded.contains(id.toString()) || excluded.contains(id.getNamespace()) || set.origin != BranchSet.Origin.MODDED && excluded.contains(set.name);
    }

    /** 1.21.1 has no creaking hearts of its own, but Vanilla Backport adds them under vanilla's name. */
    private static boolean isCreakingHeart(final BlockState state) {
        return state.hasProperty(BlockStateProperties.AXIS) && BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(CREAKING_HEART);
    }

    /** Says once per block why trees of it have no branches. */
    private static void reportUnknown(final Block log) {
        if (UNKNOWN.add(log)) {
            LOGGER.info("No branches for {}: trees made of it stay as they are", BuiltInRegistries.BLOCK.getKey(log));
        }
    }

    private boolean isOurs(final String wood) {
        return this.set.origin == BranchSet.Origin.OURS && this.set.name.equals(wood);
    }

    private void run(final Set<BlockPos> all) {
        Set<BlockPos> trunk = findTrunk(all);
        if (this.set.origin == BranchSet.Origin.MODDED) {
            followLeader(all, trunk);
        }
        // a creaking heart sits in the trunk and only works between two logs along its axis: keep all three whole
        for (BlockPos heart : this.hearts) {
            trunk.add(heart);
            Direction.Axis axis = this.level.getBlockState(heart).getValue(BlockStateProperties.AXIS);
            for (Direction.AxisDirection side : Direction.AxisDirection.values()) {
                BlockPos log = heart.relative(Direction.fromAxisAndDirection(axis, side));
                if (all.contains(log)) {
                    trunk.add(log);
                }
            }
        }
        boolean thin = Config.THIN_LIMBS.get();
        if (!thin) {
            this.logs.addAll(all);
        } else if (this.set.style == BranchSet.Style.SHRUB) {
            this.branches.addAll(trunk);
            this.linkShrubStems(trunk);
        } else {
            this.logs.addAll(trunk);
        }
        if (thin) {
            this.thinLimbs(all, trunk);
        }
        if (Config.LEAFY_BRANCHES.get()) {
            this.addOffshoots();
        }
        if (Config.HANGING_ROOTS.get() && this.isOurs("banyan")) {
            this.addAerialRoots();
        }
        for (BlockPos pos : this.branches) {
            this.setter.accept(pos, this.branchState(pos));
        }
        if (Config.ROOTS.get()) {
            this.addRoots(trunk);
        }
        this.clearStranded();
        if (!this.foliage.isEmpty()) {
            if (Config.TWIGS.get()) {
                this.addTwigs();
            }
            if (Config.CATKINS_AND_CONES.get()) {
                this.addPendants();
            }
        }
    }

    /**
     * The layer the trunk stands on. Usually the lowest logs, but roots can reach a block or two further down on uneven
     * ground (Thaumaturge's silverwood), and then the trunk is where the tall columns start.
     */
    private static int trunkBase(final Set<BlockPos> all) {
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : all) {
            bottom = Math.min(bottom, pos.getY());
        }
        int[] tallest = new int[MAX_ROOT_DEPTH + 1];
        for (BlockPos pos : all) {
            int layer = pos.getY() - bottom;
            if (layer <= MAX_ROOT_DEPTH && !all.contains(pos.below())) {
                int height = 0;
                for (BlockPos at = pos; all.contains(at); at = at.above()) {
                    height++;
                }
                tallest[layer] = Math.max(tallest[layer], height);
            }
        }
        for (int layer = 1; layer <= MAX_ROOT_DEPTH; layer++) {
            if (tallest[layer] >= MIN_LOGS && tallest[layer] > 2 * tallest[0]) {
                return bottom + layer;
            }
        }
        return bottom;
    }

    /**
     * Every column that rises unbroken from the lowest log layer, plus any 2x2 section that a 2x2 section above or
     * below overlaps, so leaning dark oak trunks stay whole. Leaning 1x1 tops and side logs are limbs, and so are two
     * limbs that happen to lie side by side: a flat 2x2 in the canopy is not a trunk.
     */
    private static Set<BlockPos> findTrunk(final Set<BlockPos> all) {
        int bottom = trunkBase(all);
        Set<BlockPos> trunk = new HashSet<>();
        Set<BlockPos> squares = new HashSet<>(); // north-west corners of 2x2 sections
        for (BlockPos pos : all) {
            if (pos.getY() <= bottom && !all.contains(pos.below())) {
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

    /**
     * Keeps a curved trunk whole, e.g. a palm: while the top of a single column goes on in one slanting log at a time,
     * that is still the trunk. It ends at the first fork.
     */
    private static void followLeader(final Set<BlockPos> all, final Set<BlockPos> trunk) {
        BlockPos tip = null;
        for (BlockPos pos : trunk) {
            if (!trunk.contains(pos.above())) {
                if (tip != null) {
                    return; // several columns
                }
                tip = pos;
            }
        }
        while (tip != null) {
            BlockPos next = null;
            for (BlockPos near : BlockPos.betweenClosed(tip.offset(-1, 0, -1), tip.offset(1, 1, 1))) {
                if (all.contains(near) && !trunk.contains(near)) {
                    if (next != null || near.getY() == tip.getY()) {
                        return;
                    }
                    next = near.immutable();
                }
            }
            if (next != null) {
                trunk.add(next);
            }
            tip = next;
        }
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
            if (!trunk.contains(pos.below()) && BranchBlock.isGround(this.level, pos.below())) {
                // the foot reaches down to the soil; without this the stem ends 6 pixels above it
                this.links.computeIfAbsent(pos, p -> EnumSet.noneOf(Direction.class)).add(Direction.DOWN);
            }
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
        List<BlockPos> reached = new ArrayList<>(); // since corners were last looked at
        PriorityQueue<CornerStep> corners = new PriorityQueue<>();
        while (true) {
            while (!queue.isEmpty()) {
                BlockPos from = queue.remove();
                if (this.hearts.contains(from)) {
                    continue; // not wood: limbs grow from the logs around it
                }
                reached.add(from);
                for (Direction direction : DIRECTIONS) {
                    BlockPos to = from.relative(direction);
                    if (all.contains(to) && seen.add(to)) {
                        if (this.special.contains(to)) {
                            this.logs.add(to);
                            this.links.computeIfAbsent(from, p -> EnumSet.noneOf(Direction.class)).add(direction);
                        } else {
                            this.branches.add(to);
                            this.attach(from, to);
                        }
                        queue.add(to);
                    }
                }
            }
            if (seen.size() == all.size()) {
                break; // most trees end here
            }
            for (BlockPos from : reached) {
                addCornerSteps(from, all, seen, corners);
            }
            reached.clear();
            CornerStep step = corners.poll();
            while (step != null && seen.contains(step.to)) {
                step = corners.poll();
            }
            if (step == null) {
                break;
            }
            BlockPos from = step.from;
            BlockPos to = step.to;
            seen.add(to);
            if (!this.special.contains(to) && this.bridge(from, to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ())) {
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

    /**
     * An unreached log that touches reached wood at an edge (reach 2) or a corner (reach 3) only. Edges go first; the
     * rest of the order only has to be the same every time.
     */
    private record CornerStep(int reach, BlockPos from, int offset, BlockPos to) implements Comparable<CornerStep> {
        @Override
        public int compareTo(final CornerStep other) {
            int order = Integer.compare(this.reach, other.reach);
            order = order != 0 ? order : this.from.compareTo(other.from);
            return order != 0 ? order : Integer.compare(this.offset, other.offset);
        }
    }

    private static void addCornerSteps(final BlockPos from, final Set<BlockPos> all, final Set<BlockPos> seen, final PriorityQueue<CornerStep> steps) {
        for (int i = 0; i < 27; i++) {
            int dx = i / 9 - 1;
            int dy = i / 3 % 3 - 1;
            int dz = i % 3 - 1;
            int reach = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
            if (reach >= 2) {
                BlockPos to = from.offset(dx, dy, dz);
                if (all.contains(to) && !seen.contains(to)) {
                    steps.add(new CornerStep(reach, from, i, to));
                }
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
            return this.foliage.containsKey(pos) && !this.holdsSomething(pos);
        }
        return this.isWood(pos) || this.level.ensureCanWrite(pos) && this.level.getBlockState(pos).isAir();
    }

    private boolean isWood(final BlockPos pos) {
        return this.logs.contains(pos) || this.branches.contains(pos);
    }

    /** Short leafy side shoots that touch exactly one piece of wood, so they never build lattices. */
    private void addOffshoots() {
        int wanted = (int) Math.round(this.foliage.size() * Config.OFFSHOOTS.get());
        List<BlockPos> candidates = shuffled(this.foliage.keySet());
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
                if (!this.foliage.containsKey(pos) || this.isWood(pos) || this.onlyWoodNeighbour(pos) == null || this.holdsSomething(pos)) {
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

    private @Nullable Direction onlyWoodNeighbour(final BlockPos pos) {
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

    /** The wood at this spot, or the tree's main one where there was no log. */
    private BranchSet setAt(final BlockPos pos) {
        Block log = this.woods.get(pos);
        BranchSet at = log == null ? null : BranchSet.forLog(log);
        return at == null ? this.set : at;
    }

    private BlockState branchState(final BlockPos pos) {
        // leafy inside the canopy, with the leaves it replaces or else those next to it
        BranchSet leafy = this.foliage.get(pos);
        int beside = 0;
        for (Direction direction : DIRECTIONS) {
            BranchSet near = this.foliage.get(pos.relative(direction));
            if (near != null) {
                beside++;
                leafy = leafy == null ? near : leafy;
            }
        }
        if (!this.foliage.containsKey(pos) && beside < 2 || !Config.LEAFY_BRANCHES.get()) {
            leafy = null;
        }
        if (leafy != null) {
            this.leafyAt.put(pos, leafy);
        }
        BlockState state = (leafy != null ? leafy.leafyBranch : this.setAt(pos).branch).get().defaultBlockState();
        Set<Direction> joined = this.links.getOrDefault(pos, Set.of());
        for (Direction direction : DIRECTIONS) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), joined.contains(direction));
        }
        return state;
    }

    private void addTwigs() {
        double density = Config.TWIG_DENSITY.get();
        if (density <= 0.0) {
            return;
        }
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : this.logs) {
            bottom = Math.min(bottom, pos.getY());
        }
        // on the trunk, twigs carry the leaves most of the crown has
        BranchSet crown = this.set;
        Map<BranchSet, Integer> kinds = new HashMap<>();
        for (BlockPos pos : sorted(this.foliage.keySet())) {
            BranchSet kind = this.foliage.get(pos);
            if (kinds.merge(kind, 1, Integer::sum) > kinds.getOrDefault(crown, 0)) {
                crown = kind;
            }
        }
        boolean hanging = this.set.name.endsWith("willow") || this.set.name.equals("mangrove");
        Set<BlockPos> used = new HashSet<>();
        for (BlockPos pos : sorted(this.logs)) {
            if (pos.getY() >= bottom + 2) { // keep the first two blocks clear for the player
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    this.twig(pos, side, 0.025 * density, crown, used);
                }
            }
        }
        Set<BlockPos> foliage = new HashSet<>(this.leaves);
        foliage.addAll(this.branches);
        for (BlockPos pos : sorted(foliage)) {
            BranchSet leafy = this.foliageSet(pos);
            if (leafy == null) {
                continue; // bare branches are too thin to hold a twig, and leaves without a set have none
            }
            for (Direction side : DIRECTIONS) {
                double chance = side == Direction.UP ? 0.015 : side == Direction.DOWN ? (hanging ? 0.10 : 0.025) : 0.03;
                this.twig(pos, side, chance * density, leafy, used);
            }
        }
    }

    /**
     * Catkins or cones under the leaves of the species that carry them, sparse like the twigs: an eye-level glimpse,
     * not a fringe. They need two clear blocks below, so they never rest on the ground or block a path at head height.
     */
    private void addPendants() {
        var pendant = this.set.origin == BranchSet.Origin.OURS ? ModBlocks.PENDANTS.get(this.set.name) : null;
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

    /** Willow and alder: roots sloping from the trunk's foot into the ground or the bed of the pool the tree stands in. */
    private void addRoots(final Set<BlockPos> trunk) {
        var root = this.set.origin == BranchSet.Origin.OURS ? ModBlocks.ROOTS.get(this.set.name) : null;
        if (root == null) {
            return;
        }
        int bottom = Integer.MAX_VALUE;
        for (BlockPos pos : trunk) {
            bottom = Math.min(bottom, pos.getY());
        }
        for (BlockPos foot : sorted(trunk)) {
            if (foot.getY() != bottom || !BranchBlock.isFullLog(this.level.getBlockState(foot))) {
                continue;
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos pos = foot.relative(side);
                if (this.random.nextDouble() >= ROOT_CHANCE || this.isWood(pos) || !this.level.ensureCanWrite(pos)) {
                    continue;
                }
                BlockState there = this.level.getBlockState(pos);
                boolean water = there.getFluidState().isSourceOfType(Fluids.WATER);
                BlockState state = root.get().defaultBlockState().setValue(RootBlock.FACING, side.getOpposite()).setValue(RootBlock.WATERLOGGED, water);
                if ((there.isAir() || there.canBeReplaced() && (water || there.getFluidState().isEmpty())) && state.canSurvive(this.level, pos)) {
                    this.setter.accept(pos, state);
                }
            }
        }
    }

    /** The set of the leaves or leafy branch now at this spot, or null if it is neither or not one of ours. */
    private @Nullable BranchSet foliageSet(final BlockPos pos) {
        BlockState state = this.level.getBlockState(pos);
        if (!BranchBlock.isFoliage(state)) {
            return null;
        }
        return state.getBlock() instanceof BranchBlock ? this.leafyAt.get(pos) : this.foliage.get(pos);
    }

    private void twig(final BlockPos on, final Direction side, final double chance, final BranchSet wood, final Set<BlockPos> used) {
        BlockPos pos = on.relative(side);
        if (this.random.nextDouble() < chance && this.level.ensureCanWrite(pos) && this.level.getBlockState(pos).isAir()
            && !touchesTwig(pos, used) && used.add(pos)) {
            this.setter.accept(pos, wood.twigs.get().defaultBlockState().setValue(TwigsBlock.FACING, side));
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
