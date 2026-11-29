package com.blackclover.mod.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;
import net.minecraft.util.Mth;

abstract class RpgPanel extends Screen {
    static final int GOLD = 0xFFF2D394;
    static final int CREAM = 0xFFFAF1E2;
    static final int MUTED = 0xFFB8ABBD;
    static final int GREEN = 0xFF95D1B5;
    static final int BLUE = 0xFF8ABFFF;
    static final int DARK = 0xFF292331;
    int left, top, panelWidth, panelHeight, rowHeight;

    RpgPanel(String key) { super(t(key)); }

    static Component t(String key, Object... args) {
        return Component.translatable("rpg.blackclover." + key, args);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 12, 384);
        panelHeight = Math.min(height - 12, 246);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        rowHeight = Mth.clamp((panelHeight - 100) / 6, 16, 23);
    }

    void panel(GuiGraphics g) {
        renderBackground(g);
        g.fill(left - 2, top - 2, left + panelWidth + 2, top + panelHeight + 2, 0xA0000000);
        g.fillGradient(left, top, left + panelWidth, top + panelHeight, 0xFF221C2A, 0xFF15131D);
        g.renderOutline(left, top, panelWidth, panelHeight, 0xFF68523C);
        g.fill(left + 12, top, left + panelWidth - 12, top + 1, 0xFFD6AD6F);
        g.drawString(font, title, left + 14, top + 13, GOLD, false);
    }

    void text(GuiGraphics g, Component text, int x, int y, int maxWidth, int color) {
        g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(text, Math.max(1, maxWidth))), x, y, color, false);
    }

    void right(GuiGraphics g, Component text, int right, int y, int color) {
        g.drawString(font, text, right - font.width(text), y, color, false);
    }

    void bar(GuiGraphics g, int x, int y, int width, double ratio, int color) {
        g.fill(x, y, x + width, y + 3, 0xFF383040);
        g.fill(x, y, x + (int) Math.round(width * Mth.clamp(ratio, 0, 1)), y + 3, color);
    }

    Button button(Component label, int x, int y, int width, int height, Button.OnPress action) {
        return addRenderableWidget(Button.builder(label, action).bounds(x, y, width, height).build());
    }

    void tooltip(Button button, Component text) { button.setTooltip(Tooltip.create(text)); }

    @Override
    public boolean isPauseScreen() { return false; }
}
