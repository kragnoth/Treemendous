package com.kragnoth.treemendous.gametest;

import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * {@code ./gradlew runSurvey -Pcompat}: finds every biome other mods add on a real dedicated server, generates a patch of
 * each and counts what grew there, then stops the server. Takes about 15 seconds a biome; {@code -Psurvey_only=<regex>}
 * limits it to matching biome ids. This is the test that conversion works while chunks generate.
 */
@Mod(Treemendous.MOD_ID)
public final class WorldSurvey {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHUNK_RADIUS = 2;
    private static final int SEARCH_RADIUS = 6400;
    /** Ticks between biomes, so chunks unload again and the server can be stopped. */
    private static final int PAUSE = 20;
    private int wait = PAUSE;
    private @Nullable Deque<ResourceKey<Biome>> biomes;
    private final List<String> notFound = new ArrayList<>();
    private int bad;

    public WorldSurvey() {
        if (Boolean.getBoolean("treemendous.survey")) {
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
                if (--this.wait == 0) {
                    this.wait = PAUSE;
                    this.next(event.getServer());
                }
            });
        }
    }

    private void next(final MinecraftServer server) {
        if (this.biomes == null) {
            String only = System.getProperty("treemendous.surveyOnly", "");
            this.biomes = new ArrayDeque<>(server.registryAccess().lookupOrThrow(Registries.BIOME).listElements().map(Holder.Reference::key)
                .filter(key -> !key.identifier().getNamespace().equals("minecraft") && key.identifier().toString().matches(".*(" + only + ").*"))
                .sorted(Comparator.comparing(ResourceKey::identifier)).toList());
            LOGGER.info("[survey] {} modded biomes", this.biomes.size());
        }
        ResourceKey<Biome> biome = this.biomes.poll();
        if (biome == null) {
            LOGGER.info("[survey] done: {} biomes where modded logs grew but nothing was converted; not found: {}", this.bad, this.notFound);
            server.halt(false);
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream().anyMatch(holder -> holder.is(biome))) {
                Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(holder -> holder.is(biome), new BlockPos(0, 64, 0), SEARCH_RADIUS, 64, 64);
                if (found != null) {
                    this.bad += count(level, biome, found.getFirst());
                    return;
                }
            }
        }
        this.notFound.add(biome.identifier().toString());
    }

    private static int count(final ServerLevel level, final ResourceKey<Biome> biome, final BlockPos at) {
        Map<String, Integer> logs = new TreeMap<>();
        Map<String, Integer> ours = new TreeMap<>();
        int leaves = 0;
        int cx = SectionPos.blockToSectionCoord(at.getX());
        int cz = SectionPos.blockToSectionCoord(at.getZ());
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) {
            for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) {
                LevelChunk chunk = level.getChunk(cx + x, cz + z);
                for (LevelChunkSection section : chunk.getSections()) {
                    if (section.hasOnlyAir()) {
                        continue;
                    }
                    for (int i = 0; i < 4096; i++) {
                        BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);
                        if (state.getBlock() instanceof BranchBlock || state.getBlock() instanceof TwigsBlock) {
                            ours.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 1, Integer::sum);
                        } else if (state.is(BlockTags.LOGS)) {
                            logs.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 1, Integer::sum);
                        } else if (state.is(BlockTags.LEAVES)) {
                            leaves++;
                        }
                    }
                }
            }
        }
        LOGGER.info("[survey] {} at {} | leaves {} | logs {} | ours {}", biome.identifier(), at.toShortString(), leaves, logs, ours);
        int modded = logs.entrySet().stream().filter(entry -> !entry.getKey().startsWith("minecraft:") && !entry.getKey().startsWith("treemendous:"))
            .mapToInt(Map.Entry::getValue).sum();
        return modded > 40 && leaves > 200 && ours.keySet().stream().noneMatch(name -> name.contains("/")) ? 1 : 0;
    }
}
