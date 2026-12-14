package com.blackclover.mod.client.screen;

import com.blackclover.mod.client.ClientRpgData;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.magic.MagicAttributes;
import net.minecraft.resources.ResourceLocation;
import com.blackclover.mod.network.RpgActionPacket;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgRace;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class RpgCreationScreen extends RpgPanel {
    private RpgCharacters.Character character;
    private RpgRace race = RpgRace.HUMAN;
    private RpgKingdom kingdom = RpgKingdom.CLOVER;
    private CombatStyle style;
    private Button confirm;
    private Component notice = Component.empty();

    public RpgCreationScreen() { super("create"); }

    @Override
    protected void init() {
        super.init();
        var state = ClientRpgData.state();
        var existingMagic = MagicAttributes.get(ResourceLocation.tryParse(state.magic()));
        List<RpgCharacters.Character> options = RpgCharacters.all().stream()
                .filter(entry -> existingMagic == null || entry.magic() == existingMagic).toList();
        if (options.isEmpty() && existingMagic != null) options = List.of(RpgCharacters.get(existingMagic.id()));
        if (style == null) style = state.style();
        if (character == null && !options.isEmpty()) character = options.get(0);

        int x = left + panelWidth / 2 - 24;
        int w = left + panelWidth - 14 - x;
        int y = top + 39;
        int step = Math.max(28, Math.min(34, (panelHeight - 78) / 4));
        if (!options.isEmpty()) {
            var choice = addRenderableWidget(CycleButton.builder(RpgCharacters.Character::name)
                    .withValues(options).withInitialValue(character).displayOnlyValue()
                    .create(x, y, w, 19, t("character"), (button, value) -> character = value));
            choice.active = options.size() > 1;
            if (!choice.active && !state.magic().isEmpty()) tooltipButton(choice, t("existing_magic"));
        }
        addRenderableWidget(CycleButton.<RpgRace>builder(value -> t("race." + value.id()))
                .withValues(RpgRace.values()).withInitialValue(race).displayOnlyValue()
                .create(x, y + step, w, 19, t("race"), (button, value) -> race = value));
        addRenderableWidget(CycleButton.<RpgKingdom>builder(value -> t("kingdom." + value.id()))
                .withValues(RpgKingdom.values()).withInitialValue(kingdom).displayOnlyValue()
                .create(x, y + 2 * step, w, 19, t("kingdom"), (button, value) -> kingdom = value));
        addRenderableWidget(CycleButton.<CombatStyle>builder(value -> Component.translatable("combat.blackclover." + value.id()))
                .withValues(CombatStyle.values()).withInitialValue(style).displayOnlyValue()
                .create(x, y + 3 * step, w, 19, t("style"), (button, value) -> style = value));
        confirm = button(t("confirm"), left + panelWidth - 126, top + panelHeight - 28, 112, 18, ignored -> submit());
        confirm.active = character != null;
    }

    private static void tooltipButton(CycleButton<?> widget, Component help) {
        widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(help));
    }

    private void submit() {
        confirm.active = false;
        notice = t("waiting");
        BCNetwork.sendToServer(new RpgActionPacket(true, character.id().toString(), race.id(), kingdom.id(), style));
    }

    public void selectionRejected() {
        if (confirm != null && !confirm.active && character != null) {
            confirm.active = true;
            notice = t("rejected");
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        panel(graphics);
        int y = top + 39;
        int step = Math.max(28, Math.min(34, (panelHeight - 78) / 4));
        String[] labels = {"character", "race", "kingdom", "style"};
        for (int i = 0; i < labels.length; i++) {
            text(graphics, t(labels[i]), left + 14, y + i * step + 5, panelWidth / 2 - 39, CREAM);
        }
        if (character != null) {
            text(graphics, t("magic_value", character.magic().displayName()), left + 14, y + 20, panelWidth - 28, MUTED);
        }
        if (character != null) text(graphics, t("race." + race.id() + ".detail"),
                left + 14, y + step + 20, panelWidth - 28, MUTED);
        text(graphics, character == null ? t("no_character") : notice, left + 14, top + panelHeight - 23, panelWidth - 146, MUTED);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
