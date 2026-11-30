package com.blackclover.mod.magic.light;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.LightEffectEntity.Form;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.light.LightMagic.Technique;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.LightFxPacket;
import com.blackclover.mod.network.LightFxPacket.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class LightCombat {
    private static final int MAX_CASTS = 32;
    private static final Map<ServerLevel, Map<UUID, Cast>> ACTIVE = new HashMap<>();
    private static final ThreadLocal<RainHit> RAIN_HIT = new ThreadLocal<>();

    private LightCombat() {}

    private record RainHit(LivingEntity source, LivingEntity target, float remaining) {}

    private static final class Cast {
        final Technique technique;
        final Vec3 aim;
        final float damage;
        final Map<UUID, Float> rainDamage = new HashMap<>();
        final boolean npc;
        int blocksLeft;
        int age;
        Vec3 flashOrigin;

        Cast(Technique technique, Vec3 aim, float damage, boolean npc) {
            this.technique = technique;
            this.aim = aim;
            this.damage = damage;
            this.npc = npc;
            if (technique == Technique.RAIN) blocksLeft = BCConfig.LIGHT_RAIN_BLOCK_BUDGET.get();
        }
    }

    static boolean begin(LivingEntity caster, Vec3 aim, Technique technique, float damage) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive() || TimeStop.isFrozen(caster)
                || technique == Technique.HEAL && caster.getHealth() >= caster.getMaxHealth()) return false;
        var casts = ACTIVE.computeIfAbsent(level, unused -> new HashMap<>());
        if (casts.size() >= MAX_CASTS || casts.containsKey(caster.getUUID())) return false;
        casts.put(caster.getUUID(), new Cast(technique, aim, damage, caster instanceof RpgNpcEntity));
        SpellUtil.sound(level, caster.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f,
                technique.commitsCaster() ? .7f : 1.55f);
        return true;
    }

    public static boolean committed(LivingEntity caster) {
        Cast cast = ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
        return cast != null && cast.technique.commitsCaster();
    }

    static void cancel(ServerPlayer player) {
        var casts = ACTIVE.get(player.serverLevel());
        if (casts != null) casts.remove(player.getUUID());
    }

    public static void dashTrail(LivingEntity caster, Vec3 heading) {
        Vec3 center = caster.position().add(0, .85, 0);
        fx(caster, Shape.TRAIL, center.subtract(heading.scale(2)), center, .26f);
        SpellUtil.sound((ServerLevel) caster.level(), center, SoundEvents.TRIDENT_RIPTIDE_1, .55f, 1.65f);
    }

    static void charge(LivingEntity caster, float ratio) {
        Vec3 center = hand(caster);
        fx(caster, Shape.ORB, center, center, .22f + ratio * .95f);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interrupt(LivingDamageEvent event) {
        LivingEntity caster = event.getEntity();
        RainHit rain = RAIN_HIT.get();
        if (rain != null && rain.target == caster && rain.source == event.getSource().getEntity()) {
            event.setAmount(Math.min(event.getAmount(), rain.remaining));
        }
        if (!(caster.level() instanceof ServerLevel level) || event.getAmount() <= 0) return;
        if (caster instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> {
                var spell = data.selectedSpell();
                if (data.isCharging() && spell != null && spell.interruptibleCharge()) data.cancelCharge();
            });
        }
        var casts = ACTIVE.get(level);
        if (casts != null && committed(caster)) casts.remove(caster.getUUID());
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var casts = ACTIVE.get(level);
        if (casts == null) return;
        // Damage can interrupt another caster while an attack is being resolved.
        for (var entry : java.util.List.copyOf(casts.entrySet())) {
            UUID casterId = entry.getKey();
            Cast cast = entry.getValue();
            if (casts.get(casterId) != cast) continue;
            if (!(level.getEntity(casterId) instanceof LivingEntity caster) || !caster.isAlive()
                    || TimeStop.isFrozen(caster) || !advance(level, caster, cast)) casts.remove(casterId, cast);
        }
        if (casts.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, Cast cast) {
        int tick = cast.age++;
        return switch (cast.technique) {
            case SWORDS -> swords(level, caster, cast, tick);
            case WHIP -> whip(level, caster, cast, tick);
            case FLASH -> flash(level, caster, cast, tick);
            case SHAFT -> shaft(level, caster, cast, tick);
            case HEAL -> heal(level, caster, cast, tick);
            case RAIN -> rain(level, caster, cast, tick);
        };
    }

    private static boolean swords(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            for (int i = 0; i < 5; i++) {
                Vec3 origin = formation(caster, cast.aim, i, 1.35);
                Vec3 heading = cast.aim.subtract(origin).normalize();
                fx(caster, Shape.BLADE, origin, origin.add(heading.scale(1.9)), .22f);
                LightEffectEntity.spawn(level, Form.SWORD, origin, heading, .6f, 1, 14);
            }
        }
        if (tick >= 3 && (tick - 3) % 3 == 0) {
            Vec3 origin = formation(caster, cast.aim, (tick - 3) / 3, 1.15);
            beam(level, caster, cast, visibleOrigin(level, caster, origin), cast.aim, 30, .20, true);
        }
        return tick < 15;
    }

    private static boolean whip(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick < 2) return true;
        Vec3 hand = hand(caster);
        Vec3 difference = cast.aim.subtract(hand);
        Vec3 direction = new Vec3(difference.x, 0, difference.z).normalize();
        if (tick == 2) {
            LightEffectEntity.spawn(level, Form.WHIP, hand, direction.yRot(.35f).add(0, .16, 0), 1,
                    LightEffectEntity.stretchTo(Form.WHIP, 8.5), 6);
        }
        double angle = (tick - 4) * .44;
        var hit = new java.util.HashSet<UUID>();
        Vec3 from = hand;
        for (int i = 1; i <= 8; i++) {
            double part = i / 8d;
            Vec3 heading = direction.yRot((float) (angle - .80 * part));
            Vec3 to = hand.add(heading.scale(9 * part)).add(0, Math.sin(part * Math.PI) * .65, 0);
            BlockHitResult block = clip(level, caster, from, to);
            if (block == null) break;
            Vec3 end = block.getLocation();
            fx(caster, Shape.TRAIL, from, end, .12f);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.5),
                    entity -> canHit(caster, entity))) {
                var box = target.getBoundingBox().inflate(.43);
                if ((box.contains(from) || box.clip(from, end).isPresent())
                        && visible(level, caster, from, target.getBoundingBox().getCenter()) && hit.add(target.getUUID())
                        && hurt(caster, target, cast.damage, cast.technique)) {
                    Vec3 push = caster.position().subtract(target.position());
                    target.knockback(.95, push.x, push.z);
                    target.hurtMarked = true;
                    impact(level, caster, target.getBoundingBox().getCenter(), .65f);
                }
            }
            if (block.getType() != HitResult.Type.MISS) {
                // Le fouet laboure le decor a l'endroit ou il mord.
                rupture(level, caster, end, 2.2, 1.6);
                break;
            }
            from = to;
        }
        return tick < 6;
    }

    private static boolean flash(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) cast.flashOrigin = hand(caster);
        Vec3 side = side(cast.aim.subtract(cast.flashOrigin));
        for (int i = 0; i < 3; i++) {
            Vec3 origin = cast.flashOrigin.add(side.scale((i - 1) * 1.6)).add(0, i == 1 ? 1.75 : 1.0, 0);
            if (tick == 0 || tick == 4) fx(caster, Shape.ORB, origin, origin, tick == 0 ? .36f : .62f);
            if (tick == 0) LightEffectEntity.spawn(level, Form.FLASH, origin, cast.aim.subtract(origin), 1.2f, 1, 16);
            if (tick == 7 + i * 5) {
                Vec3 source = visible(level, caster, cast.flashOrigin, origin) ? origin : cast.flashOrigin;
                beam(level, caster, cast, source, cast.aim, 36, .34, false);
            }
        }
        return tick < 17;
    }

    private static boolean shaft(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        int release = cast.npc ? 23 : 5;
        if (tick < release) {
            if (tick % 3 == 0) charge(caster, tick / (float) release);
            return true;
        }
        if (tick == release) {
            Vec3 origin = hand(caster);
            var launch = new LightBeamEvent(caster, origin, cast.aim.subtract(origin).normalize());
            if (!MinecraftForge.EVENT_BUS.post(launch)) {
                beam(level, launch.source(), cast, launch.origin(), launch.origin().add(launch.direction()), 38, 1.2, false);
                LightEffectEntity.spawn(level, Form.SHAFT, launch.origin(), launch.direction(), 1,
                        LightEffectEntity.stretchTo(Form.SHAFT, 34), 10);
                // Le rayon ne s'arrete pas au decor : il creuse une tranchee jusqu'au point d'impact.
                if (BCConfig.LIGHT_BEAM_TRENCH.get()) {
                    Vec3 far = launch.origin().add(launch.direction().scale(38));
                    BlockHitResult stop = clip(level, launch.source(), launch.origin(), far);
                    Vec3 end = stop == null ? far : stop.getLocation();
                    Destruction.trench(level, launch.source(), launch.origin(), end, 2.2, 2.4,
                            BCConfig.LIGHT_BLOCK_RESISTANCE.get());
                    rupture(level, launch.source(), end, 4.5, 3.5);
                }
            }
            fx(caster, Shape.RING, origin, origin, 2.4f);
            SpellUtil.sound(level, origin, SoundEvents.GENERIC_EXPLODE, 1.55f, .77f);
            SpellUtil.screenFx(level, origin, 30, 2.6f, 12, .34f, 3);
        }
        return tick < release + 6;
    }

    /** Cratere de lumiere, confie au moteur de destruction partage (sans loot, restaurable). */
    private static void rupture(ServerLevel level, LivingEntity caster, Vec3 point, double radius, double depth) {
        Destruction.crater(level, caster, BlockPos.containing(point.x, point.y + .1, point.z),
                radius * BCConfig.DESTRUCTION_SCALE.get(), depth * BCConfig.DESTRUCTION_SCALE.get(),
                BCConfig.LIGHT_BLOCK_RESISTANCE.get());
    }

    private static boolean heal(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        if (tick == 0) {
            LightEffectEntity.spawn(level, Form.HEAL, caster.position(), new Vec3(0, 0, 1), 1.15f, 1, 36);
        }
        if (tick % 5 == 0) {
            Vec3 at = caster.position().add(0, .8, 0);
            fx(caster, Shape.ORB, at, at, 1.1f);
            if (tick >= 10 && tick <= 35) {
                float amount = Math.min(cast.damage / 6, caster.getMaxHealth() * .037f);
                float before = caster.getHealth();
                caster.heal(amount);
                if (caster instanceof ServerPlayer player && caster.getHealth() > before) {
                    com.blackclover.mod.rpg.RpgProgression.effectiveMagic(player);
                }
            }
        }
        return tick < 35 && caster.getHealth() < caster.getMaxHealth();
    }

    private static boolean rain(ServerLevel level, LivingEntity caster, Cast cast, int tick) {
        // The spell's own rise and descent must not consume its interruption window.
        caster.fallDistance = 0;
        double radius = BCConfig.LIGHT_RAIN_RADIUS.get();
        Vec3 center = cast.aim.add(0, .15, 0);
        if (tick < 10) {
            if (tick < 7 && !caster.isPassenger() && !caster.isInWaterOrBubble()) {
                Vec3 rise = GroundMotion.clipStep(caster, new Vec3(0, .57, 0), false);
                caster.setDeltaMovement(0, rise.y, 0);
                caster.hurtMarked = true;
            }
            if (tick % 2 == 0) charge(caster, tick / 8f);
        } else if (tick < 24) {
            if (tick % 3 == 1) {
                Vec3 sphere = center.add(0, 5.5, 0);
                fx(caster, Shape.ORB, sphere, sphere, (float) (radius * (.25 + (tick - 10) / 22d)));
            }
        } else if (tick < 32) {
            if (tick % 3 == 0) {
                Vec3 ring = center.add(0, 8, 0);
                fx(caster, Shape.RING, ring, ring, (float) radius);
                for (int i = 0; i < 9; i++) {
                    Vec3 point = ring.add(rainOffset(i, radius));
                    fx(caster, Shape.BLADE, point, point.add(0, -1.8, 0), .19f);
                }
            }
        } else if ((tick - 32) % 11 == 0) {
            int wave = (tick - 32) / 11;
            for (int i = 0; i < 8; i++) {
                Vec3 point = center.add(rainOffset(wave * 8 + i, radius));
                rainStrike(level, caster, cast, point);
            }
            SpellUtil.sound(level, center, SoundEvents.TRIDENT_THUNDER, 1.1f, .85f + .11f * wave);
            SpellUtil.screenFx(level, center, radius + 10, 1.05f, 7, .12f, 0);
        }
        return tick < 65;
    }

    private static Vec3 rainOffset(int index, double radius) {
        if (index % 8 == 0) return Vec3.ZERO;
        double angle = index * 2.399963;
        double length = radius * Math.sqrt((index % 8) / 8d);
        return new Vec3(Math.cos(angle) * length, 0, Math.sin(angle) * length);
    }

    private static void rainStrike(ServerLevel level, LivingEntity caster, Cast cast, Vec3 point) {
        Vec3 origin = point.add(0, 8, 0);
        BlockHitResult block = clip(level, caster, origin, point.add(0, -7, 0));
        if (block == null) return;
        Vec3 end = block.getLocation();
        fx(caster, Shape.TRAIL, origin, end, .18f);
        LightEffectEntity.spawn(level, Form.ARROW, origin, end.subtract(origin), 1,
                LightEffectEntity.stretchTo(Form.ARROW, Math.min(6, origin.distanceTo(end))), 7);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, end).inflate(1.8),
                entity -> canHit(caster, entity))) {
            if (target.getBoundingBox().inflate(1.4).clip(origin, end).isEmpty()
                    || !visible(level, caster, origin, target.getBoundingBox().getCenter())) continue;
            float left = BCConfig.LIGHT_RAIN_DAMAGE_CAP.get().floatValue() - cast.rainDamage.getOrDefault(target.getUUID(), 0f);
            if (left > 0) applyRainDamage(caster, target, cast, left);
        }
        impact(level, caster, end, .55f);
        // Chaque fleche crible le sol tant que le budget de la pluie n'est pas epuise.
        int crater = BCConfig.LIGHT_RAIN_CRATER.get();
        if (block.getType() == HitResult.Type.BLOCK && cast.blocksLeft > 0 && crater > 0
                && Destruction.allowed(level, caster)) {
            cast.blocksLeft--;
            rupture(level, caster, end, crater, Math.max(1, crater - 1));
        }
    }

    private static void applyRainDamage(LivingEntity caster, LivingEntity target, Cast cast, float remaining) {
        float before = target.getHealth();
        RainHit previous = RAIN_HIT.get();
        RAIN_HIT.set(new RainHit(caster, target, remaining));
        try {
            if (hurt(caster, target, Math.min(remaining, cast.damage), cast.technique)) {
                float loss = Math.max(0, before - target.getHealth());
                cast.rainDamage.merge(target.getUUID(), loss, Float::sum);
            }
        } finally {
            if (previous == null) RAIN_HIT.remove();
            else RAIN_HIT.set(previous);
        }
    }

    private static void beam(ServerLevel level, LivingEntity caster, Cast cast, Vec3 origin, Vec3 aim,
                             double range, double width, boolean blade) {
        Vec3 direction = aim.subtract(origin).normalize();
        if (direction.lengthSqr() == 0) return;
        BlockHitResult block = clip(level, caster, origin, origin.add(direction.scale(range)));
        if (block == null) return;
        Vec3 end = block.getLocation();
        var targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, end).inflate(width),
                entity -> canHit(caster, entity));
        targets.sort(java.util.Comparator.comparingDouble(target -> target.distanceToSqr(origin)));
        int remaining = blade ? 1 : 12;
        Vec3 bladeEnd = end;
        for (LivingEntity target : targets) {
            var collision = target.getBoundingBox().inflate(width).clip(origin, end);
            if (collision.isEmpty() || !visible(level, caster, origin, target.getBoundingBox().getCenter())) continue;
            if (hurt(caster, target, cast.damage, cast.technique)) impact(level, caster, collision.get(), (float) (.4 + width));
            if (--remaining == 0) {
                bladeEnd = collision.get();
                break;
            }
        }
        fx(caster, blade ? Shape.TRAIL : Shape.RAY, origin, blade ? bladeEnd : end, (float) width);
        if (blade) fx(caster, Shape.BLADE, bladeEnd.subtract(direction.scale(1.7)), bladeEnd, .18f);
        if (block.getType() == HitResult.Type.BLOCK && remaining > 0) {
            impact(level, caster, end, (float) (.35 + width));
            // Lames et eclairs percent le decor : petit cratere a l'endroit du choc.
            rupture(level, caster, end, blade ? 1.8 : 2.6, blade ? 1.2 : 2);
        }
        SpellUtil.sound(level, origin, SoundEvents.TRIDENT_THROW, .63f, blade ? 1.75f : 1.15f);
    }

    private static Vec3 formation(LivingEntity caster, Vec3 target, int index, double radius) {
        Vec3 hand = hand(caster);
        Vec3 side = side(target.subtract(hand));
        double angle = (index - 2) * .64;
        return hand.add(side.scale(Math.sin(angle) * radius)).add(0, Math.cos(angle) * radius, 0);
    }

    private static Vec3 side(Vec3 direction) { return new Vec3(-direction.z, 0, direction.x).normalize(); }

    private static Vec3 hand(LivingEntity caster) {
        return caster.getEyePosition().add(0, -.36, 0).add(caster.getLookAngle().scale(.44));
    }

    private static Vec3 visibleOrigin(ServerLevel level, LivingEntity caster, Vec3 origin) {
        return visible(level, caster, hand(caster), origin) ? origin : hand(caster);
    }

    private static boolean visible(ServerLevel level, LivingEntity caster, Vec3 start, Vec3 end) {
        BlockHitResult result = clip(level, caster, start, end);
        return result != null && result.getType() == HitResult.Type.MISS;
    }

    private static BlockHitResult clip(ServerLevel level, LivingEntity caster, Vec3 start, Vec3 end) {
        if (!level.hasChunksAt(BlockPos.containing(start), BlockPos.containing(end))) return null;
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
    }

    static boolean canHit(LivingEntity caster, LivingEntity target) {
        if (caster == target || !target.isAlive() || target.isSpectator() || caster.isAlliedTo(target)) return false;
        if (caster instanceof RpgNpcEntity npc && !npc.mayFight(target)) return false;
        if (target instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID())) return false;
        return !(caster instanceof Player player && target instanceof Player other) || player.canHarmPlayer(other);
    }

    private static boolean hurt(LivingEntity caster, LivingEntity target, float damage, Technique technique) {
        if (caster instanceof ServerPlayer player) return SpellUtil.hurt(target, player, damage, technique.id);
        return target.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
    }

    private static void impact(ServerLevel level, LivingEntity caster, Vec3 point, float radius) {
        fx(caster, Shape.IMPACT, point, point, radius);
        SpellUtil.sound(level, point, SoundEvents.AMETHYST_BLOCK_HIT, .65f, 1.45f);
    }

    private static void fx(LivingEntity caster, Shape shape, Vec3 start, Vec3 end, float size) {
        BCNetwork.sendNear(caster, new LightFxPacket(shape, start, end, size));
    }
}
