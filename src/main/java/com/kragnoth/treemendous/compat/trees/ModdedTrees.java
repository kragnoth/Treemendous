package com.kragnoth.treemendous.compat.trees;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.kragnoth.treemendous.StartupConfig;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Finds other mods' trees and registers branches, leafy branches and twigs for them. Runs once, after every other mod
 * has registered its blocks.
 * <p>Which leaves belong to which log is read from the tree features in the mods' own jars, because names alone miss
 * many trees (red maple leaves on maple logs, cypress leaves on vanilla spruce). Woods no feature mentions are paired
 * by name. Only the installed mods and the startup config count, so client and server always end up with the same
 * blocks. Data packs do not: they can differ from world to world.
 */
public final class ModdedTrees {
    static final Logger LOGGER = LogUtils.getLogger();
    /** Mods that already have thin trunks or branches of their own shape. */
    private static final Set<String> EXCLUDED_MODS = Set.of("dynamictrees", "thinlogs", "heartwood");
    /** Name parts of blocks that are not a tree's plain trunk or crown. */
    private static final Set<String> NOT_LOGS = Set.of("stripped", "hollow", "hollowed", "giant", "imbued", "fallen", "petrified");
    private static final Set<String> NOT_LEAVES = Set.of("hanging", "fallen", "floating", "giant", "null", "part", "pile", "carpet");
    private static final String FEATURES = "/worldgen/configured_feature/";

    /** One log with one kind of leaves, and how many trees use them together. */
    private record Pair(ResourceLocation log, ResourceLocation leaves) {}

    /** Every new block with its id, for the item event and the generated packs. */
    static final Map<ResourceLocation, Block> BLOCKS = new LinkedHashMap<>();

    /** The all-bark blocks ("maple_wood") of the logs, while pairs are being found. */
    private static final Map<ResourceLocation, Block> BARK = new HashMap<>();

    private ModdedTrees() {}

    public static void init(final IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, ModdedTrees::register);
        bus.addListener(GeneratedPack::addPacks);
    }

    public static Collection<Block> items() {
        return BLOCKS.values();
    }

    private static void register(final RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            if (StartupConfig.MODDED_BRANCHES.get()) {
                long start = System.nanoTime();
                find();
                BLOCKS.forEach((id, block) -> event.register(Registries.BLOCK, id, () -> block));
                LOGGER.info("Made {} blocks for {} log and leaf pairs of other mods' trees in {} ms", BLOCKS.size(),
                    BranchSet.MODDED.size(), (System.nanoTime() - start) / 1_000_000);
            }
        } else if (event.getRegistryKey().equals(Registries.ITEM)) {
            BLOCKS.forEach((id, block) -> event.register(Registries.ITEM, id, () -> new BlockItem(block,
                new Item.Properties())));
        }
    }

    // ---------------------------------------------------------------------------------------------- finding pairs

    private static void find() {
        Map<ResourceLocation, Block> logs = new TreeMap<>();
        Map<ResourceLocation, Block> leaves = new TreeMap<>();
        Set<String> excluded = StartupConfig.EXCLUDED.get().stream().map(String::trim).collect(Collectors.toSet());
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (EXCLUDED_MODS.contains(id.getNamespace()) || excluded.contains(id.getNamespace()) || excluded.contains(id.toString())) {
                continue;
            }
            if (isLeaves(id, block)) {
                leaves.put(id, block);
            } else if (isLog(id, block)) {
                logs.put(id, block);
            }
        }

        Map<Pair, Integer> pairs = new TreeMap<>(Comparator.comparing(Pair::leaves).thenComparing(Pair::log));
        Map<ResourceLocation, ResourceLocation> variants = new TreeMap<>();
        readFeatures(logs, leaves, pairs, variants);
        for (String text : StartupConfig.EXTRA_PAIRS.get()) {
            addExtraPair(text, logs, leaves, pairs);
        }
        // woods whose trees are not in any feature file: grown from code or structures
        Set<ResourceLocation> paired = pairs.keySet().stream().map(Pair::leaves).collect(Collectors.toSet());
        for (ResourceLocation leaf : leaves.keySet()) {
            for (ResourceLocation log : logs.keySet()) {
                if (!paired.contains(leaf) && log.getNamespace().equals(leaf.getNamespace()) && wood(log, "log").equals(wood(leaf, "leaves"))) {
                    pairs.put(new Pair(log, leaf), 0);
                }
            }
        }
        // some trunks are built from bark on all sides (Biomes O' Plenty's large redwoods)
        for (ResourceLocation log : logs.keySet()) {
            ResourceLocation bark = log.withPath(wood(log, "log") + "_wood");
            BuiltInRegistries.BLOCK.getOptional(bark).filter(block -> block.defaultBlockState().hasProperty(BlockStateProperties.AXIS))
                .ifPresent(block -> {
                    BARK.put(bark, block);
                    variants.put(bark, log);
                });
        }
        // vanilla and our own woods are done by hand; a log under vanilla's name that we do not know comes from a mod that
        // backports newer versions (Vanilla Backport's pale oak and poplar)
        pairs.keySet().removeIf(pair -> isKnown(pair.log) && isKnown(pair.leaves) && BranchSet.forLog(logs.get(pair.log)) != null);

        Map<String, List<Pair>> byMod = new TreeMap<>();
        for (Pair pair : pairs.keySet()) {
            byMod.computeIfAbsent(owner(pair), mod -> new ArrayList<>()).add(pair);
        }
        int limit = StartupConfig.MAX_PAIRS_PER_MOD.get();
        byMod.forEach((mod, list) -> {
            if (list.size() > limit) {
                LOGGER.warn("{} has {} log and leaf pairs, more than maxPairsPerMod ({}): its trees stay as they are", mod, list.size(), limit);
                pairs.keySet().removeAll(list);
            }
        });
        create(logs, leaves, pairs, variants);
    }

    private static boolean isKnown(final ResourceLocation id) {
        return id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) || id.getNamespace().equals(Treemendous.MOD_ID);
    }

    /** The mod a pair's blocks are filed under: the one that adds the leaves, or the log if the leaves are vanilla's. */
    private static String owner(final Pair pair) {
        return isKnown(pair.leaves) ? pair.log.getNamespace() : pair.leaves.getNamespace();
    }

    private static List<String> words(final ResourceLocation id) {
        return Arrays.asList(id.getPath().split("[_/]"));
    }

    private static boolean isLog(final ResourceLocation id, final Block block) {
        List<String> words = words(id);
        return words.contains("log") && words.stream().noneMatch(NOT_LOGS::contains)
            && block.defaultBlockState().hasProperty(BlockStateProperties.AXIS)
            && !(block instanceof EntityBlock) && !(block instanceof BranchBlock); // a log with data inside is never replaced
    }

    private static boolean isLeaves(final ResourceLocation id, final Block block) {
        return block instanceof LeavesBlock && words(id).stream().noneMatch(NOT_LEAVES::contains);
    }

    /** The wood's name: {@code maple_log}, {@code log_maple} and {@code maple_leaves} are all "maple". */
    static String wood(final ResourceLocation id, final String part) {
        String name = words(id).stream().filter(word -> !word.equals(part)).collect(Collectors.joining("_"));
        return name.isEmpty() ? part : name;
    }

    private static void readFeatures(final Map<ResourceLocation, Block> logs, final Map<ResourceLocation, Block> leaves, final Map<Pair, Integer> pairs,
        final Map<ResourceLocation, ResourceLocation> variants) {
        ModFiles.visit("data", path -> path.contains(FEATURES) && path.endsWith(".json"), (path, text) -> {
            try {
                readTrees(JsonParser.parseString(text), logs, leaves, pairs, variants);
            } catch (JsonParseException e) {
                LOGGER.debug("Skipping unreadable feature {}", path, e);
            }
        });
    }

    /**
     * Looks for the smallest piece of the file that names both logs and leaves, so a selector holding several trees
     * does not pair the logs of one with the leaves of another.
     *
     * @return whether this piece names both
     */
    private static boolean readTrees(final JsonElement json, final Map<ResourceLocation, Block> logs, final Map<ResourceLocation, Block> leaves,
        final Map<Pair, Integer> pairs, final Map<ResourceLocation, ResourceLocation> variants) {
        Set<ResourceLocation> names = new TreeSet<>();
        collectNames(json, names);
        List<ResourceLocation> trunk = names.stream().filter(logs::containsKey).toList();
        List<ResourceLocation> crown = names.stream().filter(leaves::containsKey).toList();
        if (trunk.isEmpty() || crown.isEmpty()) {
            return false;
        }
        boolean inside = false;
        for (JsonElement child : children(json)) {
            inside |= readTrees(child, logs, leaves, pairs, variants);
        }
        if (inside) {
            return true;
        }
        for (ResourceLocation log : trunk) {
            ResourceLocation base = baseLog(log, trunk);
            if (base != null) {
                variants.put(log, base);
                continue;
            }
            for (ResourceLocation leaf : crown) {
                pairs.merge(new Pair(log, leaf), 1, Integer::sum);
            }
        }
        return true;
    }

    /** The plain log a special one is a variant of: a tree mixing aspen_log and watchful_aspen_log grows aspen branches. */
    private static @Nullable ResourceLocation baseLog(final ResourceLocation log, final List<ResourceLocation> trunk) {
        for (ResourceLocation other : trunk) {
            if (!other.equals(log) && other.getNamespace().equals(log.getNamespace()) && wood(log, "log").endsWith("_" + wood(other, "log"))) {
                return other;
            }
        }
        return null;
    }

    private static Collection<JsonElement> children(final JsonElement json) {
        if (json instanceof JsonObject object) {
            return object.asMap().values();
        }
        return json instanceof JsonArray array ? array.asList() : List.of();
    }

    private static void collectNames(final JsonElement json, final Set<ResourceLocation> names) {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            ResourceLocation id = json.getAsString().indexOf(':') > 0 ? ResourceLocation.tryParse(json.getAsString()) : null;
            if (id != null) {
                names.add(id);
            }
        }
        children(json).forEach(child -> collectNames(child, names));
    }

    private static void addExtraPair(final String text, final Map<ResourceLocation, Block> logs, final Map<ResourceLocation, Block> leaves, final Map<Pair, Integer> pairs) {
        ResourceLocation log = ResourceLocation.tryParse(text.substring(0, text.indexOf('=')).trim());
        ResourceLocation leaf = ResourceLocation.tryParse(text.substring(text.indexOf('=') + 1).trim());
        if (log == null || leaf == null || !BuiltInRegistries.BLOCK.containsKey(log) || !BuiltInRegistries.BLOCK.containsKey(leaf)) {
            LOGGER.warn("extraPairs in the startup config: no such blocks: {}", text);
            return;
        }
        logs.put(log, BuiltInRegistries.BLOCK.get(log));
        leaves.put(leaf, BuiltInRegistries.BLOCK.get(leaf));
        pairs.merge(new Pair(log, leaf), 1, Integer::sum);
    }

    // ---------------------------------------------------------------------------------------------- making blocks

    private static void create(final Map<ResourceLocation, Block> logs, final Map<ResourceLocation, Block> leaves, final Map<Pair, Integer> pairs,
        final Map<ResourceLocation, ResourceLocation> variants) {
        // twigs come one per kind of leaves, drawn with the bark of the log those leaves usually grow on
        Map<ResourceLocation, ResourceLocation> mainLog = new HashMap<>();
        for (ResourceLocation leaf : pairs.keySet().stream().map(Pair::leaves).collect(Collectors.toCollection(TreeSet::new))) {
            mainLog.put(leaf, pairs.keySet().stream().filter(pair -> pair.leaves.equals(leaf)).max(Comparator
                .comparing((Pair pair) -> wood(pair.log, "log").equals(wood(leaf, "leaves")))
                .thenComparing(pairs::get)
                .thenComparing(Pair::log, Comparator.reverseOrder())).orElseThrow().log);
        }
        Map<ResourceLocation, BranchBlock> branches = new HashMap<>();
        Map<ResourceLocation, TwigsBlock> twigs = new HashMap<>();
        for (Pair pair : pairs.keySet()) {
            Block log = logs.get(pair.log);
            Block leaf = leaves.get(pair.leaves);
            String leafWood = wood(pair.leaves, "leaves");
            boolean main = pair.log.equals(mainLog.get(pair.leaves));
            BranchSet knownLog = BranchSet.forLog(log);
            BranchBlock branch = knownLog != null ? knownLog.branch.get() : branches.computeIfAbsent(pair.log, id ->
                block(id.getNamespace(), wood(id, "log") + "_branch", BranchBlock::new, like(log, ModBlocks.branchProperties(burns(log)))));
            BranchSet knownLeaves = BranchSet.forLeaves(leaf);
            TwigsBlock twig = knownLeaves != null ? knownLeaves.twigs.get() : twigs.computeIfAbsent(pair.leaves, id ->
                block(id.getNamespace(), leafWood + "_twigs", TwigsBlock::new, like(leaf, ModBlocks.twigProperties(burns(leaf)))));
            BranchBlock leafyBranch = block(owner(pair), leafWood + (main ? "" : "_on_" + wood(pair.log, "log")) + "_leafy_branch",
                BranchBlock::new, like(leaf, ModBlocks.leafyBranchProperties(burns(leaf))).lightLevel(state -> glow(log, leaf)));
            BranchSet.MODDED.add(new BranchSet(leafWood, log, leaf, branch, leafyBranch, twig));
        }
        variants.forEach((variant, base) -> BranchSet.addVariant(logs.getOrDefault(variant, BARK.get(variant)), logs.get(base)));
        BARK.clear();
        BranchSet.rebuildIndex();
    }

    /** Takes over what shows or burns from the block it is made of. */
    private static BlockBehaviour.Properties like(final Block source, final BlockBehaviour.Properties properties) {
        properties.sound(source.defaultBlockState().getSoundType()).lightLevel(state -> source.defaultBlockState().getLightEmission());
        properties.mapColor(source.defaultMapColor());
        return properties;
    }

    private static boolean burns(final Block source) {
        return source.defaultBlockState().ignitedByLava();
    }

    private static int glow(final Block log, final Block leaves) {
        return Math.max(log.defaultBlockState().getLightEmission(), leaves.defaultBlockState().getLightEmission());
    }

    private static <B extends Block> B block(final String mod, final String name, final Function<BlockBehaviour.Properties, B> factory,
        final BlockBehaviour.Properties properties) {
        ResourceLocation id = Treemendous.id(mod + "/" + name);
        for (int i = 2; BLOCKS.containsKey(id); i++) {
            id = Treemendous.id(mod + "/" + name + "_" + i);
        }
        B block = factory.apply(properties);
        BLOCKS.put(id, block);
        return block;
    }
}
