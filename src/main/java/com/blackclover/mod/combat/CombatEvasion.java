package com.blackclover.mod.combat;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundDash;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.EvasionPacket;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Esquive par teleportation, commune aux joueurs et aux PNJ (GUIDE_03, GUIDE_04 section 3). Elle ne part que de
 * la garde d'esquive (C maintenu) : chaque coup, de melee ou de sort, est tire a part ; le grade donne la chance,
 * l'ecart de grade et l'Agilite la modulent, et une reserve en degats, pleine en vingt secondes, empeche
 * d'esquiver sans fin. Un tirage rate laisse la garde bloquer le coup.
 *
 * <p>Etat transitoire cote serveur, comme la posture : rien n'est serialise.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class CombatEvasion {
    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    /**
     * Tests seulement : ces entites reussissent tous leurs tirages d'esquive. Contrairement a la config, ce reglage
     * ne touche pas les tests qui tournent en meme temps.
     */
    public static final java.util.Set<LivingEntity> ALWAYS_EVADES =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());
    /** Apres une esquive, meme delai que l'invulnerabilite vanilla d'un coup reçu. */
    private static final int GRACE = 10;
    /** Ecart entre deux vacillements dessines : sous une pluie, le corps reparait entre deux. */
    private static final int FLICKER_INTERVAL = 4;
    private static int blocked;
    /** Pour les GameTests : impose l'issue des tirages d'esquive et de parade ({@code null} : hasard). */
    public static Boolean forcedRoll;

    private CombatEvasion() {}

    public static boolean applies(LivingEntity entity) {
        return BCConfig.EVASION_ENABLED.get() && (entity instanceof Player || entity instanceof RpgNpcEntity);
    }

    /**
     * Chance, de 0 a 1, que {@code defender} esquive un coup de {@code attacker}. Sans attaquant connu (fleche
     * d'un monstre), pas d'ecart de grade.
     */
    public static double chance(LivingEntity defender, LivingEntity attacker) {
        double rank = rank(defender).power();
        int cap = BCConfig.EVASION_GAP_MAX.get();
        double gap = attacker == null ? 0 : Mth.clamp(rank - rank(attacker).power(), -cap, cap);
        double agility = Math.min(BCConfig.EVASION_AGILITY_CHANCE_MAX.get(),
                agility(defender) * BCConfig.EVASION_AGILITY_CHANCE.get());
        double percent = byRank(BCConfig.EVASION_CHANCE_BY_RANK.get(), rank)
                + gap * BCConfig.EVASION_GAP_POINTS.get() + agility;
        return Mth.clamp(percent, 0, BCConfig.EVASION_CHANCE_MAX.get()) / 100;
    }

    /** Degats esquivables quand la reserve est pleine. */
    public static double maxReserve(LivingEntity entity) {
        double agility = Math.min(BCConfig.EVASION_AGILITY_RESERVE_MAX.get(),
                agility(entity) * BCConfig.EVASION_AGILITY_RESERVE.get());
        return byRank(BCConfig.EVASION_RESERVE_BY_RANK.get(), rank(entity).power()) * (1 + agility / 100);
    }

    public static double reserve(LivingEntity entity) {
        double max = maxReserve(entity);
        State state = STATES.get(entity);
        if (state == null) return max;
        long elapsed = Math.max(0, entity.level().getGameTime() - state.at);
        return max * Mth.clamp(state.ratio + (double) elapsed / BCConfig.EVASION_RECHARGE.get(), 0, 1);
    }

    /** Vide la reserve : plus aucune esquive avant qu'elle ne remonte. */
    public static void exhaust(LivingEntity entity) {
        State state = STATES.computeIfAbsent(entity, unused -> new State());
        state.ratio = 0;
        state.at = entity.level().getGameTime();
    }

    /** Cout d'une esquive : les degats evites, plus chers face a un adversaire plus grade. */
    public static double cost(LivingEntity defender, LivingEntity attacker, double damage) {
        if (attacker == null) return Math.max(1, damage);
        int cap = BCConfig.EVASION_GAP_MAX.get();
        double above = Mth.clamp(rank(attacker).power() - rank(defender).power(), -cap, cap);
        double factor = above > 0 ? 1 + above * BCConfig.EVASION_COST_ABOVE.get()
                : Math.max(.7, 1 + above * BCConfig.EVASION_COST_BELOW.get());
        return Math.max(1, damage * factor);
    }

    /** Un mal deja contracte (vieillissement) ne s'esquive plus : il ne vient d'aucune direction. */
    public static void unavoidable(Runnable hit) {
        blocked++;
        try {
            hit.run();
        } finally {
            blocked--;
        }
    }

    /**
     * Un coup inesquivable est-il en cours ? La parade, le pas de cote du Ki et Grigora le laissent passer aussi :
     * la Taillade dimensionnelle de Yami tranche la dimension ou se trouve sa cible.
     */
    public static boolean isUnavoidable() { return blocked > 0; }

    /** Le dernier coup reçu ce tick a-t-il ete esquive ? Lu une seule fois, par les competences plafonnees. */
    public static boolean consumeEvaded(LivingEntity entity) {
        State state = STATES.get(entity);
        if (state == null || !state.fresh) return false;
        state.fresh = false;
        return true;
    }

    /**
     * Chance de parade parfaite : celle de l'esquive, plus {@code parryChanceBonus} points pour le bon timing,
     * sous le meme plafond. Un civil, sans reserve, ne pare jamais ; un Empereur-Mage presque toujours.
     */
    public static double parryChance(LivingEntity defender, LivingEntity attacker) {
        double percent = chance(defender, attacker) * 100 + BCConfig.PARRY_CHANCE_BONUS.get();
        return Mth.clamp(percent, 0, BCConfig.EVASION_CHANCE_MAX.get()) / 100;
    }

    /**
     * Tirage d'une parade parfaite dont le timing est bon. Reussie, elle coute la reserve comme une esquive.
     * Ratee, le coup n'est pas retire a l'esquive dans le meme tick : la garde le bloque.
     */
    public static boolean tryParry(LivingEntity defender, LivingEntity attacker, float amount) {
        if (!BCConfig.EVASION_ENABLED.get() || !applies(defender)) return true;
        long now = defender.level().getGameTime();
        State state = STATES.computeIfAbsent(defender, unused -> new State());
        state.rolledAt = now;
        state.rolledFrom = attacker == null ? -1 : attacker.getId();
        double cost = cost(defender, attacker, amount);
        double reserve = reserve(defender);
        if (reserve < cost || !roll(defender, parryChance(defender, attacker))) return false;
        state.ratio = (reserve - cost) / maxReserve(defender);
        state.at = now;
        BCNetwork.sendNear(defender, new EvasionPacket(defender.getId(), (float) state.ratio,
                BCConfig.EVASION_RECHARGE.get()));
        return true;
    }

    private static boolean roll(LivingEntity defender, double chance) {
        if (ALWAYS_EVADES.contains(defender)) return true;
        return forcedRoll != null ? forcedRoll : defender.getRandom().nextDouble() < chance;
    }

    /** Apres la parade (HIGHEST) et les annulations des magies : seul un coup qui toucherait est tire. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(LivingAttackEvent event) {
        LivingEntity defender = event.getEntity();
        DamageSource source = event.getSource();
        if (blocked > 0 || defender.level().isClientSide || event.getAmount() <= 0 || !applies(defender)
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == defender
                || !evadable(source, attacker) || !CombatEngine.isGuardHeld(defender) || !able(defender, source)) return;
        long now = defender.level().getGameTime();
        State state = STATES.get(defender);
        // Une parade ratee a deja tire ce coup : la garde le bloque, sans second tirage.
        if (state != null && state.rolledAt == now && state.rolledFrom == attacker.getId()) return;
        boolean ultimate = LightCombat.ultimate(attacker);
        // Un coup deja evite ne revient pas au tick suivant : un rayon continu ne retire pas la chance dix fois.
        if (!ultimate && state != null && state.graceFrom == attacker.getId() && now < state.graceUntil
                && event.getAmount() <= state.graceDamage) {
            event.setCanceled(true);
            return;
        }
        double cost = cost(defender, attacker, event.getAmount());
        double reserve = reserve(defender);
        if (reserve < cost || !roll(defender, chance(defender, attacker))) return;

        event.setCanceled(true);
        if (state == null) STATES.put(defender, state = new State());
        double max = maxReserve(defender);
        state.ratio = (reserve - cost) / max;
        state.at = now;
        state.fresh = true;
        state.graceFrom = attacker.getId();
        state.graceUntil = now + GRACE;
        state.graceDamage = event.getAmount();
        move(defender, attacker, state, now);
        // Prescience (Julius) : l'esquive se lit comme une parade, le coup suivant sur l'attaquant est une riposte.
        if (defender instanceof RpgNpcEntity npc && npc.definition().counterOnEvade()) {
            CombatEngine.openCounter(defender, attacker, EVADE_COUNTER_TICKS);
        }
        BCNetwork.sendNear(defender, new EvasionPacket(defender.getId(), (float) state.ratio,
                BCConfig.EVASION_RECHARGE.get()));
    }

    /** Fenetre de riposte apres une esquive : le temps de revenir au contact depuis le saut. */
    private static final int EVADE_COUNTER_TICKS = 30;

    /** Saut d'esquive quand il est pret et qu'une place est libre, sinon simple vacillement. */
    private static void move(LivingEntity defender, LivingEntity attacker, State state, long now) {
        boolean free = !(defender instanceof ServerPlayer player && GroundDash.isDashing(player))
                && (!CombatEngine.hasActiveStrike(defender) || CombatEngine.isGuardHeld(defender))
                && !LightCombat.committed(defender);
        if (free && now >= state.jumpReady && FlashStep.dodge(defender, attacker)) {
            state.jumpReady = now + BCConfig.EVASION_JUMP_INTERVAL.get();
            state.flickerReady = now + FLICKER_INTERVAL;
        } else if (now >= state.flickerReady) {
            state.flickerReady = now + FLICKER_INTERVAL;
            FlashStep.flicker(defender);
        }
    }

    /** Coups et sorts d'un joueur ou d'un PNJ ; ni potion ni nuage, qui ne viennent d'aucun geste. */
    private static boolean evadable(DamageSource source, LivingEntity attacker) {
        return (attacker instanceof Player || attacker instanceof RpgNpcEntity)
                && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK))
                && !(source.getDirectEntity() instanceof ThrownPotion)
                && !(source.getDirectEntity() instanceof AreaEffectCloud);
    }

    private static boolean able(LivingEntity defender, DamageSource source) {
        return defender.level() instanceof ServerLevel && defender.isAlive() && !defender.isInvulnerableTo(source)
                && !(defender instanceof Player player && (player.getAbilities().invulnerable || player.isSpectator()))
                // Pendant l'invulnerabilite d'un coup reçu, le moteur ignore deja ce coup.
                && defender.invulnerableTime <= GRACE && !defender.isSleeping()
                && !CombatPosture.isBroken(defender) && !CombatEngine.isStunned(defender)
                && !TimeStop.isFrozen(defender);
    }

    private static RpgRank rank(LivingEntity entity) {
        return RpgStats.rank(entity);
    }

    /** Points d'Agilite hors bonus de grade : le grade est deja compte par la table. */
    private static double agility(LivingEntity entity) {
        return Math.max(0, RpgStats.personalPoints(entity, RpgStat.AGILITY));
    }

    private static double byRank(List<? extends Double> table, double power) {
        return RpgRank.byPower(table, power, 0);
    }

    public static void clear(LivingEntity entity) {
        if (STATES.remove(entity) != null && entity.level() instanceof ServerLevel) {
            BCNetwork.sendNear(entity, new EvasionPacket(entity.getId(), 1, 1));
        }
    }

    private static final class State {
        private double ratio = 1;
        private long at;
        private boolean fresh;
        private int graceFrom = -1;
        private long graceUntil;
        private float graceDamage;
        private long jumpReady;
        private long flickerReady;
        /** Tick et auteur du dernier tirage de parade : un coup ne se tire qu'une fois. */
        private long rolledAt = -1;
        private int rolledFrom = -1;
    }
}
