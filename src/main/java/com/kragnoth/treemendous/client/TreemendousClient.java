package com.kragnoth.treemendous.client;

import com.kragnoth.treemendous.ClientConfig;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.WoodSet;
import java.util.List;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterSpriteSourcesEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Treemendous.MOD_ID, dist = Dist.CLIENT)
public final class TreemendousClient {
    public TreemendousClient(final IEventBus bus, final ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        bus.addListener(TreemendousClient::clientSetup);
        bus.addListener(TreemendousClient::layers);
        bus.addListener(TreemendousClient::renderers);
        bus.addListener(TreemendousClient::tints);
        bus.addListener((RegisterSpriteSourcesEvent event) -> {
            event.register(Treemendous.id("wood_styles"), WoodStyleSprites.CODEC);
            event.register(Treemendous.id("modded_twigs"), ModdedTwigSprites.CODEC);
        });
        bus.addListener((RegisterClientTooltipComponentFactoriesEvent event) -> event.register(VariantTooltip.class, VariantTooltip.Renderer::new));
        NeoForge.EVENT_BUS.addListener(VariantTooltip::gather);
    }

    private static ModelLayerLocation boatLayer(final WoodSet wood, final boolean chest) {
        // BoatRenderer derives the texture from this path: textures/entity/(chest_)boat/<wood>.png
        return new ModelLayerLocation(Treemendous.id((chest ? "chest_boat/" : "boat/") + wood.name), "main");
    }

    private static void clientSetup(final FMLClientSetupEvent event) {
        event.enqueueWork(() -> WoodSet.ALL.forEach(wood -> Sheets.addWoodType(wood.woodType)));
    }

    private static void layers(final EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (WoodSet wood : WoodSet.ALL) {
            event.registerLayerDefinition(boatLayer(wood, false), BoatModel::createBoatModel);
            event.registerLayerDefinition(boatLayer(wood, true), BoatModel::createChestBoatModel);
        }
    }

    private static void renderers(final EntityRenderersEvent.RegisterRenderers event) {
        for (WoodSet wood : WoodSet.ALL) {
            event.registerEntityRenderer(wood.boat.get(), context -> new BoatRenderer(context, boatLayer(wood, false)));
            event.registerEntityRenderer(wood.chestBoat.get(), context -> new BoatRenderer(context, boatLayer(wood, true)));
        }
    }

    /**
     * Vanilla woods with greyscale leaves get vanilla's tint; cherry and pale oak are pre-coloured. Ours keep their
     * species colour and lean partway toward the biome's foliage (see BiomeLeafTint).
     */
    private static void tints(final RegisterColorHandlersEvent.BlockTintSources event) {
        for (WoodSet wood : WoodSet.ALL) {
            event.register(List.of(BiomeLeafTint.of(wood.name)), wood.leaves.get());
        }
        for (BranchSet set : BranchSet.ALL) {
            if (set.origin == BranchSet.Origin.OURS) {
                event.register(List.of(BiomeLeafTint.of(set.name)), set.leafyBranch.get(), set.twigs.get());
                continue;
            }
            BlockTintSource tint = switch (set.name) {
                case "oak", "jungle", "acacia", "dark_oak", "mangrove" -> BlockTintSources.foliage();
                case "spruce" -> BlockTintSources.constant(-10380959);
                case "birch" -> BlockTintSources.constant(-8345771);
                default -> null;
            };
            if (tint != null) {
                event.register(List.of(tint), set.leafyBranch.get(), set.twigs.get());
            }
        }
        for (BranchSet set : BranchSet.MODDED) {
            BlockState leaves = set.leaves.get().defaultBlockState();
            LeafTintCopy first = new LeafTintCopy(event.getBlockColors(), leaves, 0);
            event.register(List.of(first, new LeafTintCopy(event.getBlockColors(), leaves, 1)), set.leafyBranch.get());
            if (BranchSet.ALL.stream().noneMatch(own -> own.twigs.get() == set.twigs.get())) {
                event.register(List.of(first), set.twigs.get());
            }
        }
    }
}
