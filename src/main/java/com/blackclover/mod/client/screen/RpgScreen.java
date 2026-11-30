package com.blackclover.mod.client.screen;

import com.blackclover.mod.client.ClientRpgData;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.RpgActionPacket;
import com.blackclover.mod.rpg.RpgAchievement;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgConfig;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class RpgScreen extends RpgPanel {
    private enum Tab { STATS, ACHIEVEMENTS, KINGDOMS }
    private static final int PAGE_SIZE = 6;
    private Tab tab = Tab.STATS;
    private int page;
    private final List<Button> spend = new ArrayList<>();

    public RpgScreen() { super("title"); }

    @Override
    protected void init() {
        super.init();
        spend.clear();
        var state = ClientRpgData.state();
        int w = (panelWidth - 28) / Tab.values().length;
        for (Tab option : Tab.values()) {
            Button control = button(t("tab." + option.name().toLowerCase(Locale.ROOT)),
                    left + 14 + w * option.ordinal(), top + 29, w - 2, 17, ignored -> {
                        tab = option;
                        rebuildWidgets();
                    });
            control.active = option != tab;
        }
        // Sans repartition manuelle, la fiche se lit : la progression vient de la pratique et du rang.
        if (tab == Tab.STATS && RpgConfig.MANUAL_POINTS.get()) {
            int row = statsY();
            for (var stat : state.stats()) {
                var b = button(Component.literal("+"), left + panelWidth - 31, row - 3, 17, 15,
                        ignored -> BCNetwork.sendToServer(RpgActionPacket.invest(stat.type())));
                tooltip(b, t("invest", t("stat." + stat.type().id())));
                spend.add(b);
                row += rowHeight;
            }
        } else if (tab == Tab.ACHIEVEMENTS) {
            Button previous = button(Component.literal("‹"), left + panelWidth - 64, top + panelHeight - 23, 22, 15,
                    ignored -> { page--; rebuildWidgets(); });
            Button next = button(Component.literal("›"), left + panelWidth - 36, top + panelHeight - 23, 22, 15,
                    ignored -> { page++; rebuildWidgets(); });
            previous.active = page > 0;
            next.active = (page + 1) * PAGE_SIZE < state.achievements().size();
        }
    }

    private int statsY() { return top + 91; }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        var state = ClientRpgData.state();
        if (state == null) return;
        panel(g);
        int rankWidth = panelWidth - font.width(title) - 42;
        int rankX = left + panelWidth - 14 - Math.min(rankWidth, font.width(state.rank()));
        text(g, state.rank(), rankX, top + 13, rankWidth, CREAM);
        if (tab == Tab.STATS) drawStats(g, mouseX, mouseY);
        else if (tab == Tab.ACHIEVEMENTS) drawAchievements(g, mouseX, mouseY);
        else drawKingdoms(g);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawStats(GuiGraphics g, int mouseX, int mouseY) {
        var state = ClientRpgData.state();
        var character = RpgCharacters.get(ResourceLocation.tryParse(state.character()));
        int x = left + 14;
        if (character != null) text(g, character.name(), x, top + 53, panelWidth / 2, CREAM);
        right(g, t("level", state.level()), left + panelWidth - 14, top + 53, GOLD);
        Component xp = state.level() >= 50 ? t("level_max") : t("xp", state.xp(), state.xpNext());
        text(g, xp, x, top + 67, panelWidth / 2, MUTED);
        if (RpgConfig.MANUAL_POINTS.get()) {
            right(g, t("points", state.availablePoints()), left + panelWidth - 14, top + 67, GOLD);
        }
        double experience = state.level() >= 50 ? 1 : (double) state.xp() / state.xpNext();
        bar(g, x, top + 79, panelWidth - 28, experience, GOLD);

        int y = statsY();
        Component trainingProgress = null;
        for (int index = 0; index < state.stats().size(); index++) {
            var stat = state.stats().get(index);
            if (index < spend.size()) spend.get(index).active = stat.canInvest();
            g.fill(x, y - 3, left + panelWidth - 36, y + rowHeight - 6, DARK);
            text(g, t("stat." + stat.type().id()), x + 5, y, 110, CREAM);
            right(g, Component.literal(bonusLabel(stat.type(), stat.bonus())), x + (panelWidth - 28) / 2 + 10, y, BLUE);
            Component training = t("stat_counts", stat.invested(), stat.trained());
            right(g, training, left + panelWidth - 41, y, MUTED);
            int barWidth = Math.min(65, panelWidth / 6);
            int barX = left + panelWidth - 41 - barWidth;
            bar(g, barX, y + 9, barWidth, (double) stat.marks() / stat.trainingGoal(), BLUE);
            if (mouseX >= barX && mouseX < barX + barWidth && mouseY >= y - 3 && mouseY < y + rowHeight - 5) {
                trainingProgress = t("training_progress", stat.marks(), stat.trainingGoal());
            }
            y += rowHeight;
        }
        if (trainingProgress != null) g.renderTooltip(font, trainingProgress, mouseX, mouseY);
    }

    private static String bonusLabel(RpgStat type, double value) {
        return switch (type) {
            case VITALITY -> formattedValue(value / 2, " ♥", 2);
            case MANA -> String.format(Locale.ROOT, "%+.0f", value);
            default -> formattedValue(value * 100, "%", 1);
        };
    }

    private static String formattedValue(double value, String unit, int decimals) {
        String precision = Math.abs(value - Math.rint(value)) < 1.0e-8 ? "0" : Integer.toString(decimals);
        return String.format(Locale.ROOT, "%+." + precision + "f", value) + unit;
    }

    private void drawAchievements(GuiGraphics g, int mouseX, int mouseY) {
        var state = ClientRpgData.state();
        int x = left + 14;
        int y = top + 56;
        Component next = state.nextLevel() == 0 ? t("rank.maximum") : t("rank.next", state.nextRank(), state.nextLevel());
        text(g, next, x, y, panelWidth - 28, GOLD);
        int missingY = y + 14;
        if (!state.missing().isEmpty()) {
            List<Component> requirements = state.missing().stream().map(RpgScreen::achievementName).toList();
            var message = t("rank.requires").copy();
            for (int i = 0; i < requirements.size(); i++) {
                if (i > 0) message.append(" · ");
                message.append(requirements.get(i));
            }
            text(g, message, x, missingY, panelWidth - 28, MUTED);
            if (mouseY >= missingY && mouseY < missingY + 10 && mouseX >= x && mouseX < left + panelWidth - 14) {
                g.renderComponentTooltip(font, requirements, mouseX, mouseY);
            }
        }
        y += 30;
        Component description = null;
        int from = page * PAGE_SIZE;
        int until = Math.min(state.achievements().size(), from + PAGE_SIZE);
        for (int i = from; i < until; i++) {
            var achievement = state.achievements().get(i);
            g.fill(x, y - 3, left + panelWidth - 14, y + rowHeight - 6, DARK);
            text(g, achievementName(achievement.type().id()), x + 5, y, panelWidth - 112, CREAM);
            right(g, achievement.earned() ? t("earned") : Component.literal(achievement.progress() + " / " + achievement.type().goal()),
                    left + panelWidth - 20, y, achievement.earned() ? GREEN : MUTED);
            if (mouseY >= y - 3 && mouseY < y + rowHeight - 6 && mouseX >= x && mouseX < left + panelWidth - 14) {
                description = t("achievement." + achievement.type().id() + ".detail");
            }
            y += rowHeight;
        }
        if (description != null) g.renderTooltip(font, description, mouseX, mouseY);
    }

    private static Component achievementName(String id) {
        for (var a : RpgAchievement.values()) if (a.id().equals(id)) return t("achievement." + id);
        return Component.literal(id);
    }

    private void drawKingdoms(GuiGraphics g) {
        var state = ClientRpgData.state();
        int x = left + 14;
        int y = top + 57;
        text(g, t("race_value", t("race." + state.race())), x, y, panelWidth - 28, CREAM);
        text(g, t("kingdom_value", t("kingdom." + state.kingdom())), x, y + 14, panelWidth - 28, CREAM);
        text(g, t("style_value", Component.translatable("combat.blackclover." + state.style().id())),
                x, y + 28, panelWidth - 28, MUTED);
        y += 53;
        for (var kingdom : RpgKingdom.values()) {
            int value = state.reputation()[kingdom.ordinal()];
            g.fill(x, y - 4, left + panelWidth - 14, y + 13, DARK);
            text(g, t("kingdom." + kingdom.id()), x + 5, y, panelWidth - 93, CREAM);
            right(g, Component.literal(value > 0 ? "+" + value : Integer.toString(value)), left + panelWidth - 20, y,
                    value == 0 ? MUTED : value > 0 ? GREEN : 0xFFF1A4AA);
            bar(g, left + panelWidth - 138, y + 3, 72, Math.abs(value) / (double) RpgKingdom.MAX_REPUTATION,
                    value < 0 ? 0xFFD28391 : GREEN);
            y += 23;
        }
    }
}
