package com.blackclover.mod.magic.time;

import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCConfig.Attack;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Gameplay offensif commun au joueur et au boss. Les effets synchronises sont uniquement visuels. */
public final class TimeOffense {
    private static final int MAX_SHOTS_PER_LEVEL = 96;
    private static final int FLIGHT_TICKS = 34;
    /** Recul d'une orbe devant le point vise, dans la Zone de mana : un a deux ticks de vol, le temps de la voir. */
    private static final double ZONE_STANDOFF = 6;
    private static final Map<ServerLevel, Combat> BY_LEVEL = new HashMap<>();

    private record Impact(Attack attack, double radius, float damage, double knockback) {}

    private record Shot(UUID caster, @Nullable UUID target, Vec3 direction, InteractionHand hand,
                        @Nullable Vec3 destination, long launchAt,
                        Impact impact, @Nullable Vec3 aimed, float spread) {}
    private static final class Flight {
        final Shot shot;
        final UUID effect;
        Vec3 direction;
        double distanceLeft;
        long pausedUntil;

        Flight(Shot shot, UUID effect, Vec3 direction) {
            this.shot = shot;
            this.effect = effect;
            this.direction = direction;
            this.distanceLeft = shot.impact().attack() == Attack.BARRAGE ? 53 : 80;
        }
    }

    private static final class Combat {
        final List<Shot> pending = new ArrayList<>();
        final List<Flight> flights = new ArrayList<>();
    }

    private TimeOffense() {}

    public static float baseDamage(Attack attack) {
        return (float) (BCConfig.impact(attack).damage().get() * BCConfig.JULIUS_DAMAGE_MULTIPLIER.get());
    }

    public static boolean cast(ServerPlayer caster, Attack attack, float scaledDamage) {
        Impact impact = profile(attack, scaledDamage * SpellUtil.powerFactor(caster));
        return switch (attack) {
            case BLAST -> {
                Vec3 eye = caster.getEyePosition();
                Vec3 far = eye.add(caster.getViewVector(1).scale(64 * SpellUtil.rangeFactor(caster)));
                LivingEntity target = loaded(caster.serverLevel(), eye, far) ? aimedEnemy(caster, 64) : null;
                Vec3 aim = aimedDirection(caster, 64);
                yield queue(caster, List.of(shot(caster, target, aim, InteractionHand.MAIN_HAND, 0, impact)));
            }
            case BARRAGE -> barrage(caster, impact);
            case BURST -> burst(caster, impact);
            case CATACLYSM -> cataclysm(caster, impact);
        };
    }

    private static Impact profile(Attack attack, float damage) {
        BCConfig.Impact config = BCConfig.impact(attack);
        return new Impact(attack, config.radius().get(), damage, config.knockback().get());
    }

    public static boolean castNpc(RpgNpcEntity caster, LivingEntity target, Attack attack) {
        if (!caster.mayFight(target)) return false;
        Impact impact = profile(attack, baseDamage(attack) * BCConfig.JULIUS_NPC_DAMAGE.get().floatValue() * SpellUtil.powerFactor(caster));
        Vec3 aim = target.getBoundingBox().getCenter().subtract(handOrigin(caster, InteractionHand.MAIN_HAND)).normalize();
        return switch (attack) {
            // L'orbe de base vise le point ou etait la cible : elle s'evite, dans la Zone de mana aussi.
            case BLAST -> queue(caster, List.of(new Shot(caster.getUUID(), null, aim, InteractionHand.MAIN_HAND, null,
                    caster.level().getGameTime() + 7, impact, target.getBoundingBox().getCenter(), 0)));
            case BARRAGE -> queue(caster, List.of(shot(caster, target, aim, InteractionHand.MAIN_HAND, 7, impact),
                    shot(caster, target, aim, InteractionHand.OFF_HAND, 14, impact),
                    shot(caster, target, aim, InteractionHand.MAIN_HAND, 21, impact)));
            case BURST -> burst(caster, impact);
            case CATACLYSM -> npcCataclysm(caster, target, aim, impact);
        };
    }

    private static boolean npcCataclysm(RpgNpcEntity caster, LivingEntity target, Vec3 aim, Impact impact) {
        int cost = 28;
        if (!(caster instanceof JuliusBossEntity julius) || !julius.hasStoredTime(cost)
                || !caster.hasLineOfSight(target) || caster.distanceToSqr(target) < 49 || caster.distanceToSqr(target) > 484) return false;
        Impact bounded = new Impact(Attack.CATACLYSM, Math.min(impact.radius(), 11), impact.damage(),
                impact.knockback());
        Vec3 center = target.getBoundingBox().getCenter();
        ServerLevel level = (ServerLevel) caster.level();
        if (!queue(caster, List.of(new Shot(caster.getUUID(), null, aim, InteractionHand.MAIN_HAND, center,
                level.getGameTime() + 16, bounded, null, 0)))) return false;
        julius.spendTime(cost);
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.CHRONO_CHARGE, caster.getX(), caster.getY() + .05,
                caster.getZ(), 3.2f, 16).attachTo(caster, .05f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_POWER_SELECT, 1.2f, .65f);
        return true;
    }

    private static Shot shot(LivingEntity caster, @Nullable LivingEntity target, Vec3 direction,
                             InteractionHand hand, int delay, Impact impact) {
        return new Shot(caster.getUUID(), target == null ? null : target.getUUID(), direction, hand, null,
                caster.level().getGameTime() + delay, impact, null, spread(caster, direction));
    }

    /** Ecart horizontal d'un tir de salve par rapport au regard, en radians : il ouvre l'eventail dans la Zone de mana. */
    private static float spread(LivingEntity caster, Vec3 direction) {
        Vec3 look = caster.getLookAngle();
        double cross = look.z * direction.x - look.x * direction.z;
        return (float) Math.atan2(cross, look.x * direction.x + look.z * direction.z);
    }

    /** Point vise par un tir : sa cible vivante, le point retenu au lancer, sinon le decor dans son axe. */
    private static Vec3 aimed(ServerLevel level, LivingEntity caster, Shot shot) {
        if (shot.target() != null && level.getEntity(shot.target()) instanceof LivingEntity target && canHit(caster, target)) {
            return target.getBoundingBox().getCenter();
        }
        if (shot.aimed() != null) return shot.aimed();
        Vec3 eye = caster.getEyePosition();
        Vec3 far = eye.add(shot.direction().scale(64));
        return !loaded(level, eye, far) ? far : level.clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
    }

    private static String spell(Attack attack) {
        return switch (attack) {
            case BLAST -> "chrono_blast";
            case BARRAGE -> "condensed_time";
            case BURST -> "chrono_burst";
            case CATACLYSM -> "chrono_cataclysm";
        };
    }

    private static Vec3 aimedDirection(ServerPlayer caster, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1);
        Vec3 end = eye.add(look.scale(range));
        if (loaded(caster.serverLevel(), eye, end)) end = SpellUtil.aimPoint(caster, range);
        return end.subtract(handOrigin(caster, InteractionHand.MAIN_HAND)).normalize();
    }

    private static Vec3 handOrigin(LivingEntity caster, InteractionHand hand) {
        Vec3 forward = Vec3.directionFromRotation(0, caster.yBodyRot);
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? caster.getMainArm() : caster.getMainArm().getOpposite();
        double side = arm == HumanoidArm.RIGHT ? 1 : -1;
        Vec3 right = new Vec3(-forward.z, 0, forward.x).scale(side * caster.getBbWidth() * 0.64);
        return caster.getEyePosition().add(0, -caster.getBbHeight() * 0.39, 0)
                .add(right).add(forward.scale(0.38));
    }

    private static boolean barrage(ServerPlayer caster, Impact impact) {
        Vec3 look = caster.getViewVector(1);
        LivingEntity first = aimedEnemy(caster, 36);
        LivingEntity second = first == null ? null : caster.serverLevel().getEntitiesOfClass(LivingEntity.class,
                        first.getBoundingBox().inflate(12), e -> e != first && canHit(caster, e)
                                && e.distanceToSqr(first) <= 144 && caster.hasLineOfSight(e))
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(first))).orElse(first);
        // Salve de six orbes : deux volees par main, cadence serree pour un enchainement continu.
        return queue(caster, List.of(shot(caster, first, look.yRot(0.05f), InteractionHand.MAIN_HAND, 0, impact),
                shot(caster, second, look.yRot(-0.05f), InteractionHand.OFF_HAND, 0, impact),
                shot(caster, first, look.yRot(0.13f), InteractionHand.MAIN_HAND, 3, impact),
                shot(caster, second, look.yRot(-0.13f), InteractionHand.OFF_HAND, 6, impact),
                shot(caster, first, look.yRot(0.22f), InteractionHand.MAIN_HAND, 9, impact),
                shot(caster, second, look.yRot(-0.22f), InteractionHand.OFF_HAND, 12, impact)));
    }

    @Nullable
    private static LivingEntity aimedEnemy(ServerPlayer caster, double range) {
        return SpellUtil.raycastEntity(caster, range,
                e -> e instanceof LivingEntity living && canHit(caster, living)) instanceof LivingEntity target ? target : null;
    }

    private static boolean queue(LivingEntity caster, List<Shot> shots) {
        ServerLevel level = (ServerLevel) caster.level();
        Combat combat = BY_LEVEL.computeIfAbsent(level, ignored -> new Combat());
        if (combat.flights.size() + combat.pending.size() + shots.size() > MAX_SHOTS_PER_LEVEL) return false;
        combat.pending.addAll(shots);
        return true;
    }

    private static boolean burst(LivingEntity caster, Impact impact) {
        detonate((ServerLevel) caster.level(), caster, caster.position().add(0, 0.18, 0), impact, null);
        return true;
    }

    private static boolean cataclysm(ServerPlayer caster, Impact impact) {
        Vec3 start = caster.getEyePosition();
        Vec3 end = start.add(caster.getViewVector(1).scale(34 * SpellUtil.rangeFactor(caster)));
        if (!loaded(caster.serverLevel(), start, end)) return false;
        Vec3 center = SpellUtil.aimPoint(caster, 34).subtract(caster.getViewVector(1).scale(0.10));
        // Trois vagues decalees : le cratere s'agrandit sous les yeux du joueur.
        List<Shot> waves = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) {
            Impact wave = new Impact(Attack.CATACLYSM, impact.radius() * (0.62 + 0.19 * i),
                    impact.damage() * (i == 0 ? 0.62f : 0.32f), impact.knockback());
            waves.add(new Shot(caster.getUUID(), null, caster.getViewVector(1), InteractionHand.MAIN_HAND,
                    center, caster.level().getGameTime() + i * 7L, wave, null, 0));
        }
        return queue(caster, waves);
    }

    public static boolean canHit(LivingEntity caster, LivingEntity target) {
        return target.isAlive() && !target.isSpectator() && isHostileTo(caster, target);
    }

    public static boolean isHostileTo(LivingEntity caster, LivingEntity target) {
        if (target == caster || caster.isAlliedTo(target)) return false;
        if (caster instanceof RpgNpcEntity npc && !npc.mayFight(target)) return false;
        if (target instanceof OwnableEntity ownable && caster.getUUID().equals(ownable.getOwnerUUID())) return false;
        return !(caster instanceof ServerPlayer p && target instanceof ServerPlayer other) || p.canHarmPlayer(other);
    }

    @Nullable
    public static Vec3 incomingDirection(RpgNpcEntity npc) {
        if (!(npc.level() instanceof ServerLevel level)) return null;
        Combat combat = BY_LEVEL.get(level);
        if (combat == null) return null;
        Vec3 center = npc.getBoundingBox().getCenter();
        for (Flight flight : combat.flights) {
            if (level.getGameTime() < flight.pausedUntil
                    || !(level.getEntity(flight.effect) instanceof TimeEffectEntity effect)
                    || !(level.getEntity(flight.shot.caster()) instanceof LivingEntity owner)
                    || !npc.mayFight(owner) || !canHit(owner, npc)) continue;
            Vec3 relative = center.subtract(effect.position());
            double ahead = relative.dot(flight.direction);
            if (ahead > 0 && ahead <= Math.min(16, flight.distanceLeft)
                    && relative.subtract(flight.direction.scale(ahead)).lengthSqr() < 2.25
                    && npc.hasLineOfSight(effect)) return flight.direction;
        }
        return null;
    }

    public static void freezeShots(ServerPlayer caster, double radius, int duration) {
        ServerLevel level = caster.serverLevel();
        Combat combat = BY_LEVEL.get(level);
        if (combat == null) return;
        long until = level.getGameTime() + duration;
        for (Flight flight : combat.flights) {
            if (level.getEntity(flight.effect) instanceof TimeEffectEntity effect
                    && effect.distanceToSqr(caster) <= radius * radius
                    && level.getEntity(flight.shot.caster()) instanceof LivingEntity owner
                    && isHostileTo(caster, owner)) {
                int extension = (int) (until - Math.max(level.getGameTime(), flight.pausedUntil));
                if (extension > 0) {
                    effect.extendLifetime(extension);
                    flight.pausedUntil = until;
                }
            }
        }
    }

    private static boolean loaded(ServerLevel level, Vec3 a, Vec3 b) {
        return level.hasChunksAt(BlockPos.containing(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z)),
                BlockPos.containing(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)));
    }

    public static void tick(ServerLevel level) {
        Combat combat = BY_LEVEL.get(level);
        if (combat == null) return;

        for (Iterator<Shot> it = combat.pending.iterator(); it.hasNext();) {
            Shot shot = it.next();
            if (shot.launchAt() > level.getGameTime()) continue;
            it.remove();
            if (!(level.getEntity(shot.caster()) instanceof LivingEntity caster) || !caster.isAlive()) continue;
            Vec3 start = handOrigin(caster, shot.hand());
            if (!loaded(level, caster.getEyePosition(), start)) continue;
            HitResult muzzle = level.clip(new ClipContext(caster.getEyePosition(), start,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (muzzle.getType() != HitResult.Type.MISS) start = muzzle.getLocation().lerp(caster.getEyePosition(), 0.15);
            Vec3 fallback = shot.direction();
            if (ManaZone.carries(caster, spell(shot.impact().attack()))) {
                Vec3 aimed = aimed(level, caster, shot);
                // La salve s'ouvre en eventail autour du point vise : deux orbes ne naissent pas au meme endroit.
                Vec3 zone = ManaZone.origin(caster, spell(shot.impact().attack()), start, aimed, ZONE_STANDOFF, shot.spread() * 6);
                if (zone != start) {
                    start = zone;
                    fallback = aimed.subtract(zone).normalize();
                }
            }
            Vec3 direction = aim(level, caster, shot, start, fallback);
            float size = switch (shot.impact().attack()) {
                case BLAST -> 0.37f;
                case CATACLYSM -> 0.61f;
                default -> 0.31f;
            };
            TimeEffectEntity effect = TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.OFFENSIVE_ORB,
                    start.x, start.y, start.z, size, FLIGHT_TICKS + 2);
            combat.flights.add(new Flight(shot, effect.getUUID(), direction));
            SpellUtil.sound(level, start, SoundEvents.AMETHYST_BLOCK_CHIME, 1.15f, size > 0.6f ? 1.3f : 1.7f);
            SpellUtil.sound(level, start, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, size > 0.6f ? 0.65f : 1.2f);
        }

        for (Iterator<Flight> it = combat.flights.iterator(); it.hasNext();) {
            Flight flight = it.next();
            if (!(level.getEntity(flight.effect) instanceof TimeEffectEntity effect)) {
                it.remove();
                continue;
            }
            if (!(level.getEntity(flight.shot.caster()) instanceof LivingEntity caster) || !caster.isAlive()) {
                effect.discard();
                it.remove();
                continue;
            }
            if (level.getGameTime() < flight.pausedUntil) continue;

            Vec3 start = effect.position();
            flight.direction = flight.direction.lerp(aim(level, caster, flight.shot, start, flight.direction), 0.42).normalize();
            double speed = switch (flight.shot.impact().attack()) {
                case BLAST -> 5.6;
                case CATACLYSM -> 4.8;
                default -> 3.9;
            };
            speed = Math.min(flight.distanceLeft, speed);
            Vec3 destination = flight.shot.destination();
            boolean arrived = destination != null && start.distanceToSqr(destination) <= speed * speed;
            Vec3 end = arrived ? destination : start.add(flight.direction.scale(speed));
            if (!loaded(level, start, end) || !level.getWorldBorder().isWithinBounds(BlockPos.containing(end))) {
                effect.discard();
                it.remove();
                continue;
            }

            BlockHitResult block = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            Vec3 limit = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
            var entityHit = ProjectileUtil.getEntityHitResult(level, effect, start, limit,
                    new AABB(start, limit).inflate(0.6), e -> e instanceof LivingEntity living && canHit(caster, living), 0.22f);
            flight.distanceLeft -= speed;
            if (arrived || entityHit != null || block.getType() != HitResult.Type.MISS || flight.distanceLeft <= 0) {
                Vec3 center = entityHit != null ? entityHit.getLocation()
                        : block.getType() == HitResult.Type.MISS ? end : limit.subtract(flight.direction.scale(0.10));
                // A close impact can occur before the client sees the travelling entity.
                for (int i = 0; i < 4; i++) {
                    Vec3 point = start.lerp(center, (i + 0.5) / 4);
                    level.sendParticles(ModParticles.CHRONO_STREAK.get(), point.x, point.y, point.z,
                            2, 0.10, 0.10, 0.10, 0.02);
                }
                BlockPos hitBlock = entityHit == null && block.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
                detonate(level, caster, center, flight.shot.impact(), hitBlock);
                effect.discard();
                it.remove();
            } else {
                effect.setPos(end.x, end.y, end.z);
            }
        }

        if (combat.pending.isEmpty() && combat.flights.isEmpty()) BY_LEVEL.remove(level);
    }

    public static void unload(ServerLevel level) { BY_LEVEL.remove(level); }

    private static Vec3 aim(ServerLevel level, LivingEntity caster, Shot shot, Vec3 from, Vec3 fallback) {
        if (shot.destination() != null && from.distanceToSqr(shot.destination()) > 1.0e-6) {
            return shot.destination().subtract(from).normalize();
        }
        if (shot.target() != null && level.getEntity(shot.target()) instanceof LivingEntity target && canHit(caster, target)) {
            Vec3 direction = target.getBoundingBox().getCenter().subtract(from).normalize();
            if (direction.lengthSqr() > 0) return direction;
        }
        return fallback;
    }

    private static void detonate(ServerLevel level, LivingEntity caster, Vec3 center, Impact impact, @Nullable BlockPos hitBlock) {
        double radius = impact.radius();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(radius), e -> canHit(caster, e))) {
            Vec3 to = target.getBoundingBox().getCenter();
            Vec3 delta = to.subtract(center);
            if (delta.lengthSqr() > radius * radius || !loaded(level, center, to)) continue;
            if (level.clip(new ClipContext(center, to, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, caster)).getType() != HitResult.Type.MISS) continue;

            float strength = (float) (1 - 0.65 * delta.length() / radius);
            if (impact.damage() > 0 && !target.hurt(level.damageSources().indirectMagic(caster, caster),
                    impact.damage() * strength)) continue;
            if (delta.horizontalDistanceSqr() < 1.0e-6) delta = caster.getViewVector(1);
            target.knockback(strength * impact.knockback(), -delta.x, -delta.z);
        }

        TimeEffectEntity.Kind kind = switch (impact.attack()) {
            case BLAST, BARRAGE -> TimeEffectEntity.Kind.CHRONO_IMPACT;
            case BURST -> TimeEffectEntity.Kind.CHRONO_BURST;
            case CATACLYSM -> TimeEffectEntity.Kind.CHRONO_CATACLYSM;
        };
        int duration = impact.attack() == Attack.CATACLYSM ? 44 : impact.attack() == Attack.BURST ? 26 : 20;
        TimeEffectEntity.spawn(level, kind, center.x, center.y, center.z, (float) radius, duration);
        boolean massive = impact.attack() == Attack.CATACLYSM;
        SpellUtil.sound(level, center, SoundEvents.WARDEN_SONIC_BOOM, massive ? 3 : 1.15f, massive ? 0.55f : 1.35f);
        SpellUtil.sound(level, center, SoundEvents.AMETHYST_BLOCK_RESONATE, massive ? 2.5f : 1.4f, massive ? 0.6f : 1.03f);
        SpellUtil.screenFx(level, center, Math.max(15, radius * 2.6), massive ? 4.8f : 1.65f,
                massive ? 24 : 9, massive ? 0.36f : 0.19f, massive ? 4 : 0, 0xBBEDFF);

        BlockPos terrainCenter = hitBlock != null ? hitBlock : BlockPos.containing(center.x, center.y + 0.12, center.z);
        // Le cratere s'ouvre en vagues sur plusieurs ticks (voir Destruction) ; sa taille suit le rayon de l'impact.
        Destruction.crater(level, caster, BCConfig.impact(impact.attack()), terrainCenter,
                impact.radius() / Math.max(0.1, BCConfig.impact(impact.attack()).radius().get()));
    }
}
