package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.client.event.RenderHandEvent;

import java.util.List;

/** Draws the charged sphere from the animated arm model rather than the player's eye position. */
public final class TimeHandOrbLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public TimeHandOrbLayer(PlayerRenderer renderer) { super(renderer); }

    private static List<TimeEffectEntity> activeOrbs(AbstractClientPlayer player) {
        if (player.isSpectator() || player.isInvisible()) return List.of();
        return player.level().getEntitiesOfClass(TimeEffectEntity.class, player.getBoundingBox().inflate(1.5),
                orb -> orb.isHeldOrb() && orb.attachedId() == player.getId());
    }

    private static InteractionHand hand(TimeEffectEntity orb) {
        return orb.kind() == TimeEffectEntity.Kind.HELD_MAIN_ORB ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    private static HumanoidArm arm(AbstractClientPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
        for (TimeEffectEntity orb : activeOrbs(player)) {
            pose.pushPose();
            getParentModel().translateToHand(arm(player, hand(orb)), pose);
            pose.translate(0, 0.49, -0.20);
            draw(orb, pose, buffers, partialTick, 1f);
            pose.popPose();
        }
    }

    public static void renderFirstPerson(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        for (TimeEffectEntity orb : activeOrbs(mc.player)) {
            if (hand(orb) != event.getHand()) continue;
            if (!(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerRenderer renderer)) return;
            event.setCanceled(true);
            HumanoidArm arm = arm(mc.player, event.getHand());
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            // Match the normal first person arm transform, raised slightly to show the palm and the charge.
            pose.translate(side * 0.58, -0.40 - event.getEquipProgress() * 0.15, -0.76);
            pose.mulPose(Axis.YP.rotationDegrees(side * 45));
            pose.translate(-side, 3.6, 3.5);
            pose.mulPose(Axis.ZP.rotationDegrees(side * 120));
            pose.mulPose(Axis.XP.rotationDegrees(200));
            pose.mulPose(Axis.YP.rotationDegrees(side * -135));
            pose.translate(side * 5.6, 0, 0);
            if (arm == HumanoidArm.RIGHT) renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), mc.player);
            else renderer.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), mc.player);
            renderer.getModel().translateToHand(arm, pose);
            pose.translate(0, 0.67, -0.22);
            draw(orb, pose, event.getMultiBufferSource(), event.getPartialTick(), 0.72f);
            pose.popPose();
            return;
        }
    }

    private static void draw(TimeEffectEntity orb, PoseStack pose, MultiBufferSource buffers, float partialTick, float scale) {
        float growth = 0.42f + orb.progress(partialTick) * 0.58f;
        TimeOrbModel.HELD.render(pose, buffers, scale * orb.radius() * growth, 1f);
    }
}
