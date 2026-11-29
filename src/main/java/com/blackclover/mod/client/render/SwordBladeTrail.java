package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.config.BCConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class SwordBladeTrail {
    private static final DustParticleOptions EDGE = new DustParticleOptions(new Vector3f(.91f, .98f, 1), .62f);
    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(.58f, .81f, .97f), .84f);
    private static final Map<LivingEntity, TrailPoint> LAST = new WeakHashMap<>();

    private SwordBladeTrail() {}

    @SubscribeEvent
    public static void thirdPerson(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!(event.getRenderer().getModel() instanceof CombatPlayerModel<?> model) || entity.isInvisible()) return;
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        float delta = event.getPartialTick();
        CombatClient.Frame frame = CombatClient.frame(entity, delta);
        ItemStack sword = entity.getMainHandItem();
        if (frame == null || frame.style() != CombatStyle.SWORD || !frame.style().matches(sword)) return;
        CombatAnimations.Clip clip = CombatAnimations.clip(frame.style(), frame.step());
        if (clip == null || !clip.baked() || !active(frame)) return;

        // Reproduce the humanoid and held-item transforms using the already posed arm.
        HumanoidArm hand = entity.getMainArm();
        boolean left = hand == HumanoidArm.LEFT;
        PoseStack pose = new PoseStack();
        float bodyYaw = Mth.rotLerp(delta, entity.yBodyRotO, entity.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));
        pose.scale(-1, -1, 1);
        if (entity instanceof AbstractClientPlayer) pose.scale(.9375f, .9375f, .9375f);
        pose.translate(0, -1.501, 0);
        model.translateToHand(hand, pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate((left ? -1 : 1) / 16f, .125, -.625);
        TrailPoint blade = blade(mc, entity, sword, pose, left, frame);
        Vec3 origin = entity.getPosition(delta);
        submit(entity, blade.offset(origin));
    }

    static void firstPerson(Minecraft mc, LivingEntity entity, ItemStack sword, PoseStack pose,
                            boolean left, CombatClient.Frame frame) {
        if (!active(frame)) return;
        var camera = mc.gameRenderer.getMainCamera();
        TrailPoint blade = blade(mc, entity, sword, pose, left, frame);
        submit(entity, new TrailPoint(
                fromView(blade.base(), camera), fromView(blade.tip(), camera), blade.step(), blade.progress()));
    }

    private static Vec3 fromView(Vec3 point, net.minecraft.client.Camera camera) {
        Vector3f world = new Vector3f((float) -point.x, (float) point.y, (float) -point.z).rotate(camera.rotation());
        return camera.getPosition().add(world.x, world.y, world.z);
    }

    private static TrailPoint blade(Minecraft mc, LivingEntity entity, ItemStack item, PoseStack pose,
                                    boolean left, CombatClient.Frame frame) {
        ItemDisplayContext context = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        var model = mc.getItemRenderer().getModel(item, entity.level(), entity, entity.getId());
        pose.pushPose();
        try {
            model.applyTransform(context, pose, left);
            return new TrailPoint(point(pose, -.17f), point(pose, .44f), frame.step(), frame.progress());
        } finally {
            pose.popPose();
        }
    }

    // The vanilla sprite runs from the hilt at the lower left towards the upper right.
    private static Vec3 point(PoseStack pose, float axis) {
        Vector3f position = pose.last().pose().transformPosition(axis, axis, 0, new Vector3f());
        return new Vec3(position.x, position.y, position.z);
    }

    private static boolean active(CombatClient.Frame frame) {
        if (frame.step() == CombatAction.GUARD.slot() || CombatAction.isReaction(frame.step())) return false;
        boolean barrage = frame.step() == CombatAction.BARRAGE.slot();
        float start = frame.step() == 2 || barrage ? .27f : .33f;
        float end = barrage ? .94f : frame.step() >= 3 ? .78f : .71f;
        return frame.progress() >= start && frame.progress() <= end && frame.blend() > .75f
                && BCConfig.COMBAT_EFFECTS.get() > 0 && !Minecraft.getInstance().isPaused();
    }

    private static void submit(LivingEntity entity, TrailPoint current) {
        TrailPoint previous = LAST.get(entity);
        if (previous != null && current.step() == previous.step()
                && current.progress() >= previous.progress() && current.progress() - previous.progress() <= .40f) {
            double distance = previous.tip().distanceTo(current.tip());
            if (distance < .092) return;
            if (distance < 3.0) {
                double intensity = BCConfig.COMBAT_EFFECTS.get();
                int samples = Mth.clamp((int) Math.ceil(distance * 6 * Math.sqrt(intensity)), 1, 6);
                for (int i = 1; i <= samples; i++) {
                    double t = (double) i / samples;
                    Vec3 tip = previous.tip().lerp(current.tip(), t);
                    Vec3 base = previous.base().lerp(current.base(), t);
                    dust(EDGE, tip, current.step() == 4 ? 6 : 4);
                    dust(TRAIL, tip.lerp(base, current.step() == 4 ? .42 : .25), current.step() == 4 ? 6 : 3);
                    if (current.step() == 4 && (i & 1) == 0) dust(TRAIL, tip.lerp(base, .65), 4);
                }
            }
        }
        LAST.put(entity, current);
    }

    private static void dust(DustParticleOptions color, Vec3 position, int lifetime) {
        Minecraft mc = Minecraft.getInstance();
        ParticleStatus particles = mc.options.particles().get();
        if (particles == ParticleStatus.MINIMAL || position.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 1024) return;
        var effect = mc.particleEngine.createParticle(color, position.x, position.y, position.z, 0, 0, 0);
        if (effect != null) effect.setLifetime(particles == ParticleStatus.DECREASED ? Math.max(2, lifetime - 2) : lifetime);
    }

    private record TrailPoint(Vec3 base, Vec3 tip, int step, float progress) {
        TrailPoint offset(Vec3 origin) {
            return new TrailPoint(base.add(origin), tip.add(origin), step, progress);
        }
    }
}
