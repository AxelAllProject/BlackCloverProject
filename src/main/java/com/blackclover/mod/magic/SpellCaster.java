package com.blackclover.mod.magic;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.GrimoireItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Logique serveur du lancement des sorts : verifications, charge, consommation, recharge, experience. */
public final class SpellCaster {
    private SpellCaster() {}

    /** Touche de lancement enfoncee. */
    public static void onCastPressed(ServerPlayer player) {
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        Spell spell = data.selectedSpell();
        if (spell == null) {
            fail(player, "message.blackclover.no_attribute");
            return;
        }
        if (!GrimoireItem.hasOwnGrimoire(player, data.attributeId())) {
            fail(player, "message.blackclover.no_grimoire");
            return;
        }
        if (!checkResources(player, data, spell)) return;

        if (spell.chargeable()) {
            if (data.isCharging()) return;
            data.startCharge(player.level().getGameTime(), data.selected());
            spell.startCharge(player);
        } else {
            execute(player, data, spell, 0f);
        }
    }

    /** Touche de lancement relachee : declenche un sort chargeable. */
    public static void onCastReleased(ServerPlayer player) {
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null || !data.isCharging()) return;
        Spell spell = data.selectedSpell();
        if (spell == null || data.chargeSpell() != data.selected()) {
            data.cancelCharge();
            return;
        }
        float charge = chargeRatio(player, data, spell);
        data.cancelCharge();
        if (!GrimoireItem.hasOwnGrimoire(player, data.attributeId())) {
            fail(player, "message.blackclover.no_grimoire");
            return;
        }
        if (!checkResources(player, data, spell)) return;
        execute(player, data, spell, charge);
    }

    /** Appele chaque tick serveur pour les effets de charge. */
    public static void tickCharge(ServerPlayer player, ManaData data) {
        if (!data.isCharging()) return;
        Spell spell = data.selectedSpell();
        if (spell == null) { data.cancelCharge(); return; }
        spell.chargeTick(player, new SpellContext(data, chargeRatio(player, data, spell), data.level()));
        GrimoireFamiliars.open(player, 10);
    }

    public static float chargeRatio(ServerPlayer player, ManaData data, Spell spell) {
        if (!spell.chargeable() || !data.isCharging()) return 0f;
        long held = player.level().getGameTime() - data.chargeStart();
        return Math.min(1f, held / (float) spell.maxChargeTicks());
    }

    private static boolean checkResources(ServerPlayer player, ManaData data, Spell spell) {
        long now = player.level().getGameTime();
        int cd = data.cooldownRemaining(spell, now);
        if (cd > 0) {
            fail(player, Component.translatable("message.blackclover.cooldown", spell.displayName(), String.format("%.1f", cd / 20f)));
            return false;
        }
        if (!player.isCreative() && data.mana() < spell.manaCost()) {
            fail(player, Component.translatable("message.blackclover.no_mana", spell.manaCost()));
            return false;
        }
        if (!player.isCreative() && data.storedTime() < spell.storedTimeCost()) {
            fail(player, Component.translatable("message.blackclover.no_stored_time", spell.storedTimeCost()));
            return false;
        }
        return true;
    }

    private static void execute(ServerPlayer player, ManaData data, Spell spell, float charge) {
        SpellContext ctx = new SpellContext(data, charge, data.level());
        if (!spell.cast(player, ctx)) return;
        GrimoireFamiliars.open(player, spell.isUltimate() ? 120 : 40);
        if (!player.isCreative()) {
            data.addMana(-spell.manaCost());
            data.addStoredTime(-spell.storedTimeCost());
        }
        data.startCooldown(spell, player.level().getGameTime(), spell.cooldownTicks());
        if (data.addXp(spell.manaCost())) {
            player.displayClientMessage(Component.translatable("message.blackclover.level_up", data.level())
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        }
    }

    private static void fail(ServerPlayer player, String key) {
        fail(player, Component.translatable(key));
    }

    private static void fail(ServerPlayer player, Component msg) {
        player.displayClientMessage(msg.copy().withStyle(ChatFormatting.RED), true);
    }
}
