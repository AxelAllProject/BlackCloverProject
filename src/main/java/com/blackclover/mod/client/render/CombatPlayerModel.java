package com.blackclover.mod.client.render;

import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.client.RunPoses;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.core.util.Pair;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pose le modèle vanilla, en conservant le skin, les surcouches et les points d'attache d'équipement. */
final class CombatPlayerModel<T extends LivingEntity> extends PlayerModel<T> {
    private Quaternionf swordWrist;
    private HumanoidArm swordHand;
    /** Pliage applique aux bras ce rendu-ci (axe * angle, repere local), pour placer l'objet tenu. */
    private final Vector3f rightBend = new Vector3f(), leftBend = new Vector3f();
    private final boolean slim;

    CombatPlayerModel(ModelPart root, boolean slim) {
        super(root, slim);
        this.slim = slim;
    }

    @Override
    public void setupAnim(T player, float swing, float amount, float age, float yaw, float pitch) {
        swordWrist = null;
        body.resetPose();
        head.resetPose();
        rightArm.resetPose();
        leftArm.resetPose();
        rightLeg.resetPose();
        leftLeg.resetPose();
        // Glissade, recul ou bond : le grand ecart de la marche vanilla donnait l'impression qu'il marche sans arret.
        if (player instanceof RpgNpcEntity) amount = Math.min(amount, player.onGround() ? .55f : .2f);
        super.setupAnim(player, swing, amount, age, yaw, pitch);
        // Remis droits a chaque rendu : la main de premiere personne et le PNJ suivant partagent ces parties.
        straighten();
        // PlayerRenderer passe des zéros quand il rend séparément la main de première personne.
        if (age == 0) return;
        // La pose d'un sort de tenebres est deja appliquee par Player Animator ; il reste le poignet.
        DarkPoses.Frame dark = DarkPoses.frame(player, Minecraft.getInstance().getFrameTime());
        if (dark != null && player instanceof AbstractClientPlayer) {
            CombatAnimations.Clip clip = CombatAnimations.dark(dark.clip());
            if (clip != null) {
                swordHand = player.getMainArm();
                swordWrist = swordWrist(clip, dark.asCombat(), player.getMainArm() == HumanoidArm.LEFT);
            }
            return;
        }
        CombatClient.Frame frame = RunPoses.pose(player, Minecraft.getInstance().getFrameTime());
        poseFrame(player, frame);
        if (frame != null && frame.origin() != null) {
            blendFrom(frame.origin(), frame.originWeight());
            copySkinLayers();
        }
        float[] ghost = CombatClient.ghostPose();
        if (ghost != null) {
            // Image remanente : le modele reprend toute la pose de ce tick-la, membres compris.
            blendFrom(ghost, 1);
            copySkinLayers();
            return;
        }
        CombatClient.storePose(player, capturePose());
    }

    private void poseFrame(T player, CombatClient.Frame frame) {
        if (frame == null) return;
        CombatAnimations.Clip clip = CombatAnimations.clip(frame.style(), frame.step());
        if (clip == null) return;

        // Player Animator has already applied the combat layer (sword or fists) inside PlayerModel.setupAnim.
        if (player instanceof AbstractClientPlayer && frame.style().matches(player.getMainHandItem())) {
            boolean mirror = player.getMainArm() == HumanoidArm.LEFT;
            if (CombatStyle.SWORD.matches(player.getMainHandItem())) {
                swordWrist = bentWrist(clip, frame, mirror);
                swordHand = player.getMainArm();
            }
            // Player Animator a pose le haut des membres ; le pliage se fait ici, la ou l'objet tenu le suit.
            bendLimbs(clip, frame, mirror, !player.getOffhandItem().isEmpty() && CastGesture.at(frame.step()) == null);
            return;
        }

        float time = frame.progress();
        float weight = frame.blend();
        boolean mirror = player.getMainArm() == HumanoidArm.LEFT;
        if (clip.baked()) {
            if (frame.style() == CombatStyle.SWORD && CombatStyle.SWORD.matches(player.getMainHandItem())) {
                swordHand = player.getMainArm();
                swordWrist = bentWrist(clip, frame, mirror);
            }
            bakedPose(body, clip, "body", time, weight, mirror, false);
            bakedPose(head, clip, "head", time, weight, mirror, true);
            bakedPose(rightArm, clip, mirror ? "arm_left" : "arm_right", time, weight, mirror, false);
            bakedPose(leftArm, clip, mirror ? "arm_right" : "arm_left", time, weight, mirror, false);
            bakedPose(rightLeg, clip, mirror ? "leg_left" : "leg_right", time, weight, mirror, false);
            bakedPose(leftLeg, clip, mirror ? "leg_right" : "leg_left", time, weight, mirror, false);
            copySkinLayers();
            bendLimbs(clip, frame, mirror, false);
            return;
        }
        Vector3f root = clip.sample("root", time).mul(weight);
        if (mirror) root.x = -root.x;
        Vector3f torso = mirror(clip.sample("body", time), mirror);
        Quaternionf swordTorso = frame.style() == CombatStyle.SWORD ? rotation(torso) : null;
        if (swordTorso != null && CombatStyle.SWORD.matches(player.getMainHandItem())) {
            swordWrist = swordWrist(clip, frame, mirror);
            swordHand = player.getMainArm();
        }
        pose(body, torso, root, weight);
        Vector3f headPose = mirror(clip.sample("head", time), mirror).add(torso);
        headPose.y += head.yRot;
        headPose.x += head.xRot;
        pose(head, headPose, root, weight);
        arm(rightArm, clip.sample(mirror ? "arm_left" : "arm_right", time), root, torso, weight, mirror, swordTorso);
        arm(leftArm, clip.sample(mirror ? "arm_right" : "arm_left", time), root, torso, weight, mirror, swordTorso);
        pose(rightLeg, mirror(clip.sample(mirror ? "leg_left" : "leg_right", time), mirror), root, weight);
        pose(leftLeg, mirror(clip.sample(mirror ? "leg_right" : "leg_left", time), mirror), root, weight);
        copySkinLayers();
    }

    /** Coudes et genoux du clip, par bendy-lib ; le bras de la main gauche reste libre s'il tient un objet. */
    private void bendLimbs(CombatAnimations.Clip clip, CombatClient.Frame frame, boolean mirror, boolean offhand) {
        if (!CombatAnimations.bendable()) return;
        float time = frame.progress();
        float weight = frame.blend();
        String right = mirror ? "arm_left" : "arm_right", left = mirror ? "arm_right" : "arm_left";
        bend(rightArm, rightSleeve, rightBend.set(limbBend(clip, right, time, weight, mirror)));
        if (!(offhand && left.equals("arm_left"))) {
            bend(leftArm, leftSleeve, leftBend.set(limbBend(clip, left, time, weight, mirror)));
        }
        if (offhand && right.equals("arm_left")) bend(rightArm, rightSleeve, rightBend.zero());
        bend(rightLeg, rightPants, limbBend(clip, mirror ? "leg_left" : "leg_right", time, weight, mirror));
        bend(leftLeg, leftPants, limbBend(clip, mirror ? "leg_right" : "leg_left", time, weight, mirror));
    }

    private static Vector3f limbBend(CombatAnimations.Clip clip, String bone, float time, float weight, boolean mirror) {
        return mirror(clip.bend(bone, time), mirror).mul(weight);
    }

    private void straighten() {
        rightBend.zero();
        leftBend.zero();
        if (!CombatAnimations.bendable()) return;
        for (ModelPart part : new ModelPart[]{rightArm, leftArm, rightLeg, leftLeg, rightSleeve, leftSleeve, rightPants, leftPants}) {
            IBendHelper.INSTANCE.bend(part, (Pair<Float, Float>) null);
        }
    }

    /** bendy-lib tourne la moitie basse du cube de {@code |bend|} autour de l'axe (cos a, 0, sin a). */
    private static void bend(ModelPart part, ModelPart layer, Vector3f bend) {
        float angle = bend.length();
        if (angle < 1e-4f) return;
        float axis = (float) Math.atan2(bend.z, bend.x);
        IBendHelper.INSTANCE.bend(part, axis, angle);
        IBendHelper.INSTANCE.bend(layer, axis, angle);
    }

    private ModelPart[] posedParts() {
        return new ModelPart[]{body, head, rightArm, leftArm, rightLeg, leftLeg};
    }

    /** Pose finale des six os, rotation puis position. */
    private float[] capturePose() {
        ModelPart[] parts = posedParts();
        float[] pose = new float[parts.length * 6];
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            int o = i * 6;
            pose[o] = part.xRot;
            pose[o + 1] = part.yRot;
            pose[o + 2] = part.zRot;
            pose[o + 3] = part.x;
            pose[o + 4] = part.y;
            pose[o + 5] = part.z;
        }
        return pose;
    }

    /** Fondu depuis la pose affichee au moment ou un coup en a coupe un autre. */
    private void blendFrom(float[] origin, float weight) {
        ModelPart[] parts = posedParts();
        if (origin.length != parts.length * 6) return;
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            int o = i * 6;
            // Au plus court entre les deux orientations : melanger les angles un a un retournerait la partie.
            Quaternionf from = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
            Quaternionf to = new Quaternionf().rotationZYX(origin[o + 2], origin[o + 1], origin[o]);
            Vector3f angles = ZyxAngles.of(from.slerp(to, weight));
            part.setRotation(angles.x, angles.y, angles.z);
            part.x = Mth.lerp(weight, part.x, origin[o + 3]);
            part.y = Mth.lerp(weight, part.y, origin[o + 4]);
            part.z = Mth.lerp(weight, part.z, origin[o + 5]);
        }
    }

    private void copySkinLayers() {
        jacket.copyFrom(body);
        hat.copyFrom(head);
        rightSleeve.copyFrom(rightArm);
        leftSleeve.copyFrom(leftArm);
        rightPants.copyFrom(rightLeg);
        leftPants.copyFrom(leftLeg);
    }

    @Override
    public void translateToHand(HumanoidArm hand, PoseStack pose) {
        super.translateToHand(hand, pose);
        Vector3f bend = hand == HumanoidArm.LEFT ? leftBend : rightBend;
        float angle = bend.length();
        if (angle > 1e-4f) {
            // Meme pivot que bendy-lib : le centre du cube du bras, 4 pixels sous l'epaule.
            float x = (hand == HumanoidArm.LEFT ? 1 : -1) * (slim ? .5f : 1) / 16f;
            float axis = (float) Math.atan2(bend.z, bend.x);
            pose.translate(x, 4 / 16f, 0);
            pose.mulPose(new Quaternionf().rotationAxis(angle, Mth.cos(axis), 0, Mth.sin(axis)));
            pose.translate(-x, -4 / 16f, 0);
        }
        if (hand == swordHand && swordWrist != null) rotateItemAtWrist(pose, hand, swordWrist);
    }

    /** Poignet relatif au bras droit, tel que le dessine la main de premiere personne. */
    static Quaternionf swordWrist(CombatAnimations.Clip clip, CombatClient.Frame frame, boolean mirror) {
        return new Quaternionf().slerp(rotation(mirror(clip.sample("weapon", frame.progress()), mirror)), frame.blend());
    }

    /** Poignet relatif a l'avant-bras plie quand le modele plie le coude, sinon au bras droit. */
    private static Quaternionf bentWrist(CombatAnimations.Clip clip, CombatClient.Frame frame, boolean mirror) {
        return new Quaternionf().slerp(rotation(mirror(clip.limb("weapon", frame.progress()), mirror)), frame.blend());
    }

    static void rotateItemAtWrist(PoseStack pose, HumanoidArm hand, Quaternionf wrist) {
        // Pivot de weapon par rapport à arm_right dans le rig, en unités de bloc.
        float x = (hand == HumanoidArm.LEFT ? 1 : -1) / 16f;
        pose.translate(x, 9 / 16f, -1 / 16f);
        pose.mulPose(wrist);
        pose.translate(-x, -9 / 16f, 1 / 16f);
    }

    static Quaternionf rotation(Vector3f angles) {
        return new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
    }

    static Vector3f mirror(Vector3f v, boolean mirror) {
        return mirror ? v.mul(1, -1, -1) : v;
    }

    private static void bakedPose(ModelPart part, CombatAnimations.Clip clip, String bone, float time,
                                  float weight, boolean mirror, boolean followsLook) {
        Vector3f offset = clip.limbPosition(bone, time).mul(weight);
        if (mirror) offset.x = -offset.x;
        Quaternionf vanilla = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
        Quaternionf authored = rotation(mirror(clip.limb(bone, time), mirror));
        if (followsLook) vanilla.mul(authored, authored);
        pose(part, ZyxAngles.of(vanilla.slerp(authored, weight)), offset, 1);
    }

    private void arm(ModelPart arm, Vector3f rotation, Vector3f root, Vector3f torso, float weight, boolean mirror,
                     Quaternionf swordTorso) {
        Vector3f pivot = new Vector3f(arm.x - body.x + root.x, arm.y - body.y + root.y, arm.z - body.z + root.z);
        Vector3f offset = new Vector3f(pivot).rotateX(torso.x).rotateY(torso.y).rotateZ(torso.z).sub(pivot).mul(weight).add(root);
        Vector3f local = mirror(rotation, mirror);
        if (swordTorso == null) {
            pose(arm, local.add(torso), offset, weight);
            return;
        }
        Quaternionf aim = swordTorso.mul(rotation(local), new Quaternionf());
        Quaternionf current = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot);
        pose(arm, ZyxAngles.of(current.slerp(aim, weight)), offset, 1);
    }

    private static void pose(ModelPart part, Vector3f rotation, Vector3f offset, float weight) {
        part.xRot = Mth.lerp(weight, part.xRot, rotation.x);
        part.yRot = Mth.lerp(weight, part.yRot, rotation.y);
        part.zRot = Mth.lerp(weight, part.zRot, rotation.z);
        part.x += offset.x;
        part.y += offset.y;
        part.z += offset.z;
    }
}
