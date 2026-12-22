package com.kragnoth.treemendous.client;

import com.kragnoth.treemendous.registry.StyledBlocks;
import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

/** "Hold Shift" on any door or trapdoor design shows it in every wood. Works anywhere tooltips do, JEI included. */
public record VariantTooltip(List<ItemStack> stacks) implements TooltipComponent {
    static void gather(final RenderTooltipEvent.GatherComponents event) {
        StyledBlocks.Group group = StyledBlocks.groupOf(event.getItemStack().getItem());
        if (group == null || !group.isOn()) {
            return;
        }
        if (!Minecraft.getInstance().hasShiftDown()) {
            Component hint = Component.translatable("tooltip.treemendous.variants", group.variants().size() + 1).withStyle(ChatFormatting.DARK_GRAY);
            event.getTooltipElements().add(Either.left(hint));
            return;
        }
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(new ItemStack(group.base.get()));
        group.variants().forEach(variant -> stacks.add(new ItemStack(variant.get())));
        event.getTooltipElements().add(Either.right(new VariantTooltip(stacks)));
    }

    static final class Renderer implements ClientTooltipComponent {
        private static final int COLUMNS = 9;
        private static final int CELL = 18;
        private final List<ItemStack> stacks;

        Renderer(final VariantTooltip tooltip) {
            this.stacks = tooltip.stacks();
        }

        @Override
        public int getHeight(final Font font) {
            return (this.stacks.size() + COLUMNS - 1) / COLUMNS * CELL + 2;
        }

        @Override
        public int getWidth(final Font font) {
            return Math.min(COLUMNS, this.stacks.size()) * CELL;
        }

        @Override
        public void extractImage(final Font font, final int x, final int y, final int w, final int h, final GuiGraphicsExtractor graphics) {
            for (int i = 0; i < this.stacks.size(); i++) {
                graphics.fakeItem(this.stacks.get(i), x + i % COLUMNS * CELL + 1, y + i / COLUMNS * CELL + 1);
            }
        }
    }
}
