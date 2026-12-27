package com.blackclover.mod.combat;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CombatImpactPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

final class CombatEffects {
    private CombatEffects() {}

    /** Intensite de secousse indexee sur le poids du coup plutot que fixe. */
    static float shake(float weight) {
        return (float) Mth.lerp(weight, BCConfig.COMBAT_SHAKE_LIGHT.get(), BCConfig.COMBAT_SHAKE_HEAVY.get());
    }

    /**
     * Charge visible avant une attaque lourde de PNJ : souffle de preparation puis etincelles de plus en
     * plus denses devant le buste. Aucun paquet dedie, les particules et le son partent du serveur.
     */
    static void telegraph(LivingEntity entity, CombatAction action, int elapsed, int total) {
        ServerLevel level = (ServerLevel) entity.level();
        if (elapsed <= 0) {
            SpellUtil.sound(level, entity.position(), SoundEvents.PLAYER_ATTACK_SWEEP, .52f,
                    action == CombatAction.ASSAULT ? .74f : .58f);
        }
        double density = BCConfig.COMBAT_EFFECTS.get();
        if (density <= 0) return;
        float ramp = (elapsed + 1f) / Math.max(1, total);
        int count = Math.max(1, (int) Math.round((1 + 2 * ramp) * density));
        Vec3 forward = Vec3.directionFromRotation(0, entity.getYRot());
        Vec3 focus = entity.position().add(0, entity.getBbHeight() * .62, 0).add(forward.scale(.55));
        level.sendParticles(ParticleTypes.CRIT, focus.x, focus.y, focus.z, count,
                .26 - .12 * ramp, .26 - .12 * ramp, .26 - .12 * ramp, .01 + .04 * ramp);
        if (elapsed % 2 == 0) {
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, focus.x, focus.y, focus.z,
                    Math.max(1, count / 2), .3, .3, .3, 0);
        }
    }

    /**
     * Clash : etincelles entre les deux combattants, basse marquee et pause d'ecran pour les temoins.
     * Le silence qui suit vient de l'absence de son de contact, aucun coup n'ayant porte.
     */
    static void clash(LivingEntity first, LivingEntity second, float weight) {
        ServerLevel level = (ServerLevel) first.level();
        Vec3 center = first.position().add(second.position()).scale(.5)
                .add(0, Math.min(1.3, first.getBbHeight() * .62), 0);
        SpellUtil.sound(level, center, SoundEvents.ANVIL_LAND, .62f, 1.68f);
        SpellUtil.sound(level, center, SoundEvents.IRON_GOLEM_DAMAGE, .72f, 1.42f);
        int density = (int) Math.round(18 * BCConfig.COMBAT_EFFECTS.get());
        if (density > 0) {
            level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, density, .22, .22, .22, .34);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, center.x, center.y, center.z,
                    Math.max(1, density / 2), .3, .3, .3, .12);
        }
        SpellUtil.screenFx(level, center, 16, shake(weight), 6, 0, BCConfig.CLASH_HITSTOP.get());
    }

    /** Parade parfaite : claquement sec et gerbe d'etincelles devant le pareur. */
    static void parry(LivingEntity defender, Vec3 from) {
        ServerLevel level = (ServerLevel) defender.level();
        Vec3 center = defender.position().add(0, Math.min(1.25, defender.getBbHeight() * .62), 0);
        if (from != null) {
            Vec3 incoming = from.subtract(defender.position()).multiply(1, 0, 1);
            if (incoming.lengthSqr() > 1.0e-4) center = center.add(incoming.normalize().scale(.5));
        }
        SpellUtil.sound(level, center, SoundEvents.SHIELD_BLOCK, 1f, .78f);
        SpellUtil.sound(level, center, SoundEvents.AMETHYST_BLOCK_CHIME, .74f, 1.72f);
        int density = (int) Math.round(12 * BCConfig.COMBAT_EFFECTS.get());
        if (density > 0) {
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, center.x, center.y, center.z, density, .18, .18, .18, .2);
        }
        if (defender instanceof net.minecraft.server.level.ServerPlayer player) {
            SpellUtil.screenFx(player, shake(1) * .5f, 5, 0, 2);
        }
    }

    /** Corps rabattu au sol : l'eclat d'impact au ras du sol et un choc sourd. */
    static void slam(LivingEntity victim) {
        ServerLevel level = (ServerLevel) victim.level();
        Vec3 at = victim.position().add(0, .3, 0);
        SpellUtil.sound(level, at, SoundEvents.GENERIC_EXPLODE, .8f, 1.25f);
        SpellUtil.screenFx(level, at, 14, shake(1) * .6f, 6, 0, 0);
        var point = new PacketDistributor.TargetPoint(at.x, at.y, at.z, 48, level.dimension());
        BCNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point),
                new CombatImpactPacket(at, victim.getYRot(), true, true, 14, true, victim.getY()));
    }

    static void swing(LivingEntity player, CombatStyle style, int step) {
        boolean sword = style == CombatStyle.SWORD;
        SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.PLAYER_ATTACK_SWEEP,
                sword ? .79f : .47f, step == 4 ? 0.62f : (sword ? 1.15f : 1.48f) + .08f * step);
        if (sword && step == 4) SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.IRON_GOLEM_ATTACK, .58f, 1.24f);
    }

    static void hit(LivingEntity player, LivingEntity target, CombatStyle style, boolean finisher, int barrageContact,
                    float weight, boolean decisive) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 center = target.position().add(0, Math.min(1.2, target.getBbHeight() * 0.65), 0);
        float pitch = finisher ? .58f : barrageContact >= 0 ? 1.02f + .13f * barrageContact : 1.07f;
        SpellUtil.sound(level, center, SoundEvents.PLAYER_ATTACK_STRONG, finisher ? 1.45f : .93f, pitch);
        boolean sword = style == CombatStyle.SWORD;
        SpellUtil.sound(level, center, finisher ? SoundEvents.GENERIC_EXPLODE : sword ? SoundEvents.IRON_GOLEM_HURT : SoundEvents.CHAIN_HIT,
                finisher ? 0.84f : 0.45f, finisher ? 1.48f : sword ? 1.43f : 0.75f);
        if (finisher && player instanceof RpgNpcEntity && target instanceof RpgNpcEntity) {
            SpellUtil.screenFx(level, center, 12, shake(weight) * .36f, 5, 0, 0);
        }
        int density = (int) Math.round(BCConfig.COMBAT_EFFECTS.get() * 10);
        if (density > 0 || decisive) {
            var point = new PacketDistributor.TargetPoint(center.x, center.y, center.z, 36, level.dimension());
            // Le sol sous les deux combattants porte l'onde de l'eclat d'impact.
            double floor = Math.min(player.getY(), target.getY());
            BCNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point),
                    new CombatImpactPacket(center, player.getYRot(), sword, finisher, density, decisive, floor));
        }
    }
}
