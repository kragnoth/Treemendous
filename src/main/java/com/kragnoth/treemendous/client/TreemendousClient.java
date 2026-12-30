package com.kragnoth.treemendous.client;

import com.google.common.base.Suppliers;
import com.kragnoth.treemendous.ClientConfig;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.PendantBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.WoodSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Treemendous.MOD_ID, dist = Dist.CLIENT)
public final class TreemendousClient {
    public TreemendousClient(final IEventBus bus, final ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        bus.addListener(TreemendousClient::clientSetup);
        bus.addListener(TreemendousClient::tints);
        bus.addListener(TreemendousClient::itemTints);
        bus.addListener((RegisterSpriteSourceTypesEvent event) -> {
            WoodStyleSprites.type = event.register(Treemendous.id("wood_styles"), WoodStyleSprites.CODEC);
            ModdedTwigSprites.type = event.register(Treemendous.id("modded_twigs"), ModdedTwigSprites.CODEC);
        });
        bus.addListener((RegisterClientTooltipComponentFactoriesEvent event) -> event.register(VariantTooltip.class, VariantTooltip.Renderer::new));
        NeoForge.EVENT_BUS.addListener(VariantTooltip::gather);
    }

    @SuppressWarnings("deprecation") // the other way is a render_type in each of thousands of generated models
    private static void clientSetup(final FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            WoodSet.ALL.forEach(wood -> Sheets.addWoodType(wood.woodType));
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Treemendous.MOD_ID)) {
                    continue;
                }
                if (block instanceof BranchBlock && !isBare(block)) {
                    ItemBlockRenderTypes.setRenderLayer(block, RenderType.cutoutMipped());
                } else if (block instanceof TwigsBlock || block instanceof PendantBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock
                    || block instanceof SaplingBlock || block instanceof FlowerPotBlock) {
                    ItemBlockRenderTypes.setRenderLayer(block, RenderType.cutout());
                }
            }
        });
    }

    /** Leafy branches show leaves, which have gaps. Tags are not loaded yet, so this goes by name. */
    private static boolean isBare(final Block block) {
        return !BuiltInRegistries.BLOCK.getKey(block).getPath().contains("_leafy_branch");
    }

    /**
     * Vanilla's and other mods' branches and twigs are tinted like the leaves they carry, looked up on use, so it does not
     * matter which mod registers its tints first. Ours keep their species colour and lean partway toward the biome's
     * foliage (see BiomeLeafTint).
     */
    private static void tints(final RegisterColorHandlersEvent.Block event) {
        for (WoodSet wood : WoodSet.ALL) {
            event.register(BiomeLeafTint.of(wood.name), wood.leaves.get());
        }
        Set<Block> done = new HashSet<>();
        for (BranchSet set : sets()) {
            BlockColor tint = set.origin == BranchSet.Origin.OURS ? BiomeLeafTint.of(set.name)
                : (state, level, pos, layer) -> event.getBlockColors().getColor(set.leaves.get().defaultBlockState(), level, pos, layer);
            for (Block block : List.of(set.leafyBranch.get(), set.twigs.get())) {
                if (done.add(block)) {
                    event.register(tint, block);
                }
            }
        }
    }

    /** In inventories a leafy branch looks like its leaves. Twigs have their stem on layer 0 and foliage on layer 1. */
    private static void itemTints(final RegisterColorHandlersEvent.Item event) {
        Set<Block> done = new HashSet<>();
        for (BranchSet set : sets()) {
            if (set.origin == BranchSet.Origin.OURS) {
                continue; // drawn in their own colours
            }
            Supplier<ItemStack> leaves = Suppliers.memoize(() -> new ItemStack(set.leaves.get()));
            if (done.add(set.leafyBranch.get())) {
                event.register((stack, layer) -> event.getItemColors().getColor(leaves.get(), layer), set.leafyBranch.get());
            }
            if (done.add(set.twigs.get())) {
                event.register((stack, layer) -> layer == 1 ? event.getItemColors().getColor(leaves.get(), 0) : -1, set.twigs.get());
            }
        }
    }

    private static List<BranchSet> sets() {
        List<BranchSet> sets = new ArrayList<>(BranchSet.ALL);
        sets.addAll(BranchSet.MODDED);
        return sets;
    }
}
