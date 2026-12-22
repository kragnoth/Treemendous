package com.kragnoth.treemendous.registry;

import java.util.List;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Fruit and nuts our trees drop from their leaves, like oak's apples (loot: tools/gen_data.py, icons:
 * tools/art/draw_foods.py). Values sit around sweet berries (2 / 0.1): the bitter raw ones (rowan, sloe) a little below,
 * the nut and the fig a little above.
 */
public final class ModFoods {
    public static final DeferredItem<Item> HAZELNUT = food("hazelnut", 2, 0.3F);
    public static final DeferredItem<Item> ELDERBERRIES = food("elderberries", 2, 0.1F);
    public static final DeferredItem<Item> ROWAN_BERRIES = food("rowan_berries", 1, 0.1F);
    public static final DeferredItem<Item> SLOES = food("sloes", 1, 0.1F);
    public static final DeferredItem<Item> BANYAN_FIG = food("banyan_fig", 3, 0.3F);
    public static final DeferredItem<Item> OLIVES = food("olives", 2, 0.2F);

    private ModFoods() {}

    static void init() {}

    static boolean isFood(final Item item) {
        return List.of(HAZELNUT, ELDERBERRIES, ROWAN_BERRIES, SLOES, BANYAN_FIG, OLIVES).stream().anyMatch(food -> food.get() == item);
    }

    private static DeferredItem<Item> food(final String name, final int nutrition, final float saturation) {
        FoodProperties food = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build();
        return ModRegistries.ITEMS.registerSimpleItem(name, () -> new Item.Properties().food(food));
    }
}
