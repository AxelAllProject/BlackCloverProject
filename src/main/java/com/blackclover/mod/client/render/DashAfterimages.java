package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.DashFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Images remanentes des dashs. Le modele deja en place est repose aux transformations relevees par
 * {@link DashFx} trois et six ticks plus tot, puis rendu en translucide avec un fondu.
 *
 * <p>Rendu apres les entites, hors du chemin de rendu de l'entite elle-meme : la trainee reste visible
 * quand un autre rendu prend la main sur l'entite. Les entites rendues par GeckoLib (Julius, Patry)
 * n'exposent pas de modele humanoide et sont ignorees.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DashAfterimages {
    private static final int[] LAGS = {DashFx.FIRST_LAG, DashFx.SECOND_LAG};

    private static final List<Posted> POSTED = new ArrayList<>();

    private DashAfterimages() {}

    /** Pose une image remanente teintee, fixe dans le monde, qui s'efface en {@code life} ticks. */
    public static void post(LivingEntity entity, Vec3 at, int color, int life, float alpha) {
        float[] limbs = CombatClient.lastPose(entity);
        POSTED.add(new Posted(entity, new DashFx.Snapshot(at.x, at.y, at.z, entity.yBodyRot, entity.yHeadRot,
                entity.getXRot(), limbs == null ? null : limbs.clone()), color, entity.level().getGameTime(), life, alpha));
        if (POSTED.size() > 48) POSTED.remove(0);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partialTick = event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living.isInvisible()) continue;
            if (firstPerson && living == mc.getCameraEntity()) continue;
            // L'image remanente serait celle du skin, que le modele de Yami remplace.
            if (living instanceof Player player && (YamiPlayerRenderer.replaces(player) || LuciferoPlayerRenderer.replaces(player)
                    || CharacterPlayerRenderer.model(player) != null)) continue;
            float alpha = DashFx.afterimageAlpha(living);
            if (alpha <= .02f) continue;
            draw(mc, living, alpha, partialTick, camera, event.getPoseStack(), buffers);
        }
        float time = mc.level.getGameTime() + partialTick;
        POSTED.removeIf(image -> image.entity.level() != mc.level || time - image.start >= image.life);
        for (Posted image : POSTED) {
            if (firstPerson && image.entity == mc.getCameraEntity()) continue;
            float fade = image.alpha * (1 - (time - image.start) / image.life);
            drawGhosts(mc, image.entity, new DashFx.Snapshot[]{image.snapshot}, fade, image.color, partialTick, camera,
                    event.getPoseStack(), buffers);
        }
    }

    private static void draw(Minecraft mc, LivingEntity entity, float alpha, float partialTick, Vec3 camera,
                             PoseStack pose, MultiBufferSource.BufferSource buffers) {
        DashFx.Snapshot[] ghosts = {DashFx.ghost(entity, LAGS[0]), DashFx.ghost(entity, LAGS[1])};
        drawGhosts(mc, entity, ghosts, alpha, 0xFFFFFF, partialTick, camera, pose, buffers);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void drawGhosts(Minecraft mc, LivingEntity entity, DashFx.Snapshot[] ghosts, float alpha, int color,
                                   float partialTick, Vec3 camera, PoseStack pose, MultiBufferSource.BufferSource buffers) {
        if (!(mc.getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer renderer)) return;
        EntityModel model = renderer.getModel();
        if (model == null) return;
        RenderType type = RenderType.entityTranslucent(renderer.getTextureLocation(entity));
        VertexConsumer consumer = buffers.getBuffer(type);
        int light = LightTexture.pack(Math.max(4, entity.level().getBrightness(
                net.minecraft.world.level.LightLayer.BLOCK, entity.blockPosition())),
                entity.level().getBrightness(net.minecraft.world.level.LightLayer.SKY, entity.blockPosition()));
        float scale = entity instanceof Player ? .9375f : 1;
        boolean drawn = false;
        for (int i = 0; i < ghosts.length; i++) {
            DashFx.Snapshot ghost = ghosts[i];
            if (ghost == null) continue;
            model.attackTime = entity.getAttackAnim(partialTick);
            model.riding = entity.isPassenger();
            model.young = entity.isBaby();
            // La pose memorisee de ce tick-la remplace celle de l'image courante : les membres suivent la trainee.
            CombatClient.ghostPose(ghost.pose());
            try {
                model.setupAnim(entity, entity.walkAnimation.position(partialTick),
                        entity.walkAnimation.speed(partialTick), entity.tickCount + partialTick,
                        ghost.headYaw() - ghost.bodyYaw(), ghost.pitch());
            } finally {
                CombatClient.ghostPose(null);
            }
            pose.pushPose();
            pose.translate(ghost.x() - camera.x, ghost.y() - camera.y, ghost.z() - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(180 - ghost.bodyYaw()));
            pose.scale(-scale, -scale, scale);
            pose.translate(0, -1.501f, 0);
            model.renderToBuffer(pose, consumer, light, OverlayTexture.NO_OVERLAY,
                    (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha * (i == 0 ? 1 : .5f));
            pose.popPose();
            drawn = true;
        }
        if (drawn) buffers.endBatch(type);
    }

    private record Posted(LivingEntity entity, DashFx.Snapshot snapshot, int color, long start, int life, float alpha) {}
}
