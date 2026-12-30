package com.kragnoth.treemendous.registry;

import com.kragnoth.treemendous.Treemendous;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

/**
 * Our boats. In 1.21.1 a boat's wood is a value of the enum Boat.Type; NeoForge adds these to it before the game starts, as
 * listed in META-INF/enumextensions.json. Nothing here may touch our registries: they do not exist yet at that point.
 */
public final class BoatTypes {
    public static final EnumProxy<Boat.Type> ALDER = type("alder");
    public static final EnumProxy<Boat.Type> ASH = type("ash");
    public static final EnumProxy<Boat.Type> ASPEN = type("aspen");
    public static final EnumProxy<Boat.Type> BANYAN = type("banyan");
    public static final EnumProxy<Boat.Type> BLACKTHORN = type("blackthorn");
    public static final EnumProxy<Boat.Type> CEDAR = type("cedar");
    public static final EnumProxy<Boat.Type> EBONY = type("ebony");
    public static final EnumProxy<Boat.Type> ELDER = type("elder");
    public static final EnumProxy<Boat.Type> HAZEL = type("hazel");
    public static final EnumProxy<Boat.Type> HEMLOCK = type("hemlock");
    public static final EnumProxy<Boat.Type> IRONWOOD = type("ironwood");
    public static final EnumProxy<Boat.Type> OLIVE = type("olive");
    public static final EnumProxy<Boat.Type> POPLAR = type("poplar");
    public static final EnumProxy<Boat.Type> ROWAN = type("rowan");
    public static final EnumProxy<Boat.Type> SILVERBELL = type("silverbell");
    public static final EnumProxy<Boat.Type> WILLOW = type("willow");
    public static final EnumProxy<Boat.Type> YEW = type("yew");

    private BoatTypes() {}

    private static EnumProxy<Boat.Type> type(final String wood) {
        Supplier<Block> planks = () -> BuiltInRegistries.BLOCK.get(Treemendous.id(wood + "_planks"));
        Supplier<Item> stick = () -> Items.STICK;
        return new EnumProxy<>(Boat.Type.class, planks, Treemendous.MOD_ID + ":" + wood, item(wood + "_boat"), item(wood + "_chest_boat"), stick, false);
    }

    private static Supplier<Item> item(final String name) {
        return () -> BuiltInRegistries.ITEM.get(Treemendous.id(name));
    }

    /** The enum constant's name, which has to start with the mod's id. */
    static String constant(final String wood) {
        return "TREEMENDOUS_" + wood.toUpperCase(Locale.ROOT);
    }
}
