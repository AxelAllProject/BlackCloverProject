package com.blackclover.mod.client;

import com.blackclover.mod.network.CombatImpactPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class CombatImpactFx {
    private static final DustParticleOptions AMBER = new DustParticleOptions(new Vector3f(1f, .67f, .31f), .96f);
    private static final DustParticleOptions STEEL = new DustParticleOptions(new Vector3f(.73f, .90f, 1f), .82f);

    private CombatImpactFx() {}

    public static void play(CombatImpactPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 center = packet.center();
        if (packet.decisive()) ImpactBurstFx.trigger(center, packet.yaw(), packet.floor(), packet.sword());
        double cameraDistance = mc.player.distanceToSqr(center);
        double quality = switch (mc.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> .55;
            case MINIMAL -> 0;
        };
        if (cameraDistance > 36 * 36 || quality == 0) return;
        if (cameraDistance > 18 * 18) quality *= .5;
        double intensity = Mth.clamp(packet.density(), 0, 20) * .1 * quality;
        int sparks = Math.min(24, (int) Math.round((packet.heavy() ? 18 : 8) * intensity));
        var color = packet.sword() ? STEEL : AMBER;
        for (int i = 0; i < sparks; i++) {
            Vec3 jitter = new Vec3(mc.level.random.nextGaussian(), mc.level.random.nextGaussian(),
                    mc.level.random.nextGaussian()).scale(.17);
            Vec3 point = center.add(jitter);
            mc.level.addParticle((i & 3) == 0 ? ParticleTypes.CRIT : color,
                    point.x, point.y, point.z, jitter.x, .09 + jitter.y * .4, jitter.z);
        }
        if (!packet.heavy() || sparks == 0) return;

        Vec3 forward = Vec3.directionFromRotation(0, packet.yaw());
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        int nodes = Mth.clamp((int) Math.round(13 * intensity), 4, 18);
        for (int i = 0; i < nodes; i++) {
            double angle = Math.PI * 2 * i / nodes;
            Vec3 outward = side.scale(Math.cos(angle)).add(0, Math.sin(angle), 0);
            Vec3 point = center.add(outward.scale(1.08));
            mc.level.addParticle(color, point.x, point.y, point.z, 0, 0, 0);
            if ((i & 1) == 0) {
                Vec3 inner = center.add(outward.scale(.47));
                mc.level.addParticle(ParticleTypes.POOF, inner.x, inner.y, inner.z,
                        outward.x * .17, outward.y * .17, outward.z * .17);
            }
        }
    }
}
