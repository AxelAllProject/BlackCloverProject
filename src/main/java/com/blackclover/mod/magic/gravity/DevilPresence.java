package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.LuciferoEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.GravityFxPacket;
import com.blackclover.mod.network.GravityFxPacket.Pose;
import com.blackclover.mod.network.GravityFxPacket.Shape;
import com.blackclover.mod.registry.ModSounds;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Presence de Lucifero (docs/gameplay/LUCIFERO.md, sections 3.3 et 5) : pression gravitationnelle permanente autour
 * de lui, corps de demon sans degats de chute, vol du joueur contre du mana et apparition mise en scene. Le boss et
 * le joueur qui porte la magie de gravite y passent de la meme facon ; l'aura visible est composee par les clients.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class DevilPresence {
    /** Periode de la pression, en ticks. */
    static final int PRESSURE_PERIOD = 10;
    /** Duree de l'apparition du boss et de la transformation du joueur. */
    public static final int ENTRANCE_TICKS = 80, TRANSFORM_TICKS = 40;
    /** Rayon de l'onde d'arrivee du boss. */
    static final double ENTRANCE_RADIUS = 24;
    /** Le vol reprend une fois cette part du mana revenue. */
    private static final float FLIGHT_RESUME = .1f;

    /** Marque persistante des joueurs a qui la gravite a donne le vol : on le leur reprend, meme apres reconnexion. */
    private static final String FLIGHT_TAG = "BlackCloverGravityFlight";
    /** Joueurs dont le vol est coupe faute de mana. */
    private static final Set<UUID> GROUNDED = new HashSet<>();
    /** Magie de gravite portee au tick precedent : un passage a vrai est une transformation. */
    private static final Map<ServerPlayer, Boolean> WORE = new WeakHashMap<>();

    private DevilPresence() {}

    /** Ce vivant est-il Lucifero (le boss, ou un joueur qui porte la magie de gravite) ? */
    public static boolean isDevil(LivingEntity entity) {
        return entity instanceof LuciferoEntity
                || entity instanceof ServerPlayer player && SpellUtil.attributeOf(player) == MagicAttributes.GRAVITY;
    }

    // -------------------------------------------------------------------------------------------- pression

    /** Rayon de la pression : il grossit de moitie dans la deuxieme phase du boss. */
    public static double radius(LivingEntity devil) {
        double radius = BCConfig.GRAVITY_AURA_RADIUS.get();
        return devil instanceof LuciferoEntity boss && boss.phase() >= 2 ? radius * 1.5 : radius;
    }

    /**
     * Une impulsion de pression : les etres de grade inferieur sont ralentis selon l'ecart (Lenteur I a III), les
     * projectiles rabattus vers le sol, et les PNJ de grade Junior ou moins renoncent a l'attaquer et reculent.
     */
    public static void press(ServerLevel level, LivingEntity devil) {
        if (!BCConfig.GRAVITY_AURA_PRESSURE.get()) return;
        double radius = radius(devil);
        double power = RpgStats.rank(devil).power();
        AABB area = devil.getBoundingBox().inflate(radius);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != devil && e.isAlive()
                && !e.isSpectator() && !devil.isAlliedTo(e) && e.distanceToSqr(devil) <= radius * radius)) {
            if (living instanceof ServerPlayer player && (player.isCreative() || isDevil(player))) continue;
            double gap = power - RpgStats.rank(living).power();
            if (gap <= 0) continue;
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PRESSURE_PERIOD + 6,
                    Math.min((int) Math.ceil(gap), 3) - 1, false, false, true));
            if (living instanceof RpgNpcEntity npc && !npc.definition().rank().atLeast(RpgRank.INTERMEDIATE)) {
                cower(npc, devil);
            }
        }
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, area,
                p -> p.getOwner() != devil && p.distanceToSqr(devil) <= radius * radius)) {
            projectile.setDeltaMovement(projectile.getDeltaMovement().add(0, -.12, 0));
            projectile.hurtMarked = true;
        }
    }

    /** Un PNJ faible lache Lucifero et recule de quelques blocs. */
    static void cower(RpgNpcEntity npc, LivingEntity devil) {
        if (npc.getTarget() == devil) npc.setTarget(null);
        Vec3 away = npc.position().subtract(devil.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
        Vec3 goal = npc.position().add(away.normalize().scale(8));
        npc.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.3);
    }

    // ------------------------------------------------------------------------------------------ apparition

    /**
     * Apparition : une sphere noire s'ouvre au-dessus de Lucifero, il en descend, puis une onde plaque au sol ce qui
     * l'entoure et un cercle de fissures s'ouvre. La version courte (transformation du joueur) epargne les autres.
     */
    public static void entrance(LivingEntity devil, boolean full) {
        if (!(devil.level() instanceof ServerLevel level)) return;
        int ticks = full ? ENTRANCE_TICKS : TRANSFORM_TICKS;
        Vec3 feet = devil.position();
        BCNetwork.sendNear(devil, GravityFxPacket.pose(devil.getId(), Pose.ENTRANCE, ticks));
        BCNetwork.sendNear(devil, new GravityFxPacket(Shape.ENTRANCE, devil.getId(), feet, feet.add(0, 8, 0),
                full ? (float) ENTRANCE_RADIUS : 6f, ticks));
        SpellUtil.sound(level, feet, ModSounds.GRAVITY_ENTRANCE.get(), full ? 4f : 1.6f, 1f);
    }

    /** Arrivee du boss au sol, a la fin de l'apparition : l'onde de pression et le cercle de fissures. */
    public static void landing(LivingEntity devil) {
        if (!(devil.level() instanceof ServerLevel level)) return;
        Vec3 feet = devil.position();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, devil.getBoundingBox().inflate(ENTRANCE_RADIUS),
                e -> e != devil && e.isAlive() && !e.isSpectator() && e.distanceToSqr(devil) <= ENTRANCE_RADIUS * ENTRANCE_RADIUS)) {
            if (living instanceof ServerPlayer player && player.isCreative()) continue;
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 5, false, false, true));
            living.setDeltaMovement(living.getDeltaMovement().multiply(.2, 0, .2).add(0, -1.2, 0));
            living.hurtMarked = true;
        }
        Destruction.crater(level, devil, BlockPos.containing(feet.x, feet.y - .5, feet.z),
                7 * BCConfig.DESTRUCTION_SCALE.get(), 1.5, GravityCombat.resistance());
        BCNetwork.sendNear(devil, new GravityFxPacket(Shape.PRESSURE, devil.getId(), feet, feet,
                (float) ENTRANCE_RADIUS, 40));
        SpellUtil.sound(level, feet, ModSounds.GRAVITY_DESCEND.get(), 3f, 1f);
        SpellUtil.screenFx(level, feet, ENTRANCE_RADIUS * 3, 1.6f, 24, .1f, 4, GravityMagic.COLOR);
    }

    // ---------------------------------------------------------------------------------------- joueur

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        boolean devil = isDevil(player);
        Boolean before = WORE.put(player, devil);
        if (!devil) {
            if (Boolean.TRUE.equals(before) || player.getPersistentData().getBoolean(FLIGHT_TAG)) release(player);
            return;
        }
        if (Boolean.FALSE.equals(before)) entrance(player, false);
        player.fallDistance = 0;
        if (player.tickCount % PRESSURE_PERIOD == 0) press(player.serverLevel(), player);
        fly(player);
    }

    /**
     * Vol : la gravite donne le vol du mode creatif (double saut), et chaque tick en l'air coute du mana. A sec, le
     * joueur retombe en planant (pas de degats de chute) et ne revole qu'une fois un dixieme du mana revenu.
     */
    private static void fly(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return;
        var data = ManaCapability.get(player).orElse(null);
        if (data == null) return;
        var abilities = player.getAbilities();
        boolean grounded = GROUNDED.contains(player.getUUID());
        if (grounded && data.mana() >= data.maxMana() * FLIGHT_RESUME) GROUNDED.remove(player.getUUID());
        boolean allowed = !GROUNDED.contains(player.getUUID());
        if (abilities.flying) {
            float cost = BCConfig.GRAVITY_FLIGHT_MANA.get().floatValue() / 20f;
            if (data.mana() < cost) {
                GROUNDED.add(player.getUUID());
                allowed = false;
            } else {
                data.addMana(-cost);
            }
        }
        player.getPersistentData().putBoolean(FLIGHT_TAG, true);
        if (abilities.mayfly != allowed || !allowed && abilities.flying) {
            abilities.mayfly = allowed;
            if (!allowed) abilities.flying = false;
            player.onUpdateAbilities();
        }
    }

    /** La magie quitte le joueur : le vol qu'elle donnait lui est repris. */
    public static void release(ServerPlayer player) {
        GROUNDED.remove(player.getUUID());
        if (!player.getPersistentData().getBoolean(FLIGHT_TAG)) return;
        player.getPersistentData().remove(FLIGHT_TAG);
        if (player.isCreative() || player.isSpectator()) return;
        var abilities = player.getAbilities();
        abilities.mayfly = false;
        abilities.flying = false;
        player.onUpdateAbilities();
    }

    /** Corps de demon : jamais de degats de chute. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (isDevil(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GROUNDED.remove(player.getUUID());
            WORE.remove(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WORE.remove(player);
    }
}
