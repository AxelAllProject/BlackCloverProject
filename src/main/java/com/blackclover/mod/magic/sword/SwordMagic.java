package com.blackclover.mod.magic.sword;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

public final class SwordMagic extends MagicAttribute {
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1f, .77f, .28f), 1.35f);
    private static final DustParticleOptions IVORY = new DustParticleOptions(new Vector3f(1f, .96f, .77f), .92f);
    private static final double CRESCENT_RANGE = 24;
    private static final double CROWN_RADIUS = 5.5;
    /** Resistance maximale des blocs entailles par la Magie d'Epee. */
    private static final double SWORD_RESISTANCE = 7.0;

    public SwordMagic() {
        super(ResourceLocation.fromNamespaceAndPath("blackclover", "sword"), 0xE9CD85, 4);
        setSpells(List.of(new Crescent(), new Crown()));
    }

    @Override
    public boolean offeredToPlayers() { return false; }

    private static final class Crescent extends Spell {
        Crescent() { super(builder("dawn_crescent").mana(24).cooldown(47)); }

        @Override public NpcUse npcUse() { return new NpcUse(NpcRole.RANGED, 3.2, CRESCENT_RANGE); }
        @Override public float baseDamage() { return 16; }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            if (!(SpellUtil.raycastEntity(caster, CRESCENT_RANGE, e -> e instanceof LivingEntity living
                    && canHit(caster, living)) instanceof LivingEntity target)) return false;
            drawCrescent(caster, target);
            SpellUtil.hurt(target, caster, scaledDamage(context), id());
            return true;
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            if (caster.distanceToSqr(target) > CRESCENT_RANGE * CRESCENT_RANGE || !canHit(caster, target)
                    || !caster.hasLineOfSight(target)) return false;
            drawCrescent(caster, target);
            target.hurt(caster.damageSources().indirectMagic(caster, caster), baseDamage());
            return true;
        }
    }

    private static final class Crown extends Spell {
        Crown() { super(builder("crown_of_blades").mana(46).cooldown(105)); }

        @Override public NpcUse npcUse() { return new NpcUse(NpcRole.AREA, 0, CROWN_RADIUS); }
        @Override public float baseDamage() { return 23; }

        @Override
        public boolean cast(ServerPlayer caster, SpellContext context) {
            List<LivingEntity> enemies = nearby(caster);
            if (enemies.isEmpty()) return false;
            drawCrown(caster);
            for (LivingEntity target : enemies) {
                if (SpellUtil.hurt(target, caster, scaledDamage(context), id())) repel(caster, target);
            }
            return true;
        }

        @Override
        public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
            if (caster.distanceToSqr(target) > CROWN_RADIUS * CROWN_RADIUS || !canHit(caster, target)
                    || !caster.hasLineOfSight(target)) return false;
            drawCrown(caster);
            for (LivingEntity enemy : nearby(caster)) {
                if (enemy.hurt(caster.damageSources().indirectMagic(caster, caster), baseDamage())) repel(caster, enemy);
            }
            return true;
        }
    }

    private static boolean canHit(LivingEntity caster, LivingEntity target) {
        return target != caster && target.isAlive() && target.isAttackable() && !target.isSpectator()
                && !caster.isAlliedTo(target)
                && (!(caster instanceof RpgNpcEntity npc) || npc.mayFight(target))
                && (!(caster instanceof Player player) || !(target instanceof Player other) || player.canHarmPlayer(other));
    }

    private static List<LivingEntity> nearby(LivingEntity caster) {
        return caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(CROWN_RADIUS),
                target -> canHit(caster, target) && target.distanceToSqr(caster) <= CROWN_RADIUS * CROWN_RADIUS
                        && caster.hasLineOfSight(target));
    }

    private static void repel(LivingEntity caster, LivingEntity target) {
        Vec3 delta = caster.position().subtract(target.position());
        target.knockback(.75, delta.x, delta.z);
        target.hurtMarked = true;
    }

    private static void drawCrescent(LivingEntity caster, LivingEntity target) {
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 end = target.getBoundingBox().getCenter();
        Vec3 start = caster.position().add(0, caster.getBbHeight() * .69, 0);
        Vec3 side = end.subtract(start).multiply(1, 0, 1).normalize().yRot((float) (Math.PI / 2));
        for (int i = 0; i <= 16; i++) {
            double t = i / 16d;
            Vec3 point = start.lerp(end, t).add(side.scale(Math.sin(t * Math.PI) * .57));
            level.sendParticles(IVORY, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            if (i % 2 == 0) level.sendParticles(GOLD, point.x, point.y + .21, point.z, 2, .08, .10, .08, .025);
        }
        level.sendParticles(ParticleTypes.CRIT, end.x, end.y, end.z, 12, .2, .3, .2, .1);
        // La lame entaille le decor sur toute la trajectoire du croissant.
        Destruction.trench(level, caster, start, end, 1.6, 1.6, SWORD_RESISTANCE);
        SpellUtil.sound(level, start, SoundEvents.TRIDENT_THROW, .9f, 1.6f);
        SpellUtil.sound(level, end, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.18f);
        SpellUtil.screenFx(level, end, 16, .9f, 6, .08f, 0);
    }

    private static void drawCrown(LivingEntity caster) {
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 pivot = caster.position().add(0, .20, 0);
        SpellUtil.ring(level, GOLD, pivot, CROWN_RADIUS, 28, 0);
        SpellUtil.ring(level, IVORY, pivot.add(0, .5, 0), CROWN_RADIUS * .61, 20, 0);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            Vec3 edge = pivot.add(Math.cos(angle) * 3.6, .8, Math.sin(angle) * 3.6);
            level.sendParticles(ParticleTypes.END_ROD, edge.x, edge.y, edge.z, 4, .2, .65, .2, .085);
        }
        // La couronne souffle le sol autour de Licht.
        Destruction.crater(level, caster, BlockPos.containing(pivot.x, pivot.y, pivot.z),
                CROWN_RADIUS * BCConfig.DESTRUCTION_SCALE.get(), 2 * BCConfig.DESTRUCTION_SCALE.get(), SWORD_RESISTANCE);
        SpellUtil.sound(level, pivot, SoundEvents.TRIDENT_RIPTIDE_2, 1.15f, 1.38f);
        SpellUtil.sound(level, pivot, SoundEvents.BEACON_POWER_SELECT, .85f, 1.5f);
        SpellUtil.screenFx(level, pivot, 22, 1.9f, 9, .14f, 3);
    }
}
