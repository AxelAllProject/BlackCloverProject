package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.client.VolumeMesh;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.item.ModItems;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Trainee de lame : un voile translucide et court qui suit la lame, plus un fin liseré a la pointe.
 *
 * Chaque image de rendu releve la base et la pointe de la lame tenue ; le voile relie les releves des
 * {@link #LIFE} derniers ticks, de la pointe jusqu'a {@link #BAND} de la lame, et s'efface vers la queue.
 * Il ne dessine plus tout le geste : il suit l'epee (GUIDE_04, « Effets de previsualisation »).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class SwordBladeTrail {
    /** Duree de vie d'un releve, en ticks : la trainee couvre a peine le dernier mouvement. */
    private static final float LIFE = 1.5f;
    /** Part de la lame couverte par le voile, depuis la pointe. */
    private static final double BAND = .38;
    /** Largeur du liseré de pointe, en part de la lame. */
    private static final double EDGE = .05;
    private static final float VEIL_ALPHA = .26f, EDGE_ALPHA = .7f;
    private static final int VEIL = 0xDBEBFF, EDGE_COLOR = 0xFFFFFF;
    /** Distance minimale de la pointe entre deux releves, en blocs : en dessous, la lame est immobile. */
    private static final double STILL = .02;
    private static final Map<LivingEntity, Deque<Sample>> TRAILS = new WeakHashMap<>();

    private SwordBladeTrail() {}

    @SubscribeEvent
    public static void thirdPerson(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!(event.getRenderer().getModel() instanceof CombatPlayerModel<?> model) || entity.isInvisible()) return;
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        float delta = event.getPartialTick();
        ItemStack sword = entity.getMainHandItem();
        Phase phase = phase(entity, sword, delta);
        if (phase == null) return;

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
        Blade blade = blade(mc, entity, sword, pose, left);
        Vec3 origin = entity.getPosition(delta);
        record(entity, phase, blade.base.add(origin), blade.tip.add(origin), delta);
    }

    static void firstPerson(Minecraft mc, LivingEntity entity, ItemStack sword, PoseStack pose,
                            boolean left, CombatClient.Frame frame) {
        if (!active(frame)) return;
        var camera = mc.gameRenderer.getMainCamera();
        Blade blade = blade(mc, entity, sword, pose, left);
        record(entity, new Phase(frame.step(), frame.progress()), fromView(blade.base, camera),
                fromView(blade.tip, camera), mc.getFrameTime());
    }

    /** Coup de melee a l'epee, ou eclair du degainage et retour en garde du katana. */
    private static Phase phase(LivingEntity entity, ItemStack sword, float delta) {
        CombatClient.Frame frame = CombatClient.frame(entity, delta);
        if (frame != null) {
            if (frame.style() != CombatStyle.SWORD || !frame.style().matches(sword)) return null;
            CombatAnimations.Clip clip = CombatAnimations.clip(frame.style(), frame.step());
            return clip != null && clip.baked() && active(frame) ? new Phase(frame.step(), frame.progress()) : null;
        }
        if (!sword.is(ModItems.YAMI_KATANA.get())) return null;
        DarkPoses.Frame pose = DarkPoses.frame(entity, delta);
        if (pose == null || pose.blend() < .75f || !enabled()) return null;
        // Repere au milieu du clip : l'eclair du degainage, l'arrivee du retour en garde.
        return switch (pose.clip()) {
            case "katana_draw" -> pose.progress() >= .3f && pose.progress() <= .62f ? new Phase(-1, pose.progress()) : null;
            case "katana_ready" -> pose.progress() >= .2f && pose.progress() <= .6f ? new Phase(-2, pose.progress()) : null;
            default -> null;
        };
    }

    private static Vec3 fromView(Vec3 point, net.minecraft.client.Camera camera) {
        Vector3f world = new Vector3f((float) -point.x, (float) point.y, (float) -point.z).rotate(camera.rotation());
        return camera.getPosition().add(world.x, world.y, world.z);
    }

    private static Blade blade(Minecraft mc, LivingEntity entity, ItemStack item, PoseStack pose, boolean left) {
        ItemDisplayContext context = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        var model = mc.getItemRenderer().getModel(item, entity.level(), entity, entity.getId());
        pose.pushPose();
        try {
            model.applyTransform(context, pose, left);
            return new Blade(point(pose, -.17f), point(pose, .44f));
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
        // L'Assaut enchaine quatre coups : la trainee couvre tout l'enchainement.
        boolean assault = frame.step() == CombatAction.ASSAULT.slot();
        float start = assault ? .27f : .33f;
        float end = assault ? .94f : frame.step() == CombatAction.PROJECTION.slot() ? .78f : .71f;
        return frame.progress() >= start && frame.progress() <= end && frame.blend() > .75f && enabled();
    }

    private static boolean enabled() {
        return BCConfig.COMBAT_EFFECTS.get() > 0 && !Minecraft.getInstance().isPaused();
    }

    /** Ajoute un releve ; un nouveau coup repart d'une trainee vide. */
    private static void record(LivingEntity entity, Phase phase, Vec3 base, Vec3 tip, float delta) {
        Deque<Sample> trail = TRAILS.computeIfAbsent(entity, unused -> new ArrayDeque<>());
        float time = entity.level().getGameTime() + delta;
        Sample last = trail.peekLast();
        if (last != null && (last.step != phase.step || phase.progress < last.progress || time - last.time > LIFE)) {
            trail.clear();
            last = null;
        }
        if (last != null && last.tip.distanceToSqr(tip) < STILL * STILL) return;
        trail.addLast(new Sample(base, tip, time, phase.step, phase.progress));
        if (trail.size() > 48) trail.removeFirst();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || TRAILS.isEmpty()) return;
        float now = mc.level.getGameTime() + event.getPartialTick();
        TRAILS.values().forEach(trail -> trail.removeIf(sample -> now - sample.time > LIFE));
        TRAILS.values().removeIf(Deque::isEmpty);
        if (TRAILS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        float alpha = (float) Mth.clamp(BCConfig.COMBAT_EFFECTS.get(), 0, 1);
        BufferBuilder buffer = VolumeMesh.begin();
        for (Deque<Sample> trail : TRAILS.values()) {
            Sample previous = null;
            for (Sample sample : trail) {
                if (previous != null) {
                    // 1 a la tete, 0 a la queue : le voile s'efface et s'amincit vers l'arriere.
                    float head = 1 - (now - sample.time) / LIFE, tail = 1 - (now - previous.time) / LIFE;
                    band(buffer, pose, camera, previous, sample, tail, head, BAND, VEIL, VEIL_ALPHA * alpha);
                    band(buffer, pose, camera, previous, sample, tail, head, EDGE, EDGE_COLOR, EDGE_ALPHA * alpha);
                }
                previous = sample;
            }
        }
        VolumeMesh.end(buffer);
    }

    /** Bande entre deux releves, de la pointe jusqu'a {@code width} de la lame, opaque a la pointe. */
    private static void band(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Sample a, Sample b, float wa, float wb,
                             double width, int color, float alpha) {
        wa = Math.max(wa, 0);
        wb = Math.max(wb, 0);
        if (wa <= 0 && wb <= 0) return;
        Vec3 a1 = a.tip.lerp(a.base, width * wa), b1 = b.tip.lerp(b.base, width * wb);
        float fa = alpha * wa, fb = alpha * wb;
        vertex(buffer, pose, camera, a.tip, color, fa);
        vertex(buffer, pose, camera, b.tip, color, fb);
        vertex(buffer, pose, camera, b1, color, 0);
        vertex(buffer, pose, camera, a.tip, color, fa);
        vertex(buffer, pose, camera, b1, color, 0);
        vertex(buffer, pose, camera, a1, color, 0);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 at, int color, float alpha) {
        buffer.vertex(pose, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                .color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, Mth.clamp(alpha, 0, 1))
                .endVertex();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TRAILS.clear();
    }

    private record Phase(int step, float progress) {}

    private record Blade(Vec3 base, Vec3 tip) {}

    private record Sample(Vec3 base, Vec3 tip, float time, int step, float progress) {}
}
