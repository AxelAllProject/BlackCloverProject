package com.blackclover.mod.combat;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CombatImpactPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

final class CombatEffects {
    private CombatEffects() {}

    static void swing(LivingEntity player, CombatStyle style, int step) {
        boolean sword = style == CombatStyle.SWORD;
        SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.PLAYER_ATTACK_SWEEP,
                sword ? .79f : .47f, step == 4 ? 0.62f : (sword ? 1.15f : 1.48f) + .08f * step);
        if (sword && step == 4) SpellUtil.sound((ServerLevel) player.level(), player.position(), SoundEvents.IRON_GOLEM_ATTACK, .58f, 1.24f);
    }

    static void hit(LivingEntity player, LivingEntity target, CombatStyle style, boolean finisher, int barrageContact) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 center = target.position().add(0, Math.min(1.2, target.getBbHeight() * 0.65), 0);
        float pitch = finisher ? .58f : barrageContact >= 0 ? 1.02f + .13f * barrageContact : 1.07f;
        SpellUtil.sound(level, center, SoundEvents.PLAYER_ATTACK_STRONG, finisher ? 1.45f : .93f, pitch);
        boolean sword = style == CombatStyle.SWORD;
        SpellUtil.sound(level, center, finisher ? SoundEvents.GENERIC_EXPLODE : sword ? SoundEvents.IRON_GOLEM_HURT : SoundEvents.CHAIN_HIT,
                finisher ? 0.84f : 0.45f, finisher ? 1.48f : sword ? 1.43f : 0.75f);
        if (finisher && player instanceof RpgNpcEntity && target instanceof RpgNpcEntity) {
            SpellUtil.screenFx(level, center, 12, .8f, 5, 0, 0);
        }
        int density = (int) Math.round(BCConfig.COMBAT_EFFECTS.get() * 10);
        if (density > 0) {
            var point = new PacketDistributor.TargetPoint(center.x, center.y, center.z, 36, level.dimension());
            BCNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> point),
                    new CombatImpactPacket(center, player.getYRot(), sword, finisher, density));
        }
    }
}
