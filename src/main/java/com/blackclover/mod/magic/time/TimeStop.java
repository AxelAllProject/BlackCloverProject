package com.blackclover.mod.magic.time;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ClientFrozen;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.FrozenSyncPacket;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Arret du temps (Chrono Stasis) cote serveur.
 * - Creatures : leur tick est annule (IA, mouvement, animations). Les degats s'appliquent normalement,
 *   mais le premier coup encaisse brise la boucle temporelle et libere la cible (voir {@link #shatter}).
 * - Projectiles : immobilises en l'air, leur vitesse est gardee pour etre restituee ou renvoyee (Renvoi accelere).
 * - Joueurs : bloques sur place.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class TimeStop {
    public static final class Frozen {
        public final Entity entity;
        public long until;
        public final Vec3 pos;
        public final Vec3 savedVelocity;
        @Nullable public final UUID by;
        final boolean hadNoGravity;

        Frozen(Entity entity, long until, @Nullable UUID by) {
            this.entity = entity;
            this.until = until;
            this.pos = entity.position();
            this.savedVelocity = entity.getDeltaMovement();
            this.by = by;
            this.hadNoGravity = entity.isNoGravity();
        }
    }

    private static final Map<Entity, Frozen> FROZEN = new HashMap<>();

    private static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> FREEZE_RESISTANT =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("blackclover", "time_freeze_resistant"));

    private TimeStop() {}

    /** Fige une entite pendant `ticks`. Les boss ne sont figes que la moitie du temps. Renvoie la duree reelle. */
    public static int freeze(Entity target, int ticks, @Nullable ServerPlayer by) {
        return freeze(target, ticks, by, by == null ? null : by.getUUID());
    }

    public static int freezeNpcProjectile(Projectile target, int ticks, RpgNpcEntity caster) {
        return freeze(target, ticks, null, caster.getUUID());
    }

    private static int freeze(Entity target, int ticks, @Nullable ServerPlayer by, @Nullable UUID owner) {
        if (target.level().isClientSide || !target.isAlive()) return 0;
        if (target == by) return 0;
        if ((target.getType().is(Tags.EntityTypes.BOSSES) || target.getType().is(FREEZE_RESISTANT))) ticks /= 2;
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return 0;
        // Mana Zone : la boucle temporelle tient plus longtemps
        if (by != null && TimeState.manaZoneActive(by.getUUID(), target.level().getGameTime())) {
            ticks = (int) (ticks * TimeState.MANA_ZONE_FREEZE);
        }
        long until = target.level().getGameTime() + ticks;
        Frozen existing = FROZEN.get(target);
        if (existing != null) {
            existing.until = Math.max(existing.until, until);
        } else {
            if (by != null && target instanceof LivingEntity living) {
                com.blackclover.mod.rpg.RpgProgression.effectiveMagic(by, living);
            }
            FROZEN.put(target, new Frozen(target, until, owner));
            if (target instanceof Projectile) {
                target.setNoGravity(true);
                target.setDeltaMovement(Vec3.ZERO);
            }
        }
        sync(target, (int) (FROZEN.get(target).until - target.level().getGameTime()));
        return ticks;
    }

    public static boolean isFrozen(Entity e) {
        return e.level().isClientSide ? ClientFrozen.isFrozen(e.getId()) : FROZEN.containsKey(e);
    }

    @Nullable
    public static Frozen get(Entity e) { return FROZEN.get(e); }

    /** Libere une entite. restoreVelocity : rend sa vitesse d'origine a un projectile. */
    public static void release(Entity e, boolean restoreVelocity) {
        Frozen f = FROZEN.remove(e);
        if (f == null) return;
        if (e instanceof Projectile) {
            e.setNoGravity(f.hadNoGravity);
            if (restoreVelocity) e.setDeltaMovement(f.savedVelocity);
        }
        sync(e, 0);
    }

    /** Projectiles figes dans un rayon (pour le Renvoi accelere). */
    public static List<Frozen> frozenProjectiles(ServerLevel level, Vec3 center, double radius) {
        List<Frozen> out = new ArrayList<>();
        double r2 = radius * radius;
        for (Frozen f : FROZEN.values()) {
            if (f.entity instanceof Projectile && f.entity.level() == level && f.entity.position().distanceToSqr(center) <= r2) out.add(f);
        }
        return out;
    }

    /** Creatures figees dans un rayon. */
    public static List<Frozen> frozenLiving(ServerLevel level, Vec3 center, double radius) {
        List<Frozen> out = new ArrayList<>();
        double r2 = radius * radius;
        for (Frozen f : FROZEN.values()) {
            if (f.entity instanceof LivingEntity && f.entity.level() == level && f.entity.position().distanceToSqr(center) <= r2) out.add(f);
        }
        return out;
    }

    /** Entites d'une zone, figeables (pour les sorts de zone). */
    public static List<Entity> entitiesIn(ServerLevel level, AABB box) {
        return level.getEntities((Entity) null, box, e -> e.isAlive() && (e instanceof LivingEntity || e instanceof Projectile));
    }

    private static void sync(Entity e, int ticks) {
        BCNetwork.sendNear(e, new FrozenSyncPacket(e.getId(), ticks));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FROZEN.isEmpty()) return;
        Iterator<Map.Entry<Entity, Frozen>> it = FROZEN.entrySet().iterator();
        List<Entity> toRelease = new ArrayList<>();
        while (it.hasNext()) {
            Frozen f = it.next().getValue();
            Entity e = f.entity;
            if (e.isRemoved()) { it.remove(); continue; }
            if (!e.isAlive() || e.level().getGameTime() >= f.until) { toRelease.add(e); continue; }

            if (e instanceof ServerPlayer sp) {
                if (sp.position().distanceToSqr(f.pos) > 0.01) sp.teleportTo(f.pos.x, f.pos.y, f.pos.z);
                sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 10, false, false));
                sp.addEffect(new MobEffectInstance(MobEffects.JUMP, 3, 128, false, false)); // ampli 128 => saut negatif
            } else if (e instanceof Projectile) {
                e.setDeltaMovement(Vec3.ZERO);
                if (e.position().distanceToSqr(f.pos) > 0.0001) e.setPos(f.pos);
            } else if (e.position().distanceToSqr(f.pos) > 0.01) {
                e.setPos(f.pos); // empeche d'etre pousse pendant le gel
            }
            // Particules immobiles autour de l'entite figee
            if (e.level() instanceof ServerLevel sl && e.tickCount % 10 == 0) {
                sl.sendParticles(ModParticles.TIME_SPARK.get(), e.getX(), e.getY(0.5), e.getZ(), 2,
                        e.getBbWidth() * 0.6, e.getBbHeight() * 0.4, e.getBbWidth() * 0.6, 0);
            }
        }
        for (Entity e : toRelease) release(e, true);
    }

    /** Annule le tick des creatures figees (des deux cotes : le client fige aussi les animations). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e instanceof Player) return; // les joueurs sont bloques autrement
        if (!isFrozen(e)) return;
        if (e.isDeadOrDying()) {
            if (!e.level().isClientSide) release(e, false);
            return;
        }
        // Le tick est annule : on fait quand meme baisser l'invulnerabilite pour pouvoir frapper une cible figee
        if (e.invulnerableTime > 0) e.invulnerableTime--;
        if (e.hurtTime > 0) e.hurtTime--;
        event.setCanceled(true);
    }

    /**
     * Frapper une cible figee la libere : le choc brise la boucle temporelle.
     * Les degats s'appliquent normalement (c'est tout l'interet du combo figer puis frapper), mais la
     * cible repart. Priorite LOWEST pour ne casser le gel que si les degats ne sont pas annules avant.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFrozenHurt(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || event.getAmount() <= 0 || !FROZEN.containsKey(e)) return;
        shatter(e);
    }

    /** Brise la sphere de Chrono Stasis : libere l'entite, retire l'effet visuel, eclats et son de verre. */
    public static void shatter(Entity e) {
        if (!FROZEN.containsKey(e)) return;
        release(e, false);
        if (!(e.level() instanceof ServerLevel level)) return;
        for (com.blackclover.mod.entity.TimeEffectEntity fx :
                level.getEntitiesOfClass(com.blackclover.mod.entity.TimeEffectEntity.class, e.getBoundingBox().inflate(6))) {
            if (fx.attachedId() == e.getId() && fx.kind() == com.blackclover.mod.entity.TimeEffectEntity.Kind.STASIS_SPHERE) {
                fx.discard();
            }
        }
        level.sendParticles(ModParticles.TIME_SPARK.get(), e.getX(), e.getY(0.5), e.getZ(), 24,
                e.getBbWidth() * 0.6, e.getBbHeight() * 0.5, e.getBbWidth() * 0.6, 0.15);
        com.blackclover.mod.magic.SpellUtil.sound(level, e.position(), net.minecraft.sounds.SoundEvents.GLASS_BREAK, 0.9f, 1.4f);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        Frozen f = FROZEN.get(event.getTarget());
        if (f != null && event.getEntity() instanceof ServerPlayer sp) {
            BCNetwork.sendTo(sp, new FrozenSyncPacket(f.entity.getId(), (int) (f.until - f.entity.level().getGameTime())));
        }
    }
}
