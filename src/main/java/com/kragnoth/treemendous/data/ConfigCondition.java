package com.kragnoth.treemendous.data;

import com.kragnoth.treemendous.Config;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Loads a recipe only while a config switch is on: {@code {"type": "treemendous:config", "switch": "branchRecipes"}}. */
public record ConfigCondition(String name) implements ICondition {
    /** A switch's name; a typo in a data file is an error, not a silent "on". */
    static final Codec<String> SWITCH = Codec.STRING.validate(name ->
        Config.isSwitch(name) ? DataResult.success(name) : DataResult.error(() -> "No such Treemendous config switch: " + name));
    public static final MapCodec<ConfigCondition> CODEC = SWITCH.fieldOf("switch").xmap(ConfigCondition::new, ConfigCondition::name);

    @Override
    public boolean test(final IContext context) {
        return Config.isOn(this.name);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
