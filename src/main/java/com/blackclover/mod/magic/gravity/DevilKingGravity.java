package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Secondary;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.DevilKingPacket;
import com.blackclover.mod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.blackclover.mod.magic.gravity.DevilKingTimeline.*;

/**
 * Autorite serveur de la Gravite du Roi demon. Le minutage vient de {@link DevilKingTimeline} ; ce fichier n'en
 * tire que ce qui compte pour le jeu : elevation de Lucifero, pression sur la zone, impact inesquivable, cratere
 * en terrasses et crateres secondaires. Tout le spectacle est client, declenche par un seul {@link DevilKingPacket}.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class DevilKingGravity {
    /** Les joueurs a cette distance de Lucifero ou de la cible recoivent la cinematique. */
    private static final double AUDIENCE = 192;
    private static final Map<ServerLevel, Map<UUID, State>> ACTIVE = new HashMap<>();

    private DevilKingGravity() {}

    private static final class State {
        final Vec3 origin, target;
        final double scale;
        final float damage;
        final long seed;
        final List<Secondary> secondaries;
        int age;

        State(Vec3 origin, Vec3 target, double scale, float damage, long seed) {
            this.origin = origin;
            this.target = target;
            this.scale = scale;
            this.damage = damage;
            this.seed = seed;
            this.secondaries = DevilKingTimeline.secondaries(seed, scale);
        }
    }

    /** Relache l'ultime vers {@code aim} ; faux si le lanceur est deja engage ou fige. */
    public static boolean start(LivingEntity caster, Vec3 aim, float damage) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive() || TimeStop.isFrozen(caster)
                || active(caster)) return false;
        GravityCombat.cancel(caster);
        double scale = BCConfig.DEVIL_KING_SCALE.get();
        State state = new State(caster.position(), GravityCombat.ground(level, aim), scale, damage, level.random.nextLong());
        ACTIVE.computeIfAbsent(level, unused -> new HashMap<>()).put(caster.getUUID(), state);
        broadcast(level, caster.getId(), state, false);
        caster.setNoGravity(true);
        SpellUtil.sound(level, caster.position(), ModSounds.DEVIL_KING_RISE.get(), 3f, 1f);
        return true;
    }

    public static boolean active(LivingEntity caster) {
        return ACTIVE.getOrDefault(caster.level(), Map.of()).containsKey(caster.getUUID());
    }

    /** Age de l'ultime en cours, ou -1. */
    public static int age(LivingEntity caster) {
        State state = ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
        return state == null ? -1 : state.age;
    }

    /** Coupe l'ultime avant son terme (mort, gel, changement de magie) : les clients coupent la cinematique. */
    public static void cancel(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level)) return;
        var states = ACTIVE.get(level);
        State state = states == null ? null : states.remove(caster.getUUID());
        if (state == null) return;
        caster.setNoGravity(false);
        broadcast(level, caster.getId(), state, true);
    }

    private static void broadcast(ServerLevel level, int casterId, State state, boolean cancel) {
        var packet = new DevilKingPacket(casterId, state.origin, state.target, (float) state.scale, state.seed, cancel);
        for (ServerPlayer player : level.players()) {
            if (player.getId() == casterId || player.distanceToSqr(state.target) < AUDIENCE * AUDIENCE
                    || player.distanceToSqr(state.origin) < AUDIENCE * AUDIENCE) BCNetwork.sendTo(player, packet);
        }
    }

    @SubscribeEvent
    public static void protect(LivingHurtEvent event) {
        if (active(event.getEntity())) {
            event.setAmount(event.getAmount() * BCConfig.DEVIL_KING_DAMAGE_TAKEN.get().floatValue());
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var states = ACTIVE.get(level);
        if (states == null) return;
        for (var entry : List.copyOf(states.entrySet())) {
            State state = entry.getValue();
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity caster)) {
                states.remove(entry.getKey(), state);
                broadcast(level, -1, state, true);
            } else if (!caster.isAlive()) {
                cancel(caster);
            } else if (!advance(level, caster, state, state.age++)) {
                states.remove(entry.getKey(), state);
                caster.setNoGravity(false);
                caster.fallDistance = 0;
            }
        }
        if (states.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, State state, int tick) {
        hover(caster, state, tick);
        if (tick % 10 == 0 && tick < IMPACT) press(level, caster, state);
        if (tick == FINGER) SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_FINGER.get(), 4f, 1f);
        if (tick == SINGULARITY) SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_SINGULARITY.get(), 5f, 1f);
        if (tick == TEAR) SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_TEAR.get(), 5f, 1f);
        if (tick == TENSION) SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_SILENCE.get(), 4f, 1f);
        if (tick == FALL) SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_COLLAPSE.get(), 5f, 1f);
        if (tick == IMPACT) impact(level, caster, state);
        if (tick == REVIEW) SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_AFTERMATH.get(), 4f, 1f);
        for (Secondary secondary : state.secondaries) {
            if (secondary.tick() == tick && Destruction.allowed(level, caster)) {
                Vec3 at = GravityCombat.ground(level, secondary.at(state.target).add(0, 12, 0));
                Destruction.burst(level, caster, BlockPos.containing(at), secondary.radius(), secondary.radius() * .45,
                        GravityCombat.resistance(), Math.max(1, secondary.radius() / 4));
            }
        }
        return tick < RELEASE;
    }

    /** Lucifero monte de {@link DevilKingTimeline#RISE_HEIGHT} blocs en trente ticks, puis plane immobile. */
    private static void hover(LivingEntity caster, State state, int tick) {
        double goal = state.origin.y + RISE_HEIGHT * Math.min(1, tick / (double) FINGER);
        caster.setDeltaMovement(0, (goal - caster.getY()) * .35, 0);
        caster.hurtMarked = true;
        caster.fallDistance = 0;
    }

    /** La pression : tous ceux de la zone sont ralentis et plaques vers le sol, puis tires vers le centre. */
    private static void press(ServerLevel level, LivingEntity caster, State state) {
        double radius = PRESSURE_RADIUS * state.scale;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(state.target, state.target).inflate(radius, 48, radius), e -> GravityCombat.canHit(caster, e))) {
            if (living.position().distanceToSqr(state.target) > radius * radius) continue;
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 14, 2, false, false));
            if (state.age >= TEAR) {
                Vec3 pull = state.target.subtract(living.position()).multiply(1, 0, 1);
                if (pull.lengthSqr() > 1) living.setDeltaMovement(living.getDeltaMovement().add(pull.normalize().scale(.25)));
            }
            living.setDeltaMovement(living.getDeltaMovement().add(0, -.25, 0));
            living.hurtMarked = true;
        }
    }

    /** L'impact ne s'esquive pas : degats degressifs sur le rayon du cratere, plafonnes par cible. */
    private static void impact(ServerLevel level, LivingEntity caster, State state) {
        SpellUtil.sound(level, state.target, ModSounds.DEVIL_KING_IMPACT.get(), 8f, 1f);
        double radius = CRATER_RADIUS * state.scale;
        float power = caster instanceof ServerPlayer player ? SpellUtil.powerFactor(player) : 1f;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(state.target, state.target).inflate(radius, 64, radius), e -> GravityCombat.canHit(caster, e))) {
            double distance = Math.sqrt(living.position().distanceToSqr(state.target));
            if (distance > radius) continue;
            float amount = (float) (state.damage * (1 - .6 * distance / radius));
            float capped = Math.min(amount, DAMAGE_CAP / power);
            CombatEvasion.unavoidable(() -> {
                living.invulnerableTime = 0;
                GravityCombat.hurt(caster, living, capped, GravityMagic.Technique.DEVIL_KING);
            });
            living.setDeltaMovement(0, -2.5, 0);
            living.hurtMarked = true;
        }
        SpellUtil.screenFx(level, state.target, radius * 3, 4f, 30, .5f, 8, 0x2A0A3A);
        if (Destruction.allowed(level, caster)) {
            Destruction.burst(level, caster, BlockPos.containing(state.target), radius, CRATER_DEPTH * state.scale,
                    GravityCombat.resistance(), Math.max(1, radius / 6));
        }
    }
}
