package com.blackclover.mod.combat;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.TempoPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Jauge de Tempo : un palier par contact confirme et par parade parfaite, remise a zero apres
 * {@code tempoDecayTicks} sans contact. Chaque palier raccourcit les coups, allonge le dash et reduit
 * sa recharge jusqu'a un plancher.
 *
 * <p>Etat de combat transitoire, cote serveur uniquement, dans une table a cles faibles comme les
 * combos et les recharges d'action. Rien n'est serialise : une jauge qui se vide en deux secondes n'a
 * pas de sens hors connexion, ce qui rend le Tempo independant de la decision encore ouverte sur la
 * persistance des recharges. Elle revient a zero a la mort, a la deconnexion, au changement de
 * dimension et au changement de style ou de personnage.</p>
 */
public final class CombatTempo {
    private static final Map<LivingEntity, Gauge> GAUGES = new WeakHashMap<>();

    private CombatTempo() {}

    /** Palier courant, decroissance comprise. Lecture pure : la remise a zero est faite par {@link #tick}. */
    public static int tier(LivingEntity entity) {
        Gauge gauge = GAUGES.get(entity);
        if (gauge == null) return 0;
        if (surging(entity, gauge)) return Math.max(gauge.tier, BCConfig.TEMPO_TIERS.get());
        if (gauge.tier <= 0) return 0;
        return expired(entity, gauge) ? 0 : gauge.tier;
    }

    /**
     * Elan : Tempo maximal pendant {@code ticks}, sans decroissance. Commun a tous les personnages ; l'Acceleration
     * temporelle de Julius s'en sert. Les contacts pendant l'elan gardent la jauge pleine a sa fin.
     */
    public static void surge(LivingEntity entity, int ticks) {
        int max = BCConfig.TEMPO_TIERS.get();
        if (max <= 0 || ticks <= 0) return;
        Gauge gauge = GAUGES.computeIfAbsent(entity, ignored -> new Gauge());
        int before = tier(entity);
        long now = entity.level().getGameTime();
        gauge.surgeUntil = Math.max(gauge.surgeUntil, now + ticks);
        gauge.last = now;
        sync(entity, max, before);
    }

    /** Un elan est-il en cours ? */
    public static boolean surging(LivingEntity entity) {
        Gauge gauge = GAUGES.get(entity);
        return gauge != null && surging(entity, gauge);
    }

    private static boolean surging(LivingEntity entity, Gauge gauge) {
        return entity.level().getGameTime() < gauge.surgeUntil;
    }

    /** Un palier de plus. Appele a chaque contact confirme et a chaque parade parfaite. */
    public static void gain(LivingEntity entity) {
        int max = BCConfig.TEMPO_TIERS.get();
        if (max <= 0) return;
        Gauge gauge = GAUGES.computeIfAbsent(entity, ignored -> new Gauge());
        int before = tier(entity);
        gauge.tier = Math.min(max, before + 1);
        gauge.last = entity.level().getGameTime();
        sync(entity, gauge.tier, before);
    }

    /** Applique la remise a zero et previent le client du changement de palier. */
    static void tick(LivingEntity entity) {
        Gauge gauge = GAUGES.get(entity);
        if (gauge == null) return;
        if (gauge.surgeUntil != 0 && !surging(entity, gauge)) {
            // Fin de l'elan : la jauge redescend a son palier gagne, et la decroissance repart de maintenant.
            gauge.surgeUntil = 0;
            gauge.last = entity.level().getGameTime();
            sync(entity, gauge.tier, BCConfig.TEMPO_TIERS.get());
        }
        if (gauge.tier <= 0 || !expired(entity, gauge)) return;
        int before = gauge.tier;
        gauge.tier = 0;
        sync(entity, 0, before);
    }

    public static void clear(LivingEntity entity) {
        Gauge gauge = GAUGES.remove(entity);
        if (gauge != null) sync(entity, 0, gauge.tier);
    }

    /** Multiplicateur de cadence des coups, applique en plus de {@code [combat] speed}. */
    public static double speed(LivingEntity entity) {
        return 1 + tier(entity) * BCConfig.TEMPO_SPEED.get();
    }

    public static double dashDistance(LivingEntity entity) {
        return 1 + tier(entity) * BCConfig.TEMPO_DASH_DISTANCE.get();
    }

    /** Recharge de dash reduite par palier, jamais sous le plancher ni au-dessus de la valeur de base. */
    public static int dashCooldown(LivingEntity entity, int base) {
        int floor = Math.min(base, BCConfig.TEMPO_DASH_FLOOR.get());
        return Math.max(floor, base - tier(entity) * BCConfig.TEMPO_DASH_COOLDOWN.get());
    }

    public static double trail(LivingEntity entity) {
        return 1 + tier(entity) * BCConfig.TEMPO_TRAIL.get();
    }

    private static boolean expired(LivingEntity entity, Gauge gauge) {
        return entity.level().getGameTime() - gauge.last > BCConfig.TEMPO_DECAY.get();
    }

    private static void sync(LivingEntity entity, int tier, int before) {
        if (tier != before && entity instanceof ServerPlayer player) {
            BCNetwork.sendTo(player, new TempoPacket(tier));
        }
    }

    private static final class Gauge {
        private int tier;
        private long last;
        private long surgeUntil;
    }
}
