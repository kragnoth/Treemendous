package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.PendantBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.compat.trees.ModdedTrees;
import com.kragnoth.treemendous.data.ConfigCondition;
import com.kragnoth.treemendous.data.ConfigLootCondition;
import com.kragnoth.treemendous.worldgen.AttachedToLogsDecorator;
import com.kragnoth.treemendous.worldgen.ClimateTreesFeature;
import com.kragnoth.treemendous.worldgen.EllipsoidFoliagePlacer;
import com.kragnoth.treemendous.worldgen.FallenOrStandingFeature;
import com.kragnoth.treemendous.worldgen.FallenTreeFeature;
import com.kragnoth.treemendous.worldgen.LimbedTrunkPlacer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Treemendous.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Treemendous.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Treemendous.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Treemendous.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Treemendous.MOD_ID);
    private static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS = DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, Treemendous.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Treemendous.MOD_ID);
    /** On a chunk from when it has generated until it first ticks; saved, as that can be in a later session. */
    public static final Supplier<AttachmentType<Boolean>> NEW_CHUNK = ATTACHMENTS.register("new_chunk",
        () -> AttachmentType.builder(() -> true).serialize(Codec.BOOL).build());
    private static final DeferredRegister<TrunkPlacerType<?>> TRUNKS = DeferredRegister.create(Registries.TRUNK_PLACER_TYPE, Treemendous.MOD_ID);
    private static final DeferredRegister<FoliagePlacerType<?>> FOLIAGE = DeferredRegister.create(Registries.FOLIAGE_PLACER_TYPE, Treemendous.MOD_ID);

    public static final DeferredHolder<Feature<?>, ClimateTreesFeature> CLIMATE_TREES =
        FEATURES.register("climate_trees", () -> new ClimateTreesFeature(ClimateTreesFeature.Config.CODEC));
    public static final DeferredHolder<Feature<?>, FallenOrStandingFeature> FALLEN_OR_STANDING =
        FEATURES.register("fallen_or_standing", () -> new FallenOrStandingFeature(FallenOrStandingFeature.Settings.CODEC));
    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<LimbedTrunkPlacer>> LIMBED_TRUNK =
        TRUNKS.register("limbed_trunk_placer", () -> new TrunkPlacerType<>(LimbedTrunkPlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<EllipsoidFoliagePlacer>> ELLIPSOID_FOLIAGE =
        FOLIAGE.register("ellipsoid_foliage_placer", () -> new FoliagePlacerType<>(EllipsoidFoliagePlacer.CODEC));

    public static final Supplier<LootItemConditionType> CONFIG_LOOT = LOOT_CONDITIONS.register("config", () -> new LootItemConditionType(ConfigLootCondition.CODEC));
    private static final DeferredRegister<TreeDecoratorType<?>> DECORATORS = DeferredRegister.create(Registries.TREE_DECORATOR_TYPE, Treemendous.MOD_ID);
    public static final Supplier<TreeDecoratorType<AttachedToLogsDecorator>> ATTACHED_TO_LOGS =
        DECORATORS.register("attached_to_logs", () -> new TreeDecoratorType<>(AttachedToLogsDecorator.CODEC));

    static {
        FEATURES.register("fallen_tree", () -> new FallenTreeFeature(FallenTreeFeature.Settings.CODEC));
        CONDITIONS.register("config", () -> ConfigCondition.CODEC);
        TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.treemendous"))
            .icon(() -> new ItemStack(ModBlocks.WILLOW.sapling.get()))
            .displayItems((parameters, output) -> {
                // one entry per door design, shown as its vanilla original; the other woods are found by searching
                ITEMS.getEntries().forEach(item -> {
                    if (!isListed(item.get())) {
                        return;
                    }
                    if (StyledBlocks.isFolded(item.get())) {
                        output.accept(item.get(), CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY);
                    } else {
                        output.accept(item.get());
                    }
                });
                // other mods' branches: found by searching, so a big modpack does not bury this tab
                ModdedTrees.items().stream().filter(block -> isListed(block.asItem()))
                    .forEach(item -> output.accept(item, CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY));
                StyledBlocks.GROUPS.stream().filter(StyledBlocks.Group::isOn).forEach(group -> output.accept(group.base.get(), CreativeModeTab.TabVisibility.PARENT_TAB_ONLY));
            })
            .build());
    }

    private ModRegistries() {}

    /** Whether creative shows an item of ours: not while the feature it belongs to is switched off. */
    public static boolean isListed(final Item item) {
        String name = BuiltInRegistries.ITEM.getKey(item).getPath();
        String wood = name.startsWith("stripped_") ? name.substring("stripped_".length()) : name;
        if (WoodSet.ALL.stream().anyMatch(set -> wood.startsWith(set.name + "_") && !Config.speciesOn(set.name))) {
            return false;
        }
        StyledBlocks.Group group = StyledBlocks.groupOf(item);
        if (group != null && !group.isOn() && StyledBlocks.isStyled(item)) {
            return false;
        }
        if (item instanceof BlockItem block) {
            if (block.getBlock() instanceof TwigsBlock) {
                return Config.TWIGS.get();
            }
            if (block.getBlock() instanceof PendantBlock) {
                return Config.CATKINS_AND_CONES.get();
            }
            if (block.getBlock() instanceof BranchBlock) {
                return name.endsWith("_leafy_branch") ? Config.LEAFY_BRANCHES.get() : Config.THIN_LIMBS.get();
            }
        }
        return Config.FRUIT.get() || !ModFoods.isFood(item);
    }

    public static void register(final IEventBus bus) {
        ModBlocks.init();
        StyledBlocks.init();
        ModFoods.init();
        ATTACHMENTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        DECORATORS.register(bus);
        TABS.register(bus);
        FEATURES.register(bus);
        TRUNKS.register(bus);
        FOLIAGE.register(bus);
        CONDITIONS.register(bus);
        LOOT_CONDITIONS.register(bus);
        ModdedTrees.init(bus);
    }
}
