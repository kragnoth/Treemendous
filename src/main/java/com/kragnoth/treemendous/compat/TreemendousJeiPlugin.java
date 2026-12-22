package com.kragnoth.treemendous.compat;

import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.registry.StyledBlocks;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import net.minecraft.resources.Identifier;

/**
 * Our variants are hidden from JEI's list by the c:hidden_from_recipe_viewers item tag, so the vanilla original has to
 * answer searches for them. The page listing every wood is JEI's own item tag page (treemendous:door_designs/...).
 */
@JeiPlugin
public final class TreemendousJeiPlugin implements IModPlugin {
    @Override
    public Identifier getPluginUid() {
        return Treemendous.id("jei");
    }

    @Override
    public void registerIngredientAliases(final IIngredientAliasRegistration registration) {
        for (StyledBlocks.Group group : StyledBlocks.GROUPS) {
            if (!group.isOn()) {
                continue;
            }
            List<String> names = group.variants().stream().map(variant -> variant.get().getDescriptionId()).toList();
            registration.addAliases(group.base.get().asItem(), names);
        }
    }
}
