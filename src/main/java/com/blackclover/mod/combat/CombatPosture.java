package com.blackclover.mod.combat;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.PosturePacket;
import com.blackclover.mod.rpg.RpgRank;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Posture (equilibre), en plus des PV : elle se remplit quand on encaisse, quand une garde ordinaire bloque, et
 * chez l'attaquant quand son coup est pare parfaitement. Pleine, elle provoque un brise-garde : quelques
 * secondes sans attaque, garde ni dash, et des degats amplifies. On gagne un echange en brisant l'adversaire,
 * pas en le grignotant (GUIDE_02, section 6.2).
 *
 * <p>Joueurs, PNJ du RPG et boss en ont une ; pas les monstres vanilla. Etat transitoire cote serveur, comme le
 * Tempo : rien n'est serialise, et tout revient a zero a la mort, a la deconnexion et au changement de
 * dimension.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class CombatPosture {
    private static final Map<LivingEntity, Gauge> GAUGES = new WeakHashMap<>();
    /** Ecart de remplissage au-dela duquel le client est previent. */
    private static final float SYNC_STEP = .02f;

    private CombatPosture() {}

    /** Les entites qui ont une posture : joueurs et PNJ du RPG, boss compris. */
    public static boolean applies(LivingEntity entity) {
        return BCConfig.POSTURE_ENABLED.get() && (entity instanceof Player || entity instanceof RpgNpcEntity);
    }

    /** Posture maximale, selon le grade du joueur ou du PNJ. */
    public static double max(LivingEntity entity) {
        RpgRank rank = RpgRank.CIVIL;
        if (entity instanceof RpgNpcEntity npc) rank = npc.definition().rank();
        else if (entity instanceof ServerPlayer player) {
            rank = ManaCapability.get(player).map(data -> data.rpg().rank()).orElse(RpgRank.CIVIL);
        }
        List<? extends Double> table = BCConfig.POSTURE_BY_RANK.get();
        int index = Math.min(rank.ordinal(), table.size() - 1);
        return Math.max(10, table.isEmpty() ? 100 : table.get(index));
    }

    public static double value(LivingEntity entity) {
        Gauge gauge = GAUGES.get(entity);
        return gauge == null ? 0 : gauge.value;
    }

    public static double ratio(LivingEntity entity) {
        Gauge gauge = GAUGES.get(entity);
        return gauge == null ? 0 : Mth.clamp(gauge.value / max(entity), 0, 1);
    }

    public static boolean isBroken(LivingEntity entity) {
        Gauge gauge = GAUGES.get(entity);
        return gauge != null && entity.level().getGameTime() < gauge.brokenUntil;
    }

    /**
     * Ajoute de la posture. Renvoie vrai si cet ajout brise la garde : le coup qui l'a cause est alors decisif.
     * Une entite brisee n'accumule plus ; un lanceur engage dans un ultime se remplit sans jamais se briser ; une
     * entite figee par le temps ne bouge pas.
     */
    public static boolean add(LivingEntity target, double amount) {
        if (amount <= 0 || !applies(target) || target.level().isClientSide || !target.isAlive()) return false;
        if (TimeStop.isFrozen(target) || isBroken(target)) return false;
        Gauge gauge = GAUGES.computeIfAbsent(target, ignored -> new Gauge());
        long now = target.level().getGameTime();
        double max = max(target);
        gauge.value = Math.min(max, gauge.value + amount);
        gauge.lastHit = now;
        boolean broken = gauge.value >= max && !LightCombat.committed(target);
        if (broken) {
            gauge.value = 0;
            gauge.brokenUntil = now + BCConfig.POSTURE_BREAK_TICKS.get();
            CombatEngine.guardBreak(target, BCConfig.POSTURE_BREAK_TICKS.get());
            if (target.level() instanceof ServerLevel level) {
                SpellUtil.sound(level, target.position(), SoundEvents.SHIELD_BREAK, 1.1f, .7f);
                SpellUtil.sound(level, target.position(), SoundEvents.ANVIL_LAND, .55f, 1.6f);
            }
        }
        sync(target, gauge, true);
        return broken;
    }

    /**
     * Degats reçus hors du moteur de melee : sorts, monstres vanilla, autres mods. La mêlee du moteur ajoute sa
     * propre posture, celle de la technique. Une cible brisee encaisse des degats amplifies, de toutes sources.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || !applies(target)) return;
        if (event.getAmount() > 0 && event.getSource().getEntity() != null) CombatEngine.breakStreak(target);
        if (isBroken(target)) event.setAmount(event.getAmount() * BCConfig.POSTURE_BROKEN_DAMAGE.get().floatValue());
        DamageSource source = event.getSource();
        if (CombatEngine.inEngineHit(target) || !(source.getEntity() instanceof LivingEntity)) return;
        double factor;
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) factor = BCConfig.POSTURE_SPELL.get();
        else if (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.PLAYER_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypeTags.IS_PROJECTILE)) {
            factor = BCConfig.POSTURE_PHYSICAL.get();
        } else return;
        double amount = event.getAmount() * factor;
        if (CombatEngine.guardingAgainst(target, source.getSourcePosition())) amount *= BCConfig.POSTURE_GUARD.get();
        add(target, amount);
    }

    /** Recuperation : apres un delai sans rien encaisser, la posture redescend, moins vite quand les PV sont bas. */
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (GAUGES.isEmpty()) return;
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        Gauge gauge = GAUGES.get(entity);
        if (gauge == null) return;
        long now = entity.level().getGameTime();
        if (gauge.brokenUntil > 0 && now >= gauge.brokenUntil) {
            gauge.brokenUntil = 0;
            sync(entity, gauge, true);
        }
        if (gauge.value <= 0 || isBroken(entity) || TimeStop.isFrozen(entity)
                || now - gauge.lastHit < BCConfig.POSTURE_DELAY.get()) return;
        double health = entity.getMaxHealth() <= 0 ? 1 : entity.getHealth() / entity.getMaxHealth();
        double rate = BCConfig.POSTURE_RECOVERY.get() * max(entity) / 100 * (.35 + .65 * health);
        gauge.value = Math.max(0, gauge.value - rate);
        sync(entity, gauge, false);
    }

    public static void clear(LivingEntity entity) {
        Gauge gauge = GAUGES.remove(entity);
        if (gauge != null && (gauge.value > 0 || gauge.brokenUntil > 0)) {
            gauge.value = 0;
            gauge.brokenUntil = 0;
            send(entity, 0, false);
        }
    }

    private static void sync(LivingEntity entity, Gauge gauge, boolean force) {
        float ratio = (float) Mth.clamp(gauge.value / max(entity), 0, 1);
        boolean broken = isBroken(entity);
        if (!force && Math.abs(ratio - gauge.sent) < SYNC_STEP && broken == gauge.sentBroken && ratio > 0) return;
        gauge.sent = ratio;
        gauge.sentBroken = broken;
        send(entity, ratio, broken);
    }

    private static void send(LivingEntity entity, float ratio, boolean broken) {
        PosturePacket packet = new PosturePacket(entity.getId(), ratio, broken, CombatEngine.parryStreak(entity));
        if (entity instanceof ServerPlayer player) {
            if (player.connection == null) return;
            BCNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
        } else {
            BCNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
        }
    }

    /** Previent les clients d'un changement de serie de parades, sans toucher a la jauge. */
    static void syncStreak(LivingEntity entity) {
        if (!applies(entity)) return;
        Gauge gauge = GAUGES.computeIfAbsent(entity, ignored -> new Gauge());
        sync(entity, gauge, true);
    }

    private static final class Gauge {
        private double value;
        private long lastHit;
        private long brokenUntil;
        private float sent = -1;
        private boolean sentBroken;
    }
}
