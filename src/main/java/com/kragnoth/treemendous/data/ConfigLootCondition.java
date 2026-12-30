package com.kragnoth.treemendous.data;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.registry.ModRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/** Drops something only while a config switch is on: {@code {"condition": "treemendous:config", "switch": "fruit"}}. */
public record ConfigLootCondition(String name) implements LootItemCondition {
    public static final MapCodec<ConfigLootCondition> CODEC = ConfigCondition.SWITCH.fieldOf("switch").xmap(ConfigLootCondition::new, ConfigLootCondition::name);

    @Override
    public LootItemConditionType getType() {
        return ModRegistries.CONFIG_LOOT.get();
    }

    @Override
    public boolean test(final LootContext context) {
        return Config.isOn(this.name);
    }
}
