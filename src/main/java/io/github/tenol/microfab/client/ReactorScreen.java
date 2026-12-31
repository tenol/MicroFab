package io.github.tenol.microfab.client;

import io.github.tenol.microfab.reactor.ReactorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ReactorScreen extends AbstractContainerScreen<ReactorMenu> {
    private static final int TANK_Y = 53, TANK_H = 54, TANK_W = 16;
    private static final int[] TANK_X = {177, 197};
    private Button recipe, previous, next;

    public ReactorScreen(ReactorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 222;
        imageHeight = 235;
        inventoryLabelX = 27;
        inventoryLabelY = 140;
    }

    @Override protected void init() {
        super.init();
        recipe = addRenderableWidget(Button.builder(menu.reaction().title(), b -> action(ReactorMenu.SELECT_RECIPE))
                .bounds(leftPos + 8, topPos + 19, 206, 20).build());
        previous = addRenderableWidget(Button.builder(Component.literal("<"), b -> action(ReactorMenu.PREVIOUS))
                .bounds(leftPos + 8, topPos + 113, 24, 19).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> action(ReactorMenu.NEXT))
                .bounds(leftPos + 146, topPos + 113, 24, 19).build());
    }

    private void action(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        recipe.setMessage(menu.reaction().title());
        previous.active = menu.currentPage() > 0;
        next.active = menu.currentPage() + 1 < menu.pages();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        for (int i = 0; i < 2; i++) if (overTank(i, mouseX, mouseY)) {
            FluidStack fluid = menu.fluid(i);
            List<Component> text = new ArrayList<>();
            text.add(Component.translatable(i == 0 ? "gui.microfab.input_fluid" : "gui.microfab.output_fluid"));
            text.add(fluid.isEmpty() ? Component.translatable("gui.microfab.empty") : fluid.getHoverName());
            text.add(Component.translatable("gui.microfab.fluid_amount", menu.fluidAmount(i), menu.fluidCapacity(i)));
            text.add(Component.translatable("gui.microfab.bucket_hint"));
            graphics.renderTooltip(font, text, Optional.empty(), mouseX, mouseY);
        }
    }

    private boolean overTank(int tank, double x, double y) {
        return x >= leftPos + TANK_X[tank] && x < leftPos + TANK_X[tank] + TANK_W
                && y >= topPos + TANK_Y && y < topPos + TANK_Y + TANK_H;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        for (int i = 0; i < 2; i++) if (overTank(i, x, y)) {
            if (button == 0 || button == 1) action(i == 0 ? ReactorMenu.INPUT_BUCKET : ReactorMenu.OUTPUT_BUCKET);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + h, 0xFF555555);
        g.fill(x + 1, y + 1, x + w, y + h, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242424);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFFBBBBBB);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFFC6C6C6);
        for (int i = 0; i < ReactorMenu.PAGE_SIZE; i++) {
            box(graphics, x + 8 + i * 18, y + 55, 18, 18, menu.available(0, i) ? 0xFF8B8B8B : 0xFFB2B2B2);
            box(graphics, x + 8 + i * 18, y + 90, 18, 18, menu.available(1, i) ? 0xFF8B8B8B : 0xFFB2B2B2);
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            box(graphics, x + 26 + col * 18, y + 151 + row * 18, 18, 18, 0xFF8B8B8B);
        for (int i = 0; i < 9; i++) box(graphics, x + 26 + i * 18, y + 209, 18, 18, 0xFF8B8B8B);

        for (int i = 0; i < 2; i++) {
            int tx = x + TANK_X[i], ty = y + TANK_Y;
            box(graphics, tx, ty, TANK_W, TANK_H, 0xFF474747);
            FluidStack stack = menu.fluid(i);
            int cap = menu.fluidCapacity(i);
            if (!stack.isEmpty() && cap > 0) {
                int filled = Math.max(1, (int) Math.min(TANK_H - 2, (long)(TANK_H - 2) * stack.getAmount() / cap));
                int tint = stack.getFluid() == Fluids.WATER ? 0xFF3F76E4
                        : IClientFluidTypeExtensions.of(stack.getFluid()).getTintColor(stack) | 0xFF000000;
                graphics.fill(tx + 1, ty + TANK_H - 1 - filled, tx + TANK_W - 1, ty + TANK_H - 1, tint);
            }
            for (int tick = 1; tick < 4; tick++)
                graphics.fill(tx + TANK_W - 5, ty + tick * TANK_H / 4, tx + TANK_W - 1, ty + tick * TANK_H / 4 + 1, 0xAAFFFFFF);
        }
        graphics.fill(x + 177, y + 113, x + 213, y + 122, 0xFF555555);
        graphics.fill(x + 178, y + 114, x + 178 + 34 * menu.progress() / 100, y + 121, 0xFF76B36C);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        graphics.drawString(font, Component.translatable("gui.microfab.input_items"), 8, 44, 0x404040, false);
        graphics.drawString(font, Component.translatable("gui.microfab.output_items"), 8, 79, 0x404040, false);
        graphics.drawString(font, Component.translatable("gui.microfab.in_short"), 177, 43, 0x404040, false);
        graphics.drawString(font, Component.translatable("gui.microfab.out_short"), 197, 43, 0x404040, false);
        String pages = (menu.currentPage() + 1) + " / " + menu.pages();
        graphics.drawString(font, pages, 89 - font.width(pages) / 2, 119, 0x404040, false);
        String percent = menu.progress() + "%";
        graphics.drawString(font, percent, 195 - font.width(percent) / 2, 124, 0x404040, false);
        Component volume = Component.translatable("gui.microfab.volume", menu.volume());
        graphics.drawString(font, volume, imageWidth - 8 - font.width(volume), 6, 0x404040, false);
    }
}
