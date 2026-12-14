package com.blackclover.mod.magic.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.shadow.ShadowMagic.Technique;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.FourDevilsPacket;
import com.blackclover.mod.network.ShadowFxPacket;
import com.blackclover.mod.network.ShadowFxPacket.Clip;
import com.blackclover.mod.network.ShadowFxPacket.Shape;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.blackclover.mod.magic.shadow.FourDevilsTimeline.*;

/**
 * Autorite serveur de l'Union des quatre demons : Nacht est engage et protege, les etres pris dans son ombre sont
 * ralentis, il prend la forme, puis une seule taille rase ce qui est devant lui. Le minutage vient de
 * {@link FourDevilsTimeline} ; le spectacle est client, declenche par un seul {@link FourDevilsPacket}. Les quatre
 * boucliers de la forme ({@link NachtForms#FOUR}) sont ici aussi.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class FourDevils {
    private static final double AUDIENCE = 192;
    /** Part des degats encaissee pendant la cinematique. */
    private static final float DAMAGE_TAKEN = .25f;
    public static final int SHIELDS = 4, SHIELD_TICKS = 120;
    /** Un bouclier arrete un coup entier jusqu'a cette valeur : il entame un ultime, il ne l'annule pas. */
    public static final float SHIELD_STRENGTH = 40;
    private static final Map<ServerLevel, Map<UUID, State>> ACTIVE = new HashMap<>();
    /** Instant ou chaque bouclier est de nouveau debout. */
    private static final Map<LivingEntity, long[]> SHIELDING = new WeakHashMap<>();

    private FourDevils() {}

    private static final class State {
        final Vec3 origin;
        final float yaw, damage;
        final Set<UUID> cut = new HashSet<>();
        int age;

        State(Vec3 origin, float yaw, float damage) {
            this.origin = origin;
            this.yaw = yaw;
            this.damage = damage;
        }
    }

    // ---------------------------------------------------------------------------------------------- cinematique

    /** Debut de la charge : son ombre s'etire dans les quatre directions. */
    static void charge(LivingEntity caster) {
        BCNetwork.sendNear(caster, ShadowFxPacket.clip(caster.getId(), Clip.UNITE_FOUR_DEVILS_CHARGE, CHARGE + 4));
        Vec3 feet = caster.position();
        for (int i = 0; i < 4; i++) {
            ShadowCombat.fx(caster, Shape.CREEP, feet, feet.add(heading(caster.getYRot() + 45 + i * 90).scale(12)), 1.4f, CHARGE, -1);
        }
        SpellUtil.sound((ServerLevel) caster.level(), feet, SoundEvents.WARDEN_HEARTBEAT, 2f, .6f);
    }

    /** Relache l'ultime vers {@code aim} ; faux si la forme est fermee, en recharge, ou le lanceur deja engage. */
    public static boolean start(LivingEntity caster, Vec3 aim, float damage) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive() || TimeStop.isFrozen(caster)
                || ShadowCombat.busy(caster)) return false;
        Component refusal = Forms.is(caster, NachtForms.FOUR) ? null : Forms.refusal(caster, NachtForms.FOUR);
        if (refusal != null) {
            if (caster instanceof ServerPlayer player) player.displayClientMessage(refusal.copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        Vec3 toward = aim.subtract(caster.position()).multiply(1, 0, 1);
        float yaw = ShadowCombat.yaw(toward.lengthSqr() < 1 ? ShadowCombat.flatLook(caster) : toward);
        State state = new State(ShadowCombat.ground(level, caster.position()), yaw, damage);
        ACTIVE.computeIfAbsent(level, unused -> new HashMap<>()).put(caster.getUUID(), state);
        broadcast(level, caster.getId(), state, false);
        BCNetwork.sendNear(caster, ShadowFxPacket.clip(caster.getId(), Clip.UNITE_FOUR_DEVILS, RELEASE));
        return true;
    }

    public static boolean active(LivingEntity caster) {
        return !ACTIVE.isEmpty() && ACTIVE.getOrDefault(caster.level(), Map.of()).containsKey(caster.getUUID());
    }

    /** Age de l'ultime en cours, ou -1. */
    public static int age(LivingEntity caster) {
        State state = ACTIVE.getOrDefault(caster.level(), Map.of()).get(caster.getUUID());
        return state == null ? -1 : state.age;
    }

    /** Coupe l'ultime avant son terme (mort, changement de magie) : les clients coupent la cinematique. */
    public static void cancel(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level)) return;
        var states = ACTIVE.get(level);
        State state = states == null ? null : states.remove(caster.getUUID());
        if (state == null) return;
        if (states.isEmpty()) ACTIVE.remove(level);
        broadcast(level, caster.getId(), state, true);
    }

    private static void broadcast(ServerLevel level, int casterId, State state, boolean cancel) {
        var packet = new FourDevilsPacket(casterId, state.origin, state.yaw, cancel);
        for (ServerPlayer player : level.players()) {
            if (player.getId() == casterId || player.distanceToSqr(state.origin) < AUDIENCE * AUDIENCE) BCNetwork.sendTo(player, packet);
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ACTIVE.remove(level);
        SHIELDING.keySet().removeIf(entity -> entity.level() == level);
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
            }
        }
        if (states.isEmpty()) ACTIVE.remove(level);
    }

    private static boolean advance(ServerLevel level, LivingEntity caster, State state, int tick) {
        stand(caster, state);
        if (tick % 5 == 0 && tick < SLASH) {
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(state.origin, state.origin).inflate(SHADOW_RADIUS, 24, SHADOW_RADIUS), e -> ShadowCombat.canHit(caster, e))) {
                if (living.position().distanceToSqr(state.origin) > SHADOW_RADIUS * SHADOW_RADIUS) continue;
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 2, false, false));
            }
        }
        if (tick == MERGE && !Forms.is(caster, NachtForms.FOUR)) Forms.enter(caster, NachtForms.FOUR);
        if (tick >= SLASH && tick < SLASH + FLIGHT) cut(level, caster, state, (tick - SLASH) * SPEED);
        return tick < RELEASE;
    }

    /** Il ne bouge pas de son ombre : le geste est celui du clip. */
    private static void stand(LivingEntity caster, State state) {
        caster.fallDistance = 0;
        if (caster instanceof Player) {
            if (caster.position().distanceToSqr(state.origin) > 9) ShadowCombat.place(caster, state.origin, state.yaw);
            return;
        }
        if (caster instanceof Mob mob) mob.getNavigation().stop();
        caster.setDeltaMovement(0, Math.min(0, caster.getDeltaMovement().y), 0);
        caster.setYRot(state.yaw);
        caster.setYHeadRot(state.yaw);
        caster.setYBodyRot(state.yaw);
    }

    /** Un pas de la lame : tout ce qu'elle croise est tranche une fois, sans esquive possible, et le terrain s'ouvre avec elle. */
    private static void cut(ServerLevel level, LivingEntity caster, State state, double from) {
        Vec3 heading = heading(state.yaw), side = new Vec3(-heading.z, 0, heading.x);
        double to = Math.min(LENGTH, from + SPEED);
        Vec3 start = state.origin.add(heading.scale(Math.max(2, from))), end = state.origin.add(heading.scale(to));
        AABB area = new AABB(start, end).inflate(HALF_WIDTH + 2, 16, HALF_WIDTH + 2);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area, e -> ShadowCombat.canHit(caster, e))) {
            Vec3 gap = living.position().subtract(state.origin);
            double ahead = gap.dot(heading);
            if (ahead < from - 1.5 || ahead > to + .5 || Math.abs(gap.dot(side)) > HALF_WIDTH || !state.cut.add(living.getUUID())) continue;
            float power = SpellUtil.powerFactor(caster);
            CombatEvasion.unavoidable(() -> ShadowCombat.strike(caster, living, Math.min(state.damage, DAMAGE_CAP / power), Technique.FOUR_DEVILS));
            living.setDeltaMovement(heading.scale(1.2).add(0, .5, 0));
            living.hurtMarked = true;
        }
        if (Destruction.allowed(level, caster)) carve(level, caster, state, heading, side, from, to);
    }

    /**
     * Terrain ouvert par un pas de la lame. Elle passe a l'horizontale, au niveau de ses pieds : arbres, murs et
     * collines sont rases au-dessus ; au centre, une tranchee suit le coup. {@link Destruction#slice} recoit la ligne de
     * coupe de chaque colonne, comme les terrasses de {@code DevilKingGravity}.
     */
    private static void carve(ServerLevel level, LivingEntity caster, State state, Vec3 heading, Vec3 side, double from, double to) {
        double scale = ShadowCombat.destruction(), half = HALF_WIDTH * Math.min(1, scale);
        if (scale <= 0) return;
        double resistance = ShadowCombat.resistance();
        int line = Mth.floor(state.origin.y) - 1;
        Vec3 middle = state.origin.add(heading.scale((from + to) / 2));
        int bound = Mth.ceil(half + SPEED);
        for (int x = Mth.floor(middle.x) - bound; x <= middle.x + bound; x++) {
            for (int z = Mth.floor(middle.z) - bound; z <= middle.z + bound; z++) {
                double dx = x + .5 - state.origin.x, dz = z + .5 - state.origin.z;
                double ahead = dx * heading.x + dz * heading.z, across = Math.abs(dx * side.x + dz * side.z);
                if (ahead < Math.max(2, from) || ahead >= to || across > half || !level.hasChunk(x >> 4, z >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                boolean covered = top > line + SHEAR_HEIGHT;
                double edge = across / (TRENCH_HALF * scale);
                int depth = edge >= 1 ? 0 : (int) Math.round(TRENCH_DEPTH * scale * Math.sqrt(1 - edge * edge)
                        * Math.min(1, (LENGTH - ahead) / 12));
                int floor = (covered ? line : Math.min(line, top)) + 1 - depth;
                if (!covered && top < floor) continue;
                Vec3 column = new Vec3(x + .5, (covered ? floor : top) + 1, z + .5);
                Destruction.slice(level, caster, column, column, 0, covered ? 0 : top - floor, covered ? SHEAR_HEIGHT + depth : 3, resistance);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- boucliers

    /** Boucliers debout autour de lui, de 0 a {@link #SHIELDS} ; 0 hors de la forme. */
    public static int shields(LivingEntity entity) {
        if (!Forms.is(entity, NachtForms.FOUR)) return 0;
        long[] ready = SHIELDING.get(entity);
        if (ready == null) return SHIELDS;
        long now = entity.level().getGameTime();
        int count = 0;
        for (long at : ready) if (now >= at) count++;
        return count;
    }

    static void dropShields(LivingEntity entity) { SHIELDING.remove(entity); }

    /** Pendant l'ultime il encaisse peu ; dans la forme, un bouclier se jette devant chaque coup. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void protect(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (active(entity)) {
            event.setAmount(event.getAmount() * DAMAGE_TAKEN);
            return;
        }
        if (event.getSource().getEntity() == null || event.getAmount() < 1 || shields(entity) == 0) return;
        long[] ready = SHIELDING.computeIfAbsent(entity, unused -> new long[SHIELDS]);
        long now = entity.level().getGameTime();
        for (int i = 0; i < SHIELDS; i++) {
            if (now < ready[i]) continue;
            ready[i] = now + SHIELD_TICKS;
            Vec3 chest = entity.getBoundingBox().getCenter();
            ShadowCombat.fx(entity, Shape.SHIELD, chest, event.getSource().getEntity().getBoundingBox().getCenter(), 1, SHIELD_TICKS, i);
            SpellUtil.sound((ServerLevel) entity.level(), chest, SoundEvents.SHIELD_BLOCK, 1.2f, .7f);
            if (event.getAmount() <= SHIELD_STRENGTH) event.setCanceled(true);
            else event.setAmount(event.getAmount() - SHIELD_STRENGTH);
            return;
        }
    }
}
