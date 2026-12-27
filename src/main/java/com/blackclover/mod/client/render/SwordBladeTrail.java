package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.CombatColors;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.client.VolumeMesh;
import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.item.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Trainee de lame : un croissant plein qui suit le tranchant, puis se vide en quelques ticks.
 *
 * Chaque image de rendu releve la base et la pointe de la lame tenue. Le croissant n'apparait que la ou la pointe
 * file (vitesse mesuree par rapport au corps, pas une fenetre du clip) : l'armement et la pose tenue n'en laissent
 * aucune, et un enchainement comme l'Assaut dessine un arc par coup. Les releves sont relies par une courbe, pour
 * que l'arc reste rond a toute frequence d'image. Les coups forts debordent plus loin que la pointe.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class SwordBladeTrail {
    /** Duree de vie d'un releve, en ticks. */
    private static final float LIFE = 3.4f;
    /** Part de la lame couverte par le voile et par le fil blanc, depuis la pointe. */
    private static final double BAND = .92, EDGE = .16;
    private static final float VEIL_ALPHA = .36f, EDGE_ALPHA = .9f;
    private static final int VEIL = 0xA9CBFF, EDGE_COLOR = 0xFFFFFF;
    /** Depassement de l'arc au-dela de la pointe, en part de la lame : coup normal, coup fort. */
    private static final double OVERSHOOT = .10, HEAVY_OVERSHOOT = .34;
    /** Vitesse de la pointe, en blocs par tick, ou l'arc commence a se voir puis atteint sa pleine opacite. */
    private static final float SLOW = .55f, FAST = 1.35f;
    /** Segments dessines entre deux releves. */
    private static final int SMOOTH = 4;
    /** Distance minimale de la pointe entre deux releves, en blocs : en dessous, la lame est immobile. */
    private static final double STILL = .02;
    private static final Map<LivingEntity, Deque<Sample>> TRAILS = new WeakHashMap<>();
    /** Pointe de chaque lame de rig GeckoLib au repos, en blocs. */
    private static final Map<GeoBone, Vector3f> GEO_TIPS = new WeakHashMap<>();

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
        record(entity, phase, blade.base.add(origin), blade.tip.add(origin), origin, delta);
    }

    /**
     * Personnage GeckoLib : la lame est l'os d'arme du rig, suivi le long de la chaine d'os que {@link GeoCombatPose}
     * vient de poser. Sa pointe est le sommet du modele le plus loin de la poignee.
     */
    static void geo(Entity shown, CombatClient.Frame frame, CombatAnimations.Clip clip, CoreGeoBone weapon, float delta) {
        if (!(shown instanceof LivingEntity entity) || !(weapon instanceof GeoBone bone) || bone.isHidden() || !clip.baked()
                || frame.style() != CombatStyle.SWORD || !active(frame) || entity.isInvisible()) return;
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player && (mc.screen != null || mc.options.getCameraType().isFirstPerson()
                && mc.getCameraEntity() == entity)) return;
        Vector3f tip = GEO_TIPS.computeIfAbsent(bone, SwordBladeTrail::farthest);
        Vector3f hilt = new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()).div(16);
        if (tip.distanceSquared(hilt) < .04f) return;
        Matrix4f pose = new Matrix4f().rotateY((180 - Mth.rotLerp(delta, entity.yBodyRotO, entity.yBodyRot)) * Mth.DEG_TO_RAD);
        chain(pose, bone);
        Vector3f a = pose.transformPosition(hilt, new Vector3f()), b = pose.transformPosition(tip, new Vector3f());
        Vec3 origin = entity.getPosition(delta);
        record(entity, new Phase(frame.step(), frame.progress()), origin.add(a.x, a.y, a.z), origin.add(b.x, b.y, b.z), origin, delta);
    }

    /** Memes transformations que GeckoLib (RenderUtils.prepMatrixForBone), de la racine a l'os. */
    private static void chain(Matrix4f pose, CoreGeoBone bone) {
        if (bone.getParent() != null) chain(pose, bone.getParent());
        float x = bone.getPivotX() / 16, y = bone.getPivotY() / 16, z = bone.getPivotZ() / 16;
        pose.translate(-bone.getPosX() / 16, bone.getPosY() / 16, bone.getPosZ() / 16).translate(x, y, z)
                .rotate(new Quaternionf().rotationZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX()))
                .scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ()).translate(-x, -y, -z);
    }

    private static Vector3f farthest(GeoBone bone) {
        Vector3f pivot = new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()).div(16);
        Vector3f[] best = {new Vector3f(pivot)};
        farthest(bone, new Matrix4f(), pivot, best);
        return best[0];
    }

    private static void farthest(GeoBone bone, Matrix4f pose, Vector3f pivot, Vector3f[] best) {
        for (GeoCube cube : bone.getCubes()) {
            var p = cube.pivot();
            var r = cube.rotation();
            Matrix4f local = new Matrix4f(pose).translate((float) p.x / 16, (float) p.y / 16, (float) p.z / 16)
                    .rotate(new Quaternionf().rotationZYX((float) r.z, (float) r.y, (float) r.x))
                    .translate((float) -p.x / 16, (float) -p.y / 16, (float) -p.z / 16);
            for (var quad : cube.quads()) {
                if (quad == null) continue;
                for (var vertex : quad.vertices()) {
                    Vector3f at = local.transformPosition(vertex.position(), new Vector3f());
                    if (at.distanceSquared(pivot) > best[0].distanceSquared(pivot)) best[0] = at;
                }
            }
        }
        for (GeoBone child : bone.getChildBones()) {
            float x = child.getPivotX() / 16, y = child.getPivotY() / 16, z = child.getPivotZ() / 16;
            var rest = child.getInitialSnapshot();
            Matrix4f local = new Matrix4f(pose);
            if (rest != null) local.translate(x, y, z).rotate(new Quaternionf().rotationZYX(rest.getRotZ(), rest.getRotY(), rest.getRotX()))
                    .translate(-x, -y, -z);
            farthest(child, local, pivot, best);
        }
    }

    static void firstPerson(Minecraft mc, LivingEntity entity, ItemStack sword, PoseStack pose,
                            boolean left, CombatClient.Frame frame) {
        if (!active(frame)) return;
        var camera = mc.gameRenderer.getMainCamera();
        Blade blade = blade(mc, entity, sword, pose, left);
        record(entity, new Phase(frame.step(), frame.progress()), fromView(blade.base, camera),
                fromView(blade.tip, camera), camera.getPosition(), mc.getFrameTime());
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
        return frame.step() != CombatAction.GUARD.slot() && !CombatAction.isReaction(frame.step())
                && CastGesture.at(frame.step()) == null
                && cutting(frame.step(), frame.progress()) && frame.blend() > .75f && enabled();
    }

    /**
     * La lame coupe : du depart de la frappe a la fin de son elan (progression du moteur, .5 au contact). L'armement
     * rapide d'un bond ou d'une vrille ne laisse pas d'arc. L'Assaut enchaine quatre coups : tout ce qui suit le
     * premier depart compte, sauf l'elan du salto, entre la vrille et le renversement.
     */
    private static boolean cutting(int step, float progress) {
        if (step == CombatAction.ASSAULT.slot()) return progress >= .3f && (progress < .705f || progress > .765f);
        if (step == CombatAction.PLUNGE.slot()) return progress >= .32f && progress <= .62f;
        return progress >= (step == 4 ? .36f : .29f) && progress <= .64f;
    }

    /** Coup qui deborde de la lame : rotation, fendant final et enchainements. */
    private static boolean heavy(int step) {
        return step == 3 || step == 4 || step == CombatAction.ASSAULT.slot() || step == CombatAction.PROJECTION.slot()
                || step == CombatAction.PLUNGE.slot();
    }

    private static boolean enabled() {
        return BCConfig.COMBAT_EFFECTS.get() > 0 && !Minecraft.getInstance().isPaused();
    }

    /** Ajoute un releve ; un nouveau coup repart d'une trainee vide. */
    private static void record(LivingEntity entity, Phase phase, Vec3 base, Vec3 tip, Vec3 origin, float delta) {
        Deque<Sample> trail = TRAILS.computeIfAbsent(entity, unused -> new ArrayDeque<>());
        float time = entity.level().getGameTime() + delta;
        Sample last = trail.peekLast();
        // L'arc du coup precedent finit de s'effacer pendant que le suivant s'arme : seul un trou coupe la courbe.
        boolean broken = last == null || time <= last.time || time - last.time > 1;
        if (broken && last != null && time < last.time) trail.clear();
        Vec3 local = tip.subtract(origin);
        if (!broken && last.local.distanceToSqr(local) < STILL * STILL) return;
        float speed = broken ? 0 : (float) last.local.distanceTo(local) / Math.max(.05f, time - last.time);
        float force = Mth.clamp((speed - SLOW) / (FAST - SLOW), 0, 1);
        // Lissee d'une image a l'autre : une image longue ne fait pas clignoter l'arc.
        if (!broken) force = Mth.lerp(.6f, last.force, force);
        double reach = (heavy(phase.step) ? HEAVY_OVERSHOOT : OVERSHOOT) * force;
        trail.addLast(new Sample(base, tip.add(tip.subtract(base).scale(reach)), local, time, force, broken));
        if (trail.size() > 96) trail.removeFirst();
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
        // Voile en melange normal, visible sur un ciel clair ; fil du tranchant en lumiere additive par-dessus.
        BufferBuilder veil = VolumeMesh.begin();
        RenderSystem.defaultBlendFunc();
        TRAILS.forEach((entity, trail) -> ribbon(veil, pose, camera, trail, now, BAND, CombatColors.of(entity, VEIL), VEIL_ALPHA * alpha));
        TRAILS.values().forEach(trail -> ribbon(veil, pose, camera, trail, now, EDGE, EDGE_COLOR, EDGE_ALPHA * alpha));
        VolumeMesh.end(veil);
        BufferBuilder glow = VolumeMesh.begin();
        TRAILS.forEach((entity, trail) -> ribbon(glow, pose, camera, trail, now, BAND * .55, CombatColors.of(entity, VEIL), VEIL_ALPHA * .6f * alpha));
        VolumeMesh.end(glow);
    }

    /** Ruban d'une trainee, courbe entre les releves ; {@code width} : part de la lame couverte depuis la pointe. */
    private static void ribbon(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Deque<Sample> trail, float now,
                               double width, int color, float alpha) {
        Sample[] s = trail.toArray(Sample[]::new);
        for (int i = 1; i < s.length; i++) {
            if (s[i].broken || s[i].force <= 0 && s[i - 1].force <= 0) continue;
            Sample before = i > 1 && !s[i - 1].broken ? s[i - 2] : s[i - 1];
            Sample after = i + 1 < s.length && !s[i + 1].broken ? s[i + 1] : s[i];
            Vec3 tip = s[i - 1].tip, base = s[i - 1].base;
            float weight = weight(s[i - 1].time, s[i - 1].force, now);
            for (int k = 1; k <= SMOOTH; k++) {
                float t = k / (float) SMOOTH;
                Vec3 nextTip = curve(before.tip, s[i - 1].tip, s[i].tip, after.tip, t);
                Vec3 nextBase = curve(before.base, s[i - 1].base, s[i].base, after.base, t);
                float next = weight(Mth.lerp(t, s[i - 1].time, s[i].time), Mth.lerp(t, s[i - 1].force, s[i].force), now);
                band(buffer, pose, camera, tip, base, nextTip, nextBase, weight, next, width, color, alpha);
                tip = nextTip;
                base = nextBase;
                weight = next;
            }
        }
    }

    /** 1 a la tete, 0 a la queue : l'arc reste plein puis se vide d'un coup vers l'arriere. */
    private static float weight(float time, float force, float now) {
        float left = Mth.clamp(1 - (now - time) / LIFE, 0, 1);
        return force * left * (2 - left);
    }

    private static Vec3 curve(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float t) {
        return new Vec3(Mth.catmullrom(t, (float) (a.x - b.x), 0, (float) (c.x - b.x), (float) (d.x - b.x)) + b.x,
                Mth.catmullrom(t, (float) (a.y - b.y), 0, (float) (c.y - b.y), (float) (d.y - b.y)) + b.y,
                Mth.catmullrom(t, (float) (a.z - b.z), 0, (float) (c.z - b.z), (float) (d.z - b.z)) + b.z);
    }

    /** Bande entre deux releves, de la pointe vers la garde, plus mince a la queue : l'arc finit en croissant. */
    private static void band(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 tipA, Vec3 baseA, Vec3 tipB, Vec3 baseB,
                             float wa, float wb, double width, int color, float alpha) {
        if (wa <= 0 && wb <= 0) return;
        Vec3 a1 = tipA.lerp(baseA, width * wa), b1 = tipB.lerp(baseB, width * wb);
        float fa = alpha * Math.min(1, wa * 1.4f), fb = alpha * Math.min(1, wb * 1.4f);
        vertex(buffer, pose, camera, tipA, color, fa);
        vertex(buffer, pose, camera, tipB, color, fb);
        vertex(buffer, pose, camera, b1, color, 0);
        vertex(buffer, pose, camera, tipA, color, fa);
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

    /** @param local pointe par rapport au corps ; @param force visibilite selon la vitesse ; @param broken debut d'une courbe */
    private record Sample(Vec3 base, Vec3 tip, Vec3 local, float time, float force, boolean broken) {}
}
