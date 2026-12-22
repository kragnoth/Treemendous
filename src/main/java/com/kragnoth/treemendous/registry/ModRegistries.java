package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.compat.trees.ModdedTrees;
import com.kragnoth.treemendous.worldgen.ClimateTreesFeature;
import com.kragnoth.treemendous.worldgen.EllipsoidFoliagePlacer;
import com.kragnoth.treemendous.worldgen.LimbedTrunkPlacer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Treemendous.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Treemendous.MOD_ID);
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(Treemendous.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Treemendous.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Treemendous.MOD_ID);
    private static final DeferredRegister<TrunkPlacerType<?>> TRUNKS = DeferredRegister.create(Registries.TRUNK_PLACER_TYPE, Treemendous.MOD_ID);
    private static final DeferredRegister<FoliagePlacerType<?>> FOLIAGE = DeferredRegister.create(Registries.FOLIAGE_PLACER_TYPE, Treemendous.MOD_ID);

    public static final DeferredHolder<Feature<?>, ClimateTreesFeature> CLIMATE_TREES =
        FEATURES.register("climate_trees", () -> new ClimateTreesFeature(ClimateTreesFeature.Config.CODEC));
    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<LimbedTrunkPlacer>> LIMBED_TRUNK =
        TRUNKS.register("limbed_trunk_placer", () -> new TrunkPlacerType<>(LimbedTrunkPlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<EllipsoidFoliagePlacer>> ELLIPSOID_FOLIAGE =
        FOLIAGE.register("ellipsoid_foliage_placer", () -> new FoliagePlacerType<>(EllipsoidFoliagePlacer.CODEC));

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.treemendous"))
            .icon(() -> new ItemStack(ModBlocks.WILLOW.sapling.get()))
            .displayItems((parameters, output) -> {
                // one entry per door design, shown as its vanilla original; the other woods are found by searching
                ITEMS.getEntries().forEach(item -> {
                    if (StyledBlocks.isFolded(item.get())) {
                        output.accept(item.get(), CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY);
                    } else {
                        output.accept(item.get());
                    }
                });
                // other mods' branches: found by searching, so a big modpack does not bury this tab
                ModdedTrees.items().forEach(item -> output.accept(item, CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY));
                StyledBlocks.GROUPS.forEach(group -> output.accept(group.base.get(), CreativeModeTab.TabVisibility.PARENT_TAB_ONLY));
            })
            .build());
    }

    private ModRegistries() {}

    public static void register(final IEventBus bus) {
        ModBlocks.init();
        StyledBlocks.init();
        ModFoods.init();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
        FEATURES.register(bus);
        TRUNKS.register(bus);
        FOLIAGE.register(bus);
        ModdedTrees.init(bus);
    }
}
