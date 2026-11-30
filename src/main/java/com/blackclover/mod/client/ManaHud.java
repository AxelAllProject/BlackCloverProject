package com.blackclover.mod.client;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * HUD en bas a gauche : sort precedent / selectionne / suivant, barre de charge,
 * barre de mana, barre de temps stocke (si l'attribut l'utilise) et niveau.
 */
public class ManaHud implements IGuiOverlay {
    private static final int WIDTH = 124;
    private static final int BAR_H = 5;

    private static final int PANEL = 0x99000000;
    private static final int BAR_BG = 0xFF1A1A22;
    private static final int MANA_A = 0xFF3FA9F5;
    private static final int MANA_B = 0xFF8FE3FF;
    private static final int TIME_A = 0xFFB8862B;
    private static final int TIME_B = 0xFFF5DC8C;
    private static final int CHARGE = 0xFFFFFFFF;
    private static final int TEMPO_PIP = 4;
    private static final int TEMPO_ON = 0xFFF5B942;
    private static final int TEMPO_OFF = 0xFF2A2A33;

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        // Les paliers de Tempo sont rendus avant le panneau : ils existent aussi sans grimoire.
        tempo(g, screenHeight);
        MagicAttribute attr = ClientManaData.attribute();
        if (attr == null) return;
        Spell spell = ClientManaData.selectedSpell();
        if (spell == null) return;

        Font font = mc.font;
        int color = 0xFF000000 | attr.color();
        boolean stored = attr.usesStoredTime();
        // 4 lignes de texte (44 px) + barre de mana (15 px) + barre de temps stocke (15 px) + marges
        int height = 4 + 44 + 15 + (stored ? 15 : 0) + 4;
        int x = 6;
        int y = screenHeight - height - 6;

        g.fill(x, y, x + WIDTH, y + height, PANEL);
        g.fill(x, y, x + 2, y + height, color);

        int tx = x + 6;
        int ty = y + 4;
        int count = attr.spells().size();
        int sel = ClientManaData.selected();

        // Sort precedent (estompe)
        g.drawString(font, trim(font, attr.spell(sel - 1).displayName(), WIDTH - 12), tx, ty, 0xFF777777, false);
        ty += 11;

        // Sort selectionne + recharge
        int cd = ClientManaData.cooldown(sel);
        Component name = Component.literal((sel + 1) + "/" + count + "  ").append(spell.displayName());
        g.drawString(font, trim(font, name, WIDTH - 40), tx, ty, cd > 0 ? 0xFF999999 : color, true);
        String state = cd > 0 ? String.format("%.1fs", cd / 20f) : Component.translatable("hud.blackclover.ready").getString();
        g.drawString(font, state, x + WIDTH - 5 - font.width(state), ty, cd > 0 ? 0xFFFF6B6B : 0xFF7CFC9A, true);
        ty += 11;

        // Sort suivant (estompe)
        g.drawString(font, trim(font, attr.spell(sel + 1).displayName(), WIDTH - 12), tx, ty, 0xFF777777, false);
        ty += 11;

        // Barre de charge ou cout du sort
        if (ClientManaData.charging() && spell.chargeable()) {
            bar(g, tx, ty + 2, WIDTH - 12, ClientManaData.charge(), CHARGE, color);
        } else {
            String cost = Component.translatable("hud.blackclover.cost", spell.manaCost()).getString()
                    + (spell.storedTimeCost() > 0 ? "  " + Component.translatable("hud.blackclover.time_cost", spell.storedTimeCost()).getString() : "")
                    + (spell.chargeable() ? "  " + Component.translatable("hud.blackclover.chargeable").getString() : "");
            g.drawString(font, cost, tx, ty, 0xFFAAAAAA, false);
        }
        ty += 11;

        // Mana
        float manaRatio = ClientManaData.maxMana() <= 0 ? 0 : ClientManaData.mana() / ClientManaData.maxMana();
        bar(g, tx, ty, WIDTH - 12, manaRatio, MANA_A, MANA_B);
        String mana = Math.round(ClientManaData.mana()) + "/" + ClientManaData.maxMana();
        g.drawString(font, mana, x + WIDTH - 5 - font.width(mana), ty + BAR_H + 1, 0xFFCFEFFF, false);
        g.drawString(font, Component.translatable("hud.blackclover.level", ClientManaData.level()), tx, ty + BAR_H + 1, 0xFFDDDDDD, false);
        ty += 11;

        // Temps stocke
        if (stored) {
            ty += 4;
            float timeRatio = ClientManaData.maxStoredTime() <= 0 ? 0 : ClientManaData.storedTime() / (float) ClientManaData.maxStoredTime();
            bar(g, tx, ty, WIDTH - 12, timeRatio, TIME_A, TIME_B);
            String t = ClientManaData.storedTime() + "/" + ClientManaData.maxStoredTime();
            g.drawString(font, Component.translatable("hud.blackclover.stored_time"), tx, ty + BAR_H + 1, 0xFFF5DC8C, false);
            g.drawString(font, t, x + WIDTH - 5 - font.width(t), ty + BAR_H + 1, 0xFFF5DC8C, false);
        }
    }

    /** Paliers de Tempo : points discrets a droite du panneau, masques quand la jauge est vide. */
    private static void tempo(GuiGraphics g, int screenHeight) {
        int tier = ClientTempo.tier();
        if (tier <= 0) return;
        int max = Math.max(tier, BCConfig.TEMPO_TIERS.get());
        int x = 6 + WIDTH + 4;
        int y = screenHeight - 12;
        for (int i = 0; i < max; i++) {
            int left = x + i * (TEMPO_PIP + 2);
            g.fill(left - 1, y - 1, left + TEMPO_PIP + 1, y + TEMPO_PIP + 1, 0xAA000000);
            g.fill(left, y, left + TEMPO_PIP, y + TEMPO_PIP, i < tier ? TEMPO_ON : TEMPO_OFF);
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int w, float ratio, int colorA, int colorB) {
        ratio = Math.max(0, Math.min(1, ratio));
        g.fill(x - 1, y - 1, x + w + 1, y + BAR_H + 1, 0xFF000000);
        g.fill(x, y, x + w, y + BAR_H, BAR_BG);
        int filled = Math.round(w * ratio);
        if (filled > 0) {
            g.fillGradient(x, y, x + filled, y + BAR_H, colorB, colorA);
        }
    }

    private static String trim(Font font, Component c, int maxWidth) {
        String s = c.getString();
        if (font.width(s) <= maxWidth) return s;
        return font.plainSubstrByWidth(s, maxWidth - font.width("…")) + "…";
    }
}
