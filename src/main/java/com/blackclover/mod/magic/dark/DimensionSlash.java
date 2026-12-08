package com.blackclover.mod.magic.dark;

import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.dark.DimensionTimeline.Slice;
import com.blackclover.mod.magic.time.TimeOffense;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.DimensionPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.blackclover.mod.magic.dark.DimensionTimeline.*;

/**
 * Autorite serveur de l'ultime de Yami, la Taillade dimensionnelle des tenebres. Le minutage vient de
 * {@link DimensionTimeline} ; ce fichier n'en tire que ce qui compte pour le jeu : entrave de la cible, coupe
 * qui file dans le sol, coup inesquivable sur la cible, coupes secondaires et destruction verticale. Tout le
 * spectacle est client ({@code client.dimension}), declenche par un seul {@link DimensionPacket}.
 */
final class DimensionSlash {
    /** Les joueurs a cette distance de Yami ou de la cible recoivent la cinematique. */
    private static final double AUDIENCE = 160;
    /** Resistance maximale des blocs tranches : la pierre, le bois, les briques ; pas l'obsidienne. */
    private static final double RESISTANCE = 12;
    /** Entrave de la cible : lenteur reposee tant que la coupe ne l'a pas atteinte. */
    private static final int BIND_LEVEL = 6;
    /** Degats relatifs de la coupe principale et des coupes secondaires sur les autres etres. */
    private static final float PATH_SHARE = .5f, SLICE_SHARE = .3f;
    /** Cone d'aide a la visee, en cosinus (environ 7 degres). */
    private static final double AIM_CONE = .9925;

    private final long seed;
    private final Vec3 origin;
    private final Vec3 aim;
    private final Vec3 heading;
    private final double scale;
    private final float damage;
    private final int targetId;
    private final UUID target;
    private final List<Slice> slices;
    private final Set<UUID> struck = new HashSet<>();
    private double cut = LEAD;

    private DimensionSlash(long seed, Vec3 origin, Vec3 aim, double scale, float damage, LivingEntity target) {
        this.seed = seed;
        this.origin = origin;
        this.aim = aim;
        this.heading = heading(origin, aim);
        this.scale = scale;
        this.damage = damage;
        this.targetId = target.getId();
        this.target = target.getUUID();
        this.slices = DimensionTimeline.slices(seed, origin, aim, scale);
    }

    /**
     * Cible verrouillee : l'etre vise par le reticule jusqu'a {@link DimensionTimeline#REACH} blocs, sinon le
     * plus proche de l'axe de visee dans un cone etroit, toujours en vue. Null : rien a trancher.
     */
    static LivingEntity lock(ServerLevel level, ServerPlayer caster) {
        Entity aimed = SpellUtil.raycastEntity(caster, REACH, entity -> entity instanceof LivingEntity living
                && targetable(caster, living));
        if (aimed instanceof LivingEntity living) return living;
        Vec3 eyes = caster.getEyePosition();
        Vec3 look = caster.getLookAngle();
        double reach = REACH * SpellUtil.rangeFactor(caster);
        LivingEntity best = null;
        double bestDot = AIM_CONE;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach),
                living -> targetable(caster, living))) {
            Vec3 to = living.getBoundingBox().getCenter().subtract(eyes);
            double distance = to.length();
            if (distance > reach || distance < 1e-3) continue;
            double dot = to.dot(look) / distance;
            if (dot > bestDot && caster.hasLineOfSight(living)) {
                bestDot = dot;
                best = living;
            }
        }
        return best;
    }

    /**
     * Cible d'un PNJ : la sienne, si elle est touchable, a {@link DimensionTimeline#REACH} blocs et en vue. Null :
     * l'ultime est refuse.
     */
    static LivingEntity lock(ServerLevel level, LivingEntity caster, LivingEntity target) {
        if (target == null || target.level() != level || !targetable(caster, target)
                || caster.distanceTo(target) > REACH || !caster.hasLineOfSight(target)) return null;
        return target;
    }

    private static boolean targetable(LivingEntity caster, LivingEntity living) {
        return living != caster && living.isAlive() && !living.isSpectator() && living.isAttackable()
                && TimeOffense.canHit(caster, living);
    }

    static DimensionSlash start(ServerLevel level, LivingEntity caster, LivingEntity target, float damage) {
        double scale = BCConfig.DARK_DIMENSION_SCALE.get();
        var slash = new DimensionSlash(level.random.nextLong(), caster.position(), target.position(), scale, damage, target);
        slash.broadcast(level, caster, false);
        return slash;
    }

    private void broadcast(ServerLevel level, LivingEntity caster, boolean cancel) {
        var packet = new DimensionPacket(caster.getId(), targetId, origin, aim, (float) scale, seed, cancel);
        for (ServerPlayer player : level.players()) {
            if (player == caster || player.distanceToSqr(aim) < AUDIENCE * AUDIENCE
                    || player.distanceToSqr(origin) < AUDIENCE * AUDIENCE) BCNetwork.sendTo(player, packet);
        }
    }

    /** Avance d'un tick. Renvoie false quand Yami est rendu a lui-meme. */
    boolean tick(ServerLevel level, LivingEntity caster, int tick, String spell) {
        caster.fallDistance = 0;
        caster.setDeltaMovement(0, Math.min(0, caster.getDeltaMovement().y), 0);
        LivingEntity bound = target(level);
        if (bound != null && tick <= IMPACT + 4) bind(bound, tick);
        if (tick > SPLIT && tick <= RUN_END) advance(level, caster, tick, spell);
        if (tick == IMPACT) strike(level, caster, bound, spell);
        for (Slice slice : slices) {
            if (slice.tick() == tick) slice(level, caster, slice, spell);
        }
        return tick < RELEASE;
    }

    private LivingEntity target(ServerLevel level) {
        Entity entity = level.getEntity(target);
        return entity instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    /**
     * La cible est prise dans les tenebres : presque immobile jusqu'a la coupe. Un etre non joueur est fixe par le
     * serveur ; un joueur garde sa visee mais ne peut plus courir, et le coup ne s'esquive pas de toute facon.
     */
    private static void bind(LivingEntity bound, int tick) {
        if (tick % 4 == 0) {
            bound.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, BIND_LEVEL, false, false, false));
        }
        if (!(bound instanceof Player)) {
            bound.setDeltaMovement(0, Math.min(0, bound.getDeltaMovement().y), 0);
            bound.hurtMarked = true;
        }
    }

    /** Le front de la coupe avance : il tranche le terrain et blesse les etres qu'il traverse. */
    private void advance(ServerLevel level, LivingEntity caster, int tick, String spell) {
        double front = front(tick, origin, aim, scale);
        if (front <= cut) return;
        Vec3 from = origin.add(heading.scale(cut));
        Vec3 to = origin.add(heading.scale(front));
        cut = front;
        if (Destruction.allowed(level, caster)) {
            Destruction.slice(level, caster, from, to, CUT_HALF, CUT_BELOW * scale, CUT_ABOVE * scale, RESISTANCE);
        }
        for (LivingEntity living : along(level, caster, from, to, CUT_HALF + .9, CUT_ABOVE * scale)) {
            if (living.getUUID().equals(target) || !struck.add(living.getUUID())) continue;
            DarkCombat.hurt(caster, living, damage * PATH_SHARE, spell);
        }
    }

    /**
     * La coupe atteint la cible : le coup ne s'esquive pas (ni parade, ni esquive, ni pas de cote), et traverse
     * les murs comme la coupe elle-meme. Un puits s'ouvre sous elle.
     */
    private void strike(ServerLevel level, LivingEntity caster, LivingEntity bound, String spell) {
        Vec3 at = bound != null ? bound.position() : aim;
        if (bound != null) {
            CombatEvasion.unavoidable(() -> {
                bound.invulnerableTime = 0;
                DarkCombat.hurt(caster, bound, damage, spell);
            });
            bound.setDeltaMovement(bound.getDeltaMovement().add(0, .35, 0));
            bound.hurtMarked = true;
            struck.add(bound.getUUID());
        }
        SpellUtil.screenFx(level, at, 64, 3.2f, 18, .35f, 6, 0xFFFFFF);
        if (Destruction.allowed(level, caster)) {
            double shaft = SHAFT * scale;
            Destruction.burst(level, caster, BlockPos.containing(at.x, ground(level, at), at.z), shaft,
                    SHAFT_DEPTH * scale, RESISTANCE, Math.max(1, shaft / 3));
        }
    }

    private void slice(ServerLevel level, LivingEntity caster, Slice slice, String spell) {
        Vec3 from = slice.from(aim.y), to = slice.to(aim.y);
        if (Destruction.allowed(level, caster)) {
            Destruction.slice(level, caster, from, to, slice.half(), SLICE_BELOW * scale, SLICE_ABOVE * scale, RESISTANCE);
        }
        for (LivingEntity living : along(level, caster, from, to, slice.half() + .9, SLICE_ABOVE * scale)) {
            if (living.getUUID().equals(target) || !struck.add(living.getUUID())) continue;
            DarkCombat.hurt(caster, living, damage * SLICE_SHARE, spell);
        }
    }

    /** Etres touchables a moins de {@code half} blocs (a l'horizontale) du segment, dans la hauteur de la coupe. */
    private List<LivingEntity> along(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 to, double half, double above) {
        AABB box = new AABB(from.x, aim.y - 12, from.z, to.x, aim.y + above, to.z).inflate(half + 1, 0, half + 1);
        Vec3 axis = new Vec3(to.x - from.x, 0, to.z - from.z);
        double length = axis.length();
        Vec3 dir = length < 1e-4 ? heading : axis.scale(1 / length);
        return level.getEntitiesOfClass(LivingEntity.class, box, living -> {
            if (!targetable(caster, living)) return false;
            Vec3 rel = new Vec3(living.getX() - from.x, 0, living.getZ() - from.z);
            double t = rel.dot(dir);
            if (t < -half || t > length + half) return false;
            double side = Math.abs(rel.x * dir.z - rel.z * dir.x);
            return side <= half + living.getBbWidth() / 2;
        });
    }

    private static double ground(ServerLevel level, Vec3 at) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at).getX(), BlockPos.containing(at).getZ());
        if (y <= level.getMinBuildHeight() || y > at.y + 2) {
            var hit = level.clip(new ClipContext(at.add(0, 1, 0), at.add(0, -24, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, null));
            return hit.getType() == HitResult.Type.MISS ? at.y : hit.getLocation().y;
        }
        return y;
    }

    /** Fin du sort avant son terme (mort, gel, changement de magie) : les clients coupent la cinematique. */
    void cancel(ServerLevel level, LivingEntity caster) {
        broadcast(level, caster, true);
    }

    /** Yami a quitte le monde : seuls les clients restent a prevenir. */
    void abandon(ServerLevel level) {
        var packet = new DimensionPacket(-1, targetId, origin, aim, (float) scale, seed, true);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(aim) < AUDIENCE * AUDIENCE || player.distanceToSqr(origin) < AUDIENCE * AUDIENCE) {
                BCNetwork.sendTo(player, packet);
            }
        }
    }

    UUID target() { return target; }

    long seed() { return seed; }
}
