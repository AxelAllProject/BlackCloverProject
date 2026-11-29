package com.blackclover.mod.combat;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.SpellUtil;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class CombatEffects {
    private static final DustParticleOptions FIST_SPARK = new DustParticleOptions(new Vector3f(1f, .66f, .29f), 1.1f);
    private static final DustParticleOptions BLADE_EDGE = new DustParticleOptions(new Vector3f(.86f, .98f, 1), .76f);
    private static final DustParticleOptions BLADE_TRAIL = new DustParticleOptions(new Vector3f(.27f, .78f, 1), 1.37f);
    private static final double[] ARC_WIDTHS = {1.05, .98, .76, 1.50, .10};
    private static final double[] ARC_SLOPES = {-.64, -.52, -1.08, .04, 0};
    private static final DustParticleOptions SHOCKWAVE = new DustParticleOptions(new Vector3f(1f, .9f, .68f), 1f);

    private CombatEffects() {}

    static void swing(LivingEntity player, CombatStyle style, int step) {
        boolean sword = style == CombatStyle.SWORD;
        SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.PLAYER_ATTACK_SWEEP,
                sword ? .79f : .47f, step == 4 ? 0.62f : (sword ? 1.15f : 1.48f) + .08f * step);
        if (sword && step == 4) SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.IRON_GOLEM_ATTACK, .58f, 1.24f);
    }

    static void trace(LivingEntity player, CombatStyle style, int step, Vec3 forward, double reach) {
        double intensity = BCConfig.COMBAT_EFFECTS.get();
        if (style != CombatStyle.SWORD || intensity <= 0) return;
        Vec3 right = new Vec3(forward.z, 0, -forward.x);
        boolean plunging = step == 4;
        Vec3 origin = player.position().add(0, plunging ? 1.48 : 1.18, 0);
        double tilt = ARC_SLOPES[step] * (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1);
        // Le rayon du sillage garde le tranchant proche du joueur même si la portée des hits est modifiée.
        double radius = Math.min(2.75, reach * .76);
        int segments = Math.max(5, (int) Math.round((step >= 3 ? 25 : 17) * intensity));
        ServerLevel level = (ServerLevel) player.level();
        for (int i = 0; i <= segments; i++) {
            double path = 2.0 * i / segments - 1;
            double angle = path * ARC_WIDTHS[step];
            Vec3 outward = forward.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
            double forwardRadius = plunging ? radius * Math.cos(path * .85) : radius;
            double height = plunging ? 1.70 * Math.sin(path * .85) : tilt * path;
            Vec3 point = origin.add(outward.scale(forwardRadius)).add(0, height, 0);
            level.sendParticles(BLADE_EDGE, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            if (i > 0 && i < segments) {
                Vec3 inner = point.subtract(outward.scale(.12 + .22 * (1 - path * path))).add(0, -.06, 0);
                level.sendParticles(BLADE_TRAIL, inner.x, inner.y, inner.z, 1, 0, 0, 0, 0);
            }
        }
    }

    static void hit(LivingEntity player, LivingEntity target, CombatStyle style, boolean finisher) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 center = target.position().add(0, Math.min(1.2, target.getBbHeight() * 0.65), 0);
        SpellUtil.sound(level, center, SoundEvents.PLAYER_ATTACK_STRONG, finisher ? 1.45f : 0.93f, finisher ? 0.58f : 1.07f);
        boolean sword = style == CombatStyle.SWORD;
        SpellUtil.sound(level, center, finisher ? SoundEvents.GENERIC_EXPLODE : sword ? SoundEvents.IRON_GOLEM_HURT : SoundEvents.CHAIN_HIT,
                finisher ? 0.84f : 0.45f, finisher ? 1.48f : sword ? 1.43f : 0.75f);
        double intensity = BCConfig.COMBAT_EFFECTS.get();
        int sparks = (int) Math.round((finisher ? 26 : 10) * intensity);
        if (sparks > 0) {
            level.sendParticles(sword ? BLADE_EDGE : FIST_SPARK, center.x, center.y, center.z, sparks, .19, .22, .19, .16);
            level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, sparks / 2 + 1, .14, .17, .14, .24);
        }
        if (finisher && intensity > 0) {
            Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
            Vec3 right = new Vec3(forward.z, 0, -forward.x);
            int segments = Math.max(4, (int) Math.round(20 * intensity));
            for (int i = 0; i < segments; i++) {
                double angle = Math.PI * 2 * i / segments;
                Vec3 outward = right.scale(Math.cos(angle)).add(0, Math.sin(angle), 0);
                Vec3 point = center.add(outward.scale(.45));
                level.sendParticles(ParticleTypes.POOF, point.x, point.y, point.z, 0, outward.x, outward.y, outward.z, .24);
                Vec3 edge = center.add(outward.scale(1.12));
                level.sendParticles(sword ? BLADE_EDGE : SHOCKWAVE, edge.x, edge.y, edge.z, 1, 0, 0, 0, 0);
            }
        }
    }
}
