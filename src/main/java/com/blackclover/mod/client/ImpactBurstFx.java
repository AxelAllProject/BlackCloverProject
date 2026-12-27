package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Eclat des coups decisifs (coup final, riposte apres parade) : des eclats fins jaillissent du point de contact
 * dans le sens du coup, autour d'un coeur lumineux et d'un anneau de choc, pendant qu'une onde fine court au sol.
 * Tout est en volume et fixe dans le monde, vu de la meme facon par tous les temoins ; rien ne couvre l'ecran.
 * Les volumes sont modelises dans Blender ({@code tools/cinematic/build_combat_fx.py}).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ImpactBurstFx {
    private static final double RANGE = 48;
    private static final int FISTS = 0xFFD7A0;
    private static final int SWORD = 0xCFE6FF;
    private static final VolumeMesh BURST = VolumeMesh.of("impact_burst");
    private static final VolumeMesh WAVE = VolumeMesh.of("impact_wave");
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final List<Ring> RINGS = new ArrayList<>();
    private static final float RING_LIFE = 9;

    private ImpactBurstFx() {}

    /** Eclat au point de contact {@code center}, coup porte vers {@code yaw}, sur le sol {@code floor}. */
    public static void trigger(Vec3 center, float yaw, double floor, boolean sword) {
        Minecraft mc = Minecraft.getInstance();
        if (!BCConfig.IMPACT_FRAMES.get() || mc.level == null) return;
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(center) > RANGE * RANGE) return;
        float spin = mc.level.random.nextFloat() * Mth.TWO_PI;
        BURSTS.add(new Burst(center, Vec3.directionFromRotation(0, yaw), floor, sword ? SWORD : FISTS, spin,
                mc.level.getGameTime() + mc.getFrameTime()));
        if (BURSTS.size() > 16) BURSTS.remove(0);
    }

    /** Anneau d'air horizontal qui s'ouvre en {@code at} jusqu'a {@code radius} blocs : appui d'un bond ou d'une chute. */
    public static void ring(Vec3 at, int color, double radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RINGS.add(new Ring(at, color, radius, mc.level.getGameTime() + mc.getFrameTime()));
        if (RINGS.size() > 24) RINGS.remove(0);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        RINGS.clear();
        BURSTS.clear();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || BURSTS.isEmpty() && RINGS.isEmpty()) return;
        float life = BCConfig.IMPACT_FRAME_TICKS.get() + 2;
        float time = mc.level.getGameTime() + event.getPartialTick();
        BURSTS.removeIf(burst -> time - burst.start > life * 1.5f);
        RINGS.removeIf(ring -> time - ring.start > RING_LIFE);
        if (BURSTS.isEmpty() && RINGS.isEmpty() || !BURST.ready()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        Vec3 vertical = new Vec3(0, 1, 0);
        BufferBuilder buffer = VolumeMesh.begin();
        for (Burst burst : BURSTS) {
            float elapsed = Math.max(0, time - burst.start);
            // L'eclat s'ouvre d'un coup sur le premier tiers, puis s'eteint.
            float age = Mth.clamp(elapsed / life, 0, 1);
            float open = 1 - (float) Math.pow(1 - Mth.clamp(age * 2.5f, 0, 1), 3);
            float alpha = (float) Math.pow(1 - age, 1.5);
            double size = .45 + 1.35 * open;
            Vec3 forward = burst.forward;
            Vec3 right = new Vec3(forward.z, 0, -forward.x);
            Vec3 up = forward.cross(right);
            BURST.draw(buffer, pose, camera, burst.center, right, up, forward, size, size, 0, size,
                    burst.spin + elapsed * .08f, burst.color, alpha);
            // Onde au sol, plus lente, seulement si le coup porte pres du sol.
            if (burst.center.y - burst.floor > 3 || !WAVE.ready()) continue;
            float waveAge = Mth.clamp(elapsed / (life * 1.5f), 0, 1);
            double radius = .4 + 2.2 * (1 - Math.pow(1 - waveAge, 2));
            float waveAlpha = .75f * (float) Math.pow(1 - waveAge, 1.3);
            Vec3 ground = new Vec3(burst.center.x, burst.floor + .06, burst.center.z);
            WAVE.draw(buffer, pose, camera, ground, new Vec3(1, 0, 0), vertical, new Vec3(0, 0, 1), radius, 1,
                    0, radius, 0, burst.color, waveAlpha);
        }
        if (WAVE.ready()) {
            for (Ring ring : RINGS) {
                float age = Mth.clamp((time - ring.start) / RING_LIFE, 0, 1);
                double radius = .3 + (ring.radius - .3) * (1 - Math.pow(1 - age, 2.5));
                WAVE.draw(buffer, pose, camera, ring.at, new Vec3(1, 0, 0), vertical, new Vec3(0, 0, 1), radius, 1,
                        0, radius, 0, ring.color, .85f * (float) Math.pow(1 - age, 1.4));
            }
        }
        VolumeMesh.end(buffer);
    }

    private record Ring(Vec3 at, int color, double radius, float start) {}

    private record Burst(Vec3 center, Vec3 forward, double floor, int color, float spin, float start) {}
}
