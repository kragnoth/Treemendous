package com.kragnoth.treemendous.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.compat.trees.GeneratedPack;
import com.kragnoth.treemendous.registry.BranchSet;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** Checks the blocks made for other mods' woods: drops, tags, recipes, and that every file their models point at exists. */
final class ModdedBlockTests {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ModdedBlockTests() {}

    /** Whether a feature's settings name both a log and leaves. */
    static boolean namesTree(final ServerLevel level, final ConfiguredFeature<?, ?> feature) {
        JsonElement json = ConfiguredFeature.DIRECT_CODEC.encodeStart(level.registryAccess().createSerializationContext(JsonOps.INSTANCE), feature)
            .result().orElse(null);
        if (json == null) {
            return false;
        }
        boolean logs = false;
        boolean leaves = false;
        for (String word : json.toString().split("\"")) {
            ResourceLocation id = word.indexOf(':') > 0 ? ResourceLocation.tryParse(word) : null;
            if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                logs |= BuiltInRegistries.BLOCK.get(id).defaultBlockState().is(BlockTags.LOGS);
                leaves |= BuiltInRegistries.BLOCK.get(id).defaultBlockState().is(BlockTags.LEAVES);
            }
        }
        return logs && leaves;
    }

    static void check(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        List<String> problems = new ArrayList<>();
        BlockPos pos = test.absolutePos(new BlockPos(1, 2, 1));
        double chance = Config.BRANCH_LOG_CHANCE.get();
        for (BranchSet set : BranchSet.MODDED) {
            ResourceLocation log = BuiltInRegistries.BLOCK.getKey(set.log.get());
            LOGGER.info("[treemendous] pair {} + {}: {}, {}, {}", log, BuiltInRegistries.BLOCK.getKey(set.leaves.get()),
                BuiltInRegistries.BLOCK.getKey(set.branch.get()), BuiltInRegistries.BLOCK.getKey(set.leafyBranch.get()), BuiltInRegistries.BLOCK.getKey(set.twigs.get()));
            for (BranchBlock branch : List.of(set.branch.get(), set.leafyBranch.get())) {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(branch);
                Config.BRANCH_LOG_CHANCE.set(0.0);
                if (!Block.getDrops(branch.defaultBlockState(), level, pos, null).isEmpty()) {
                    problems.add(id + " ignores branchLogChance");
                }
                Config.BRANCH_LOG_CHANCE.set(1.0);
                List<ItemStack> drops = Block.getDrops(branch.defaultBlockState(), level, pos, null);
                if (drops.size() != 1 || drops.getFirst().getItem() != set.log.get().asItem()) {
                    problems.add(id + " drops " + drops + " instead of one " + log);
                }
                if (!branch.defaultBlockState().is(BranchBlock.BRANCHES) || !branch.defaultBlockState().is(BlockTags.LOGS) || branch.defaultBlockState().is(BlockTags.LEAVES)) {
                    problems.add(id + " has the wrong tags");
                }
                if (level.getServer().getRecipeManager().byKey(id).isEmpty()) {
                    problems.add(id + " has no recipe");
                }
            }
            if (!set.leafyBranch.get().defaultBlockState().is(BranchBlock.LEAFY_BRANCHES) || set.branch.get().defaultBlockState().is(BranchBlock.LEAFY_BRANCHES)) {
                problems.add(log + ": leafy tag on the wrong branch");
            }
            if (!set.twigs.get().defaultBlockState().is(BlockTags.REPLACEABLE_BY_TREES)) {
                problems.add(BuiltInRegistries.BLOCK.getKey(set.twigs.get()) + " would block trees");
            }
            if (set.leafyBranch.get().asItem() == Blocks.AIR.asItem() || set.twigs.get().asItem() == Blocks.AIR.asItem()) {
                problems.add(log + ": blocks without items");
            }
        }
        Config.BRANCH_LOG_CHANCE.set(chance);
        checkAssets(problems);
        LOGGER.info("[treemendous] {} modded pairs checked, {} problems", BranchSet.MODDED.size(), problems.size());
        problems.forEach(problem -> LOGGER.warn("[treemendous] problem: {}", problem));
        if (!problems.isEmpty()) {
            test.fail(problems.size() + " problem(s): " + String.join(" | ", problems.subList(0, Math.min(8, problems.size()))));
        }
        test.succeed();
    }

    /** Follows every model and texture the generated files name. Twig sprites are drawn at load, so they count as there. */
    private static void checkAssets(final List<String> problems) {
        Map<String, byte[]> files = GeneratedPack.files(PackType.CLIENT_RESOURCES);
        Set<String> missing = new TreeSet<>();
        files.forEach((path, bytes) -> {
            if (path.contains("/lang/")) {
                return;
            }
            JsonElement json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            walk(json, "", (key, value) -> {
                boolean model = key.equals("model") || key.equals("parent");
                ResourceLocation id = ResourceLocation.tryParse(value);
                if (id == null || value.equals("minecraft:model")) {
                    return;
                }
                String file = "assets/" + id.getNamespace() + (model ? "/models/" : "/textures/") + id.getPath() + (model ? ".json" : ".png");
                boolean twig = !model && files.containsKey("assets/treemendous/models/" + id.getPath().replace("_foliage", "") + ".json");
                boolean there = files.containsKey(file) || twig
                    || ModList.get().getModFiles().stream().anyMatch(info -> java.nio.file.Files.exists(info.getFile().findResource(file.split("/"))));
                if (!there && !id.getNamespace().equals("minecraft")) { // a server has no vanilla art to look at
                    missing.add(file + " (from " + path + ")");
                }
            });
        });
        missing.forEach(file -> problems.add("missing " + file));
        LOGGER.info("[treemendous] {} generated asset files, {} data files", files.size(), GeneratedPack.files(PackType.SERVER_DATA).size());
    }

    private static void walk(final JsonElement json, final String key, final java.util.function.BiConsumer<String, String> visit) {
        if (json instanceof JsonObject object) {
            object.asMap().forEach((name, value) -> walk(value, key.equals("textures") ? "texture" : name, visit));
        } else if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(value -> walk(value, key, visit));
        } else if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString() && Set.of("model", "parent", "texture").contains(key)) {
            visit.accept(key, json.getAsString());
        }
    }
}
