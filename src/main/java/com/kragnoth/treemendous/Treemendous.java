package com.kragnoth.treemendous;

import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.ModRegistries;
import com.kragnoth.treemendous.registry.WoodSet;
import net.minecraft.core.dispenser.BoatDispenseItemBehavior;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;

@Mod(Treemendous.MOD_ID)
public final class Treemendous {
    public static final String MOD_ID = "treemendous";

    public Treemendous(final IEventBus bus, final ModContainer container) {
        ModRegistries.register(bus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        bus.addListener(Treemendous::addBlockEntityBlocks);
        bus.addListener(Treemendous::commonSetup);
    }

    public static Identifier id(final String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private static void addBlockEntityBlocks(final BlockEntityTypeAddBlocksEvent event) {
        for (WoodSet wood : WoodSet.ALL) {
            event.modify(BlockEntityType.SIGN, wood.sign.get(), wood.wallSign.get());
            event.modify(BlockEntityType.HANGING_SIGN, wood.hangingSign.get(), wood.wallHangingSign.get());
            event.modify(BlockEntityType.SHELF, wood.shelf.get());
        }
    }

    private static void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            FireBlock fire = (FireBlock) Blocks.FIRE;
            for (WoodSet wood : WoodSet.ALL) {
                for (Block block : new Block[] {wood.planks.get(), wood.slab.get(), wood.stairs.get(), wood.fence.get(), wood.fenceGate.get()}) {
                    fire.setFlammable(block, 5, 20);
                }
                fire.setFlammable(wood.shelf.get(), 30, 20);
                for (Block block : new Block[] {wood.log.get(), wood.wood.get(), wood.strippedLog.get(), wood.strippedWood.get()}) {
                    fire.setFlammable(block, 5, 5);
                }
                fire.setFlammable(wood.leaves.get(), 30, 60);
                ((FlowerPotBlock) Blocks.FLOWER_POT).addPlant(wood.sapling.getId(), wood.pottedSapling);
                DispenserBlock.registerBehavior(wood.boatItem.get(), new BoatDispenseItemBehavior(wood.boat.get()));
                DispenserBlock.registerBehavior(wood.chestBoatItem.get(), new BoatDispenseItemBehavior(wood.chestBoat.get()));
            }
            for (BranchSet set : BranchSet.ALL) {
                fire.setFlammable(set.branch.get(), 5, 5);
                fire.setFlammable(set.leafyBranch.get(), 30, 60);
                fire.setFlammable(set.twigs.get(), 60, 100);
            }
        });
    }
}
