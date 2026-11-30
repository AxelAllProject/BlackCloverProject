package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.FlashStepPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rendu du pas eclair : corps masque pendant le trajet, et trait lumineux fixe dans le monde entre le point
 * de depart et celui d'arrivee, qui s'efface en quelques ticks. Le trait est fait de geometrie additive, pas de
 * particules : il reste net et se lit a distance.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class FlashStepFx {
    private static final int LIFE = 9;
    private static final double RANGE = 64;
    private static final Map<Integer, Long> HIDDEN = new HashMap<>();
    private static final List<Streak> STREAKS = new ArrayList<>();

    private FlashStepFx() {}

    public static void receive(FlashStepPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (packet.hide() > 0) HIDDEN.put(packet.entityId(), now + packet.hide());
        if (packet.from().distanceToSqr(packet.to()) >= .25
                && mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(packet.to()) < RANGE * RANGE) {
            STREAKS.add(new Streak(packet.from(), packet.to(), packet.color(), now));
            if (STREAKS.size() > 32) STREAKS.remove(0);
        }
    }

    /** Le corps est masque pendant le trajet d'un pas eclair. */
    public static boolean hidden(Entity entity) {
        Long until = HIDDEN.get(entity.getId());
        return until != null && entity.level().getGameTime() < until;
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (!HIDDEN.isEmpty() && hidden(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        HIDDEN.clear();
        STREAKS.clear();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + event.getPartialTick();
        HIDDEN.values().removeIf(until -> until < mc.level.getGameTime() - 1);
        STREAKS.removeIf(streak -> time - streak.start > LIFE);
        if (STREAKS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Streak streak : STREAKS) {
            float age = (time - streak.start) / LIFE;
            float fade = (float) Math.pow(1 - Mth.clamp(age, 0, 1), 1.6);
            int r = streak.color >> 16 & 255;
            int g = streak.color >> 8 & 255;
            int b = streak.color & 255;
            // Un coeur blanc et large au depart du trait, la couleur de la magie autour, et deux filets de vitesse.
            ribbon(buffer, pose, camera, streak, 0, .9, .34 * fade + .05, r, g, b, (int) (150 * fade));
            ribbon(buffer, pose, camera, streak, 0, .9, .1, 255, 255, 255, (int) (230 * fade));
            ribbon(buffer, pose, camera, streak, .32, 1.25, .035, r, g, b, (int) (170 * fade));
            ribbon(buffer, pose, camera, streak, -.3, .45, .03, r, g, b, (int) (150 * fade));
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * Ruban tourne vers la camera entre les deux points. Il s'affine vers le depart : le trait part d'un fil et
     * s'epaissit la ou le corps reapparait.
     */
    private static void ribbon(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Streak streak, double lateral,
                               double height, double width, int r, int g, int b, int a) {
        if (a <= 2) return;
        Vec3 axis = streak.to.subtract(streak.from);
        Vec3 middle = streak.from.add(axis.scale(.5)).add(0, height, 0);
        Vec3 side = axis.cross(middle.subtract(camera)).normalize();
        if (!Double.isFinite(side.x)) return;
        Vec3 shift = new Vec3(axis.z, 0, -axis.x).normalize().scale(lateral);
        Vec3 start = streak.from.add(0, height, 0).add(shift).subtract(camera);
        Vec3 end = streak.to.add(0, height, 0).add(shift).subtract(camera);
        Vec3 thin = side.scale(width * .15);
        Vec3 thick = side.scale(width);
        vertex(buffer, pose, start.add(thin), r, g, b, 0);
        vertex(buffer, pose, start.subtract(thin), r, g, b, 0);
        vertex(buffer, pose, end.subtract(thick), r, g, b, a);
        vertex(buffer, pose, end.add(thick), r, g, b, a);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f pose, Vec3 p, int r, int g, int b, int a) {
        buffer.vertex(pose, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }

    private record Streak(Vec3 from, Vec3 to, int color, long start) {}
}
