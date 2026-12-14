package com.blackclover.mod.client;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.network.SyncManaPacket;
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
    private static final int ICON = 15;
    private static final int OFF = 0xFF6A6A74;
    /** Une silhouette dans son contour, la meme fendue, et un lanceur au centre de son anneau. */
    private static final String[] SKIN_GLYPH = {
            "...#####...",
            "..#.....#..",
            ".#..###..#.",
            ".#..###..#.",
            "#.........#",
            "#.#######.#",
            "#.#######.#",
            "#..#####..#",
            ".#..###..#.",
            "..#.....#..",
            "...#####..."};
    private static final String[] CRACK_GLYPH = {
            "......#....",
            ".....#.....",
            "....##.....",
            ".....##....",
            "......#....",
            ".....#.....",
            "....##.....",
            ".....##....",
            "......#....",
            ".....#.....",
            "....#......"};
    private static final String[] ZONE_GLYPH = {
            "...#...#...",
            "..#.....#..",
            ".#.......#.",
            "#....#....#",
            "....###....",
            "...#####...",
            "....###....",
            "#....#....#",
            ".#.......#.",
            "..#.....#..",
            "...#...#..."};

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

        arts(g, font, x, y - ICON - 3, color);
        form(g, font, x, y - ICON - 3 - 16, mc.player.getId(), partialTick);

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

    /** Forme en cours, au-dessus des icones : son nom, les secondes restantes et une barre qui se vide. */
    private static void form(GuiGraphics g, Font font, int x, int y, int entityId, float partialTick) {
        var form = ClientForms.active(entityId);
        if (form == null) return;
        int color = 0xFF000000 | form.color();
        int ticks = ClientForms.remaining(entityId);
        g.drawString(font, trim(font, form.displayName(), WIDTH - 30), x, y, color, true);
        if (ticks >= 0) {
            String seconds = (ticks + 19) / 20 + "s";
            g.drawString(font, seconds, x + WIDTH - font.width(seconds), y, ticks < 100 ? 0xFFFF6B6B : 0xFFFFFFFF, true);
        }
        g.fill(x, y + 9, x + WIDTH, y + 12, 0xFF000000);
        g.fill(x, y + 10, x + Math.round(WIDTH * ClientForms.left(entityId, partialTick)), y + 11, color);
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

    /**
     * Peau et Zone de mana, au-dessus du panneau, des qu'elles sont debloquees. Peau : une silhouette dans son contour, qui s'allume a
     * l'impact et se fend a sec. Zone : un anneau, sa touche a cote, ou sa recharge en secondes.
     */
    private static void arts(GuiGraphics g, Font font, int x, int y, int color) {
        if (ClientManaData.art(SyncManaPacket.SKIN)) {
            boolean broken = ClientManaData.art(SyncManaPacket.SKIN_BROKEN);
            frame(g, x, y, broken ? OFF : color);
            int fill = broken ? OFF : mix(color, 0xFFFFFFFF, ManaFx.film(Minecraft.getInstance().player, 0));
            glyph(g, x, y, SKIN_GLYPH, fill);
            if (broken) glyph(g, x, y, CRACK_GLYPH, 0xFFFF6B6B);
            x += ICON + 3;
        }
        if (!ClientManaData.art(SyncManaPacket.ZONE)) return;
        boolean open = ClientManaData.art(SyncManaPacket.ZONE_OPEN);
        int cooldown = open ? 0 : ClientManaData.zoneCooldown();
        frame(g, x, y, cooldown > 0 ? OFF : color);
        if (open) g.fill(x + 1, y + 1, x + ICON - 1, y + ICON - 1, color & 0x00FFFFFF | 0x66000000);
        glyph(g, x, y, ZONE_GLYPH, cooldown > 0 ? OFF : open ? 0xFFFFFFFF : color);
        String label = cooldown > 0 ? (cooldown + 19) / 20 + "s" : BCKeys.MANA_ZONE.getTranslatedKeyMessage().getString();
        g.drawString(font, label, x + ICON + 3, y + (ICON - 7) / 2, cooldown > 0 ? 0xFFFF6B6B : 0xFFFFFFFF, true);
    }

    private static void frame(GuiGraphics g, int x, int y, int color) {
        g.fill(x, y, x + ICON, y + ICON, PANEL);
        g.renderOutline(x, y, ICON, ICON, color);
    }

    /** Dessin d'icone, un pixel par caractere, centre dans le cadre. */
    private static void glyph(GuiGraphics g, int x, int y, String[] rows, int color) {
        int left = x + (ICON - rows[0].length()) / 2, top = y + (ICON - rows.length) / 2;
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < rows[row].length(); column++) {
                if (rows[row].charAt(column) == '#') g.fill(left + column, top + row, left + column + 1, top + row + 1, color);
            }
        }
    }

    private static int mix(int from, int to, float share) {
        return net.minecraft.util.FastColor.ARGB32.lerp(Math.max(0, Math.min(1, share)), from, to);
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
