package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.config.BCConfig.Attack;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeOffense;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Chrono Stasis Grigora → Accélération inverse (先見 puis renvoi) — ch. 143-144, ep. 92-93.
 *
 * <p>Un seul sort en deux temps, maintien puis relachement de la touche de lancement :</p>
 * <ul>
 *   <li><b>maintien</b> : posture de prevision. Tout projectile hostile qui entre dans la portee est
 *       arrete net et garde sa sphere de Chrono Stasis modelisee accrochee a lui ; les orbes de temps
 *       hostiles en vol sont figes aussi ; un attaquant au corps a corps est fige et son coup annule
 *       (voir {@code TimeEvents.onAttack}) ;</li>
 *   <li><b>relachement</b> : accélération inverse. Tout ce qui a ete attrape repart vers le point vise
 *       beaucoup plus vite et explose a l'impact, et Julius ajoute sa propre salve d'orbes inverses.</li>
 * </ul>
 */
public class GrigoraReturnSpell extends Spell {
    public static final String TAG_POWER = "bcAccelPower";
    public static final String TAG_BY = "bcAccelBy";
    /** Portee de la posture : ce qui entre dedans est attrape. */
    public static final double RANGE = 8.0;
    /** Duree du gel d'une prise : elle tient jusqu'au relachement. */
    public static final int CATCH_HOLD_TICKS = 300;
    public static final int MELEE_FREEZE_TICKS = 30;
    public static final float MELEE_MANA_COST = 5f;
    public static final double GATHER_RANGE = 20;
    /** Marge de posture apres la fin de la charge utile, pour ne pas la fermer sous les doigts du joueur. */
    private static final int STANCE_GRACE = 40;

    public GrigoraReturnSpell(Builder b) { super(b); }

    @Override
    public float baseDamage() { return TimeOffense.baseDamage(Attack.BARRAGE); }

    @Override
    public NpcUse npcUse() { return new NpcUse(NpcRole.COUNTER, 0, 34); }

    /** Ouvre la posture : cadran de Grigora au sol, le temps autour de Julius est sous surveillance. */
    @Override
    public void startCharge(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        int window = maxChargeTicks() + STANCE_GRACE;
        TimeState.of(caster.getUUID()).grigoraUntil = level.getGameTime() + window;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.GRIGORA_DIAL, caster.getX(), caster.getY(), caster.getZ(),
                (float) RANGE - 1.5f, window).attachTo(caster, 0.05f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_RESONATE, 0.6f, 1.2f);
        SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), caster.position().add(0, 0.1, 0), RANGE, 48, 0);
    }

    /** Pendant le maintien : on attrape tout ce qui arrive et la pression monte. */
    @Override
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        TimeState state = TimeState.of(caster.getUUID());
        state.grigoraUntil = Math.max(state.grigoraUntil, level.getGameTime() + 2);
        catchIncoming(caster);
        TimeOffense.freezeShots(caster, RANGE, 40);
        if (caster.tickCount % 3 == 0) {
            double radius = RANGE * (0.45 + 0.55 * ctx.charge());
            SpellUtil.ring(level, ModParticles.CHRONO_STREAK.get(), caster.position().add(0, 0.12, 0), radius,
                    14 + (int) (ctx.charge() * 20), 0.02);
        }
        if (caster.tickCount % 12 == 0) {
            SpellUtil.sound(level, caster.position(), SoundEvents.NOTE_BLOCK_CHIME.value(),
                    0.45f, 1.1f + 0.8f * ctx.charge());
        }
    }

    /** Arrete net les projectiles hostiles qui entrent dans la posture. */
    public static void catchIncoming(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        Vec3 center = caster.getBoundingBox().getCenter();
        for (Entity entity : level.getEntities(caster, caster.getBoundingBox().inflate(RANGE),
                e -> e instanceof Projectile)) {
            Projectile shot = (Projectile) entity;
            if (shot.getOwner() == caster || TimeStop.isFrozen(shot)) continue;
            Vec3 velocity = shot.getDeltaMovement();
            if (velocity.lengthSqr() < 0.01) continue;
            // Prevision : seules les attaques qui viennent vers Julius sont saisies.
            if (velocity.normalize().dot(center.subtract(shot.position()).normalize()) < 0.3) continue;
            catchProjectile(caster, shot);
        }
    }

    /** Fige un projectile et laisse la sphere modelisee accrochee a lui jusqu'au renvoi. */
    public static void catchProjectile(ServerPlayer caster, Projectile shot) {
        ServerLevel level = caster.serverLevel();
        if (TimeStop.freeze(shot, CATCH_HOLD_TICKS, caster) <= 0) return;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE, shot.getX(), shot.getY(), shot.getZ(),
                0.6f, CATCH_HOLD_TICKS).attachTo(shot, 0.1f);
        SpellUtil.sound(level, shot.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1f, 1.8f);
        ManaCapability.get(caster).ifPresent(data -> data.addStoredTime(2));
    }

    /** Relachement : accélération inverse de tout ce qui a ete attrape, plus la salve de Julius. */
    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        TimeState state = TimeState.of(caster.getUUID());
        state.grigoraUntil = 0;

        Vec3 origin = caster.position();
        List<TimeStop.Frozen> projectiles = TimeStop.frozenProjectiles(level, origin, GATHER_RANGE).stream()
                .filter(frozen -> caster.getUUID().equals(frozen.by)).toList();
        List<TimeStop.Frozen> living = TimeStop.frozenLiving(level, origin, GATHER_RANGE).stream()
                .filter(frozen -> caster.getUUID().equals(frozen.by)).toList();

        Entity aimed = SpellUtil.raycastEntity(caster, 64, e -> e instanceof LivingEntity && !TimeStop.isFrozen(e));
        Vec3 target = aimed != null ? aimed.getBoundingBox().getCenter() : SpellUtil.aimPoint(caster, 64);
        float charge = ctx.charge();
        int caught = projectiles.size() + living.size();
        float speed = 2.8f + 2.6f * charge + Math.min(1.6f, 0.2f * caught);
        float explosion = 1.3f + 1.8f * charge + ctx.level() * 0.02f;

        for (TimeStop.Frozen frozen : projectiles) {
            Projectile shot = (Projectile) frozen.entity;
            // La sphere eclate au depart : le projectile repart libre, sans effet qui le suit.
            TimeStop.shatter(shot);
            Vec3 direction = target.subtract(shot.position()).normalize();
            shot.setOwner(caster);
            shot.setDeltaMovement(direction.scale(speed));
            shot.hasImpulse = true;
            if (shot instanceof AbstractArrow arrow) {
                arrow.setBaseDamage(arrow.getBaseDamage() * (1.6 + charge) + scaledDamage(ctx) * 0.2);
                arrow.setCritArrow(true);
                arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            } else if (shot instanceof AbstractHurtingProjectile hurting) {
                double acceleration = 0.1 * (1.6 + charge);
                hurting.xPower = direction.x * acceleration;
                hurting.yPower = direction.y * acceleration;
                hurting.zPower = direction.z * acceleration;
            }
            CompoundTag tag = shot.getPersistentData();
            tag.putFloat(TAG_POWER, explosion);
            tag.putUUID(TAG_BY, caster.getUUID());
            ChronoStasisSpell.beam(level, shot.position(), shot.position().add(direction.scale(4)));
        }

        // [ADAPTATION] Les creatures figees par Julius partent aussi, portees par le temps rendu.
        for (TimeStop.Frozen frozen : living) {
            LivingEntity entity = (LivingEntity) frozen.entity;
            TimeStop.shatter(entity);
            Vec3 direction = target.subtract(entity.position()).normalize();
            entity.setDeltaMovement(direction.x * (1.8 + charge), 0.45 + 0.35 * charge, direction.z * (1.8 + charge));
            entity.hurtMarked = true;
            SpellUtil.hurt(entity, caster, scaledDamage(ctx), id());
            level.sendParticles(ModParticles.TIME_STREAK.get(), entity.getX(), entity.getY(0.5), entity.getZ(),
                    14, 0.3, 0.3, 0.3, 0.2);
        }

        // La salve inverse de Julius : le sort frappe meme quand il n'a rien attrape.
        TimeOffense.cast(caster, Attack.BARRAGE, scaledDamage(ctx) * (0.55f + 0.45f * charge));

        SpellUtil.sound(level, caster.position(), SoundEvents.TRIDENT_RIPTIDE_3, 1.2f, 1.45f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_BLOCK, 0.9f, 1.4f);
        SpellUtil.screenFx(level, caster.position(), 20, 1.6f + charge, 10, 0.18f, caught > 0 ? 3 : 0);
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.CAST_CIRCLE,
                caster.getX(), caster.getY() + 1.1, caster.getZ(), 1.2f + charge, 16);
        return true;
    }

    /**
     * PNJ : le contre. Julius intercepte les projectiles tout seul (voir JuliusBossEntity) ; ce sort
     * les renvoie accélérés. Sans prise, il laisse la place a un autre sort.
     */
    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        if (!caster.hasLineOfSight(target)) return false;
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 aim = target.getBoundingBox().getCenter();
        boolean returned = false;
        for (Projectile shot : level.getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(12),
                candidate -> {
                    TimeStop.Frozen frozen = TimeStop.get(candidate);
                    return frozen != null && caster.getUUID().equals(frozen.by)
                            && candidate.getOwner() instanceof LivingEntity owner && caster.mayFight(owner)
                            && level.clip(new net.minecraft.world.level.ClipContext(candidate.position(), aim,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER,
                            net.minecraft.world.level.ClipContext.Fluid.NONE, caster))
                            .getType() == net.minecraft.world.phys.HitResult.Type.MISS;
                })) {
            TimeStop.shatter(shot);
            Vec3 direction = aim.subtract(shot.position()).normalize();
            shot.setOwner(caster);
            shot.setDeltaMovement(direction.scale(2.9));
            shot.hasImpulse = true;
            if (shot instanceof AbstractArrow arrow) {
                arrow.setBaseDamage(arrow.getBaseDamage() * 1.9);
                arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            } else if (shot instanceof AbstractHurtingProjectile hurting) {
                hurting.xPower = direction.x * .15;
                hurting.yPower = direction.y * .15;
                hurting.zPower = direction.z * .15;
            }
            shot.getPersistentData().putFloat(TAG_POWER, BCGameRules.destructionAllowed(level) ? 1.7f : 1.2f);
            returned = true;
        }
        if (!returned) return false;
        if (caster instanceof JuliusBossEntity julius) julius.storeTime(4);
        SpellUtil.sound(level, caster.position(), SoundEvents.TRIDENT_RIPTIDE_3, 1f, 1.5f);
        return true;
    }
}
