package com.blackclover.mod.magic;

import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.named.ManaSealEffect;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.TimeStop;
import net.minecraft.world.entity.LivingEntity;

/** Logique serveur du lancement des sorts : verifications, charge, consommation, recharge, experience. */
public final class SpellCaster {
    private SpellCaster() {}

    /** Touche de lancement enfoncee. */
    public static void onCastPressed(ServerPlayer player) {
        if (blocked(player)) return;
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        Spell spell = data.selectedSpell();
        if (spell == null) {
            fail(player, "message.blackclover.no_attribute");
            return;
        }
        if (ManaSealEffect.sealed(player)) {
            fail(player, "message.blackclover.mana_sealed");
            return;
        }
        if (!GrimoireItem.hasOwnGrimoire(player, data.attributeId())) {
            fail(player, "message.blackclover.no_grimoire");
            return;
        }
        if (!checkResources(player, data, spell)) return;

        if (spell.holdable() && player.isShiftKeyDown()) {
            if (spell.holdStart(player, new SpellContext(data, 0f, data.level()))) {
                pay(player, data, spell);
                GrimoireFamiliars.open(player, 40);
                data.startBarrage(data.selected(), player.level().getGameTime());
            }
            return;
        }
        if (spell.chargeable()) {
            if (data.isCharging()) return;
            data.startCharge(player.level().getGameTime(), data.selected());
            spell.startCharge(player);
        } else {
            long now = player.level().getGameTime();
            execute(player, data, spell, 0f);
            // Un sort qui se relance reste maintenu tant que la touche est enfoncee.
            if (spell.holdRepeatTicks() > 0 && data.cooldownRemaining(spell, now) > 0) data.startHold(now, data.selected());
        }
    }

    /** Touche de lancement relachee : declenche un sort chargeable. */
    public static void onCastReleased(ServerPlayer player) {
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        data.cancelHold();
        // Une rafale tenue (sort accroupi) s'arrete ici, quel que soit le sort selectionne maintenant.
        endBarrage(player, data);
        if (!data.isCharging()) return;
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
        if (ManaSealEffect.sealed(player)) {
            fail(player, "message.blackclover.mana_sealed");
            return;
        }
        if (!checkResources(player, data, spell)) return;
        execute(player, data, spell, charge);
    }

    /** Appele chaque tick serveur pour les effets de charge. */
    public static void tickCharge(ServerPlayer player, ManaData data) {
        tickHold(player, data);
        tickBarrage(player, data);
        if (!data.isCharging()) return;
        Spell spell = data.selectedSpell();
        if (spell == null) { data.cancelCharge(); return; }
        spell.chargeTick(player, new SpellContext(data, chargeRatio(player, data, spell), data.level()));
        GrimoireFamiliars.open(player, 10);
        // Pose de charge entretenue : elle retombe d'elle-meme des que la charge s'arrete, quelle qu'en soit la cause.
        if (CastGesture.of(spell) != null && (player.level().getGameTime() - data.chargeStart()) % 4 == 0) {
            CombatEngine.gesture(player, CastGesture.CHARGE);
        }
    }

    /**
     * Entretien d'une rafale tenue. Chaque palier coute le prix du sort : tenir cinq secondes les Epees coute
     * cinq fois le lancement, et la reserve de mana est la vraie limite. La rafale s'arrete aussi des que le
     * lanceur se releve, change de sort ou meurt.
     */
    private static void tickBarrage(ServerPlayer player, ManaData data) {
        int index = data.barrageSpell();
        if (index < 0) return;
        Spell spell = data.spellAt(index);
        if (spell == null || data.selected() != index || !player.isAlive() || !player.isShiftKeyDown() || ManaSealEffect.sealed(player)
                || !spell.holdActive(player)) {
            endBarrage(player, data);
            return;
        }
        int interval = spell.holdUpkeepTicks();
        if (interval <= 0) return;
        long now = player.level().getGameTime();
        if (now - data.barragePaid() < interval) return;
        if (!player.isCreative() && data.mana() < spell.manaCost()) {
            fail(player, Component.translatable("message.blackclover.no_mana", spell.manaCost()));
            endBarrage(player, data);
            return;
        }
        data.payBarrage(now);
        if (!player.isCreative()) {
            data.addMana(-spell.manaCost());
            RpgProgression.manaSpent(player, data, spell.manaCost());
        }
    }

    /**
     * Fin d'une rafale tenue : le sort est prevenu et sa recharge ne part qu'ici. Tenir la rafale n'avance
     * donc pas la suivante, et relacher pour reappuyer ne contourne plus la recharge.
     */
    private static void endBarrage(ServerPlayer player, ManaData data) {
        int index = data.barrageSpell();
        if (index < 0) return;
        data.cancelBarrage();
        Spell spell = data.spellAt(index);
        if (spell == null) return;
        spell.holdEnd(player);
        data.startCooldown(spell, player.level().getGameTime(), spell.cooldownTicks());
    }

    /** Relance le sort maintenu a chaque fin de recharge, jusqu'a la duree maximale ou la relache de la touche. */
    private static void tickHold(ServerPlayer player, ManaData data) {
        if (!data.isHolding()) return;
        Spell spell = data.selectedSpell();
        long now = player.level().getGameTime();
        if (spell == null || data.selected() != data.holdSpell() || !player.isAlive()
                || now - data.holdStart() >= spell.holdRepeatTicks() || ManaSealEffect.sealed(player)) {
            data.cancelHold();
            return;
        }
        if (blocked(player) || data.cooldownRemaining(spell, now) > 0) return;
        if (!GrimoireItem.hasOwnGrimoire(player, data.attributeId())
                || (!player.isCreative() && data.mana() < spell.manaCost())) {
            data.cancelHold();
            return;
        }
        execute(player, data, spell, 0f);
    }

    /** Un lanceur engage dans une attaque ne peut pas lancer de sort. */
    private static boolean blocked(ServerPlayer player) {
        return com.blackclover.mod.magic.light.LightCombat.committed(player)
                || com.blackclover.mod.magic.dark.DarkCombat.committed(player)
                || com.blackclover.mod.magic.shadow.ShadowCombat.busy(player)
                || com.blackclover.mod.magic.gravity.DevilPresence.pinned(player);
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
        // En garde d'esquive, on ne lance rien : relacher C rend la main (GUIDE_04, section 3.1).
        if (com.blackclover.mod.combat.CombatEngine.isGuardHeld(player)) return;
        SpellContext ctx = new SpellContext(data, charge, data.level());
        if (!spell.cast(player, ctx)) return;
        CombatEngine.gesture(player, CastGesture.of(spell));
        GrimoireFamiliars.open(player, spell.isUltimate() ? 120 : 40);
        pay(player, data, spell);
    }

    /** Mana, temps stocke, experience de mana et recharge d'un sort qui vient de partir. */
    private static void pay(ServerPlayer player, ManaData data, Spell spell) {
        if (!player.isCreative()) {
            data.addMana(-spell.manaCost());
            RpgProgression.manaSpent(player, data, spell.manaCost());
            data.addStoredTime(-spell.storedTimeCost());
        }
        data.startCooldown(spell, player.level().getGameTime(), spell.cooldownTicks());
    }

    public static boolean castNpc(RpgNpcEntity npc, LivingEntity target, String spellId) {
        if (npc.level().isClientSide || npc.level() != target.level() || !npc.isAlive() || npc.isCommittedToSpell() || TimeStop.isFrozen(npc)
                || com.blackclover.mod.magic.gravity.DevilPresence.pinned(npc) || ManaSealEffect.sealed(npc)
                || com.blackclover.mod.magic.shadow.ShadowCombat.busy(npc)
                || !target.isAlive() || !npc.mayFight(target) || !npc.knowsSpell(spellId)) return false;
        MagicAttribute magic = npc.magic();
        if (magic == null) return false;
        Spell spell = magic.spells().stream().filter(candidate -> candidate.id().equals(spellId)).findFirst().orElse(null);
        if (spell == null || !npc.canPay(spell) || com.blackclover.mod.combat.CombatEngine.isGuardHeld(npc)
                || !spell.castNpc(npc, target)) return false;
        npc.finishSpell(spell);
        npc.onSpellCast(spell);
        return true;
    }

    private static void fail(ServerPlayer player, String key) {
        fail(player, Component.translatable(key));
    }

    private static void fail(ServerPlayer player, Component msg) {
        player.displayClientMessage(msg.copy().withStyle(ChatFormatting.RED), true);
    }
}
