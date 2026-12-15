package com.blackclover.mod.client;

import com.blackclover.mod.magic.light.LightForm;
import com.blackclover.mod.network.LightFxPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class LightFx {
    /** Or de la magie {@code #FFD65A} et ivoire chaud {@code #FFF1C9} (palette de 05-references). */
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, .839f, .353f), 1.06f);
    private static final DustParticleOptions WHITE = new DustParticleOptions(new Vector3f(1, .945f, .788f), .70f);

    private LightFx() {}

    public static void play(LightFxPacket effect) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) return;
        // Les volumes Blender portent l'effet ; il ne reste ici que des etincelles d'accent a l'impact.
        if (LightTechniqueFx.receive(effect)) {
            accent(effect);
            return;
        }
        int quality = switch (minecraft.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
        Vec3 start = effect.start();
        Vec3 end = effect.end();
        Vec3 delta = end.subtract(start);
        Vec3 axis = delta.normalize();
        Vec3 side = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(axis);
        float size = Mth.clamp(effect.size(), .05f, 20f);
        switch (effect.shape()) {
            case ORB, RING, IMPACT -> {
                int count = (effect.shape() == LightFxPacket.Shape.RING ? 40 : 30) / quality;
                for (int i = 0; i < count; i++) {
                    double y = 1 - 2 * (i + .5) / count;
                    double radius = Math.sqrt(1 - y * y);
                    double angle = i * 2.399963;
                    if (effect.shape() == LightFxPacket.Shape.RING) {
                        angle = i * Math.PI * 2 / count;
                        y = 0;
                        radius = 1;
                    }
                    Vec3 outward = new Vec3(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
                    dust(start.add(outward.scale(size)), (i & 1) == 0 ? WHITE : GOLD);
                    if (effect.shape() == LightFxPacket.Shape.IMPACT && (i & 3) == 0) {
                        minecraft.level.addParticle(ParticleTypes.END_ROD, start.x, start.y, start.z,
                                outward.x * .24, outward.y * .24, outward.z * .24);
                    }
                }
            }
            case BLADE -> {
                for (int i = 0; i <= 10; i += quality) {
                    double t = i / 10d;
                    Vec3 point = start.lerp(end, t);
                    double taper = size * Math.sin(Math.PI * t) * (1 - .55 * t);
                    dust(point, WHITE);
                    dust(point.add(side.scale(taper)), GOLD);
                    dust(point.subtract(side.scale(taper)), GOLD);
                }
                Vec3 hilt = start.lerp(end, .22);
                dust(hilt.add(up.scale(size * 1.5)), WHITE);
                dust(hilt.subtract(up.scale(size * 1.5)), WHITE);
            }
            case RAY, TRAIL -> {
                int count = Math.max(2, Mth.clamp((int) (delta.length() * 3), 2, 72) / quality);
                for (int i = 0; i <= count; i++) {
                    Vec3 point = start.lerp(end, i / (double) count);
                    dust(point, WHITE);
                    double angle = i * 2.399963;
                    Vec3 rim = side.scale(Math.cos(angle) * size).add(up.scale(Math.sin(angle) * size));
                    dust(point.add(rim), GOLD);
                    if (size > .6f) dust(point.subtract(rim), GOLD);
                }
            }
        }
    }

    private static void accent(LightFxPacket effect) {
        if (effect.shape() != LightFxPacket.Shape.IMPACT) return;
        var minecraft = Minecraft.getInstance();
        int count = switch (minecraft.options.particles().get()) {
            case ALL -> 8;
            case DECREASED -> 4;
            case MINIMAL -> 0;
        };
        Vec3 at = effect.start();
        boolean dark = effect.look() == LightForm.DARK;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.399963;
            double y = 1 - 2 * (i + .5) / count;
            double radius = Math.sqrt(1 - y * y);
            // Elfe noir : surtout des eclats noirs, une etincelle claire sur quatre.
            minecraft.level.addParticle(dark && i % 4 != 0 ? ParticleTypes.SQUID_INK : ParticleTypes.END_ROD, at.x, at.y, at.z,
                    Math.cos(angle) * radius * .26, Math.abs(y) * .26, Math.sin(angle) * radius * .26);
        }
    }

    private static void dust(Vec3 point, DustParticleOptions color) {
        var level = Minecraft.getInstance().level;
        level.addParticle(color, point.x, point.y, point.z, 0, 0, 0);
    }
}
