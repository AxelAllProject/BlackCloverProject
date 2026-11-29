package com.blackclover.mod.client.render;

import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.combat.CombatStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pose le modèle vanilla, en conservant le skin, les surcouches et les points d'attache d'équipement. */
final class CombatPlayerModel<T extends LivingEntity> extends PlayerModel<T> {
    private Vector3f swordWrist;
    private HumanoidArm swordHand;

    CombatPlayerModel(ModelPart root, boolean slim) { super(root, slim); }

    @Override
    public void setupAnim(T player, float swing, float amount, float age, float yaw, float pitch) {
        swordWrist = null;
        body.resetPose();
        head.resetPose();
        rightArm.resetPose();
        leftArm.resetPose();
        rightLeg.resetPose();
        leftLeg.resetPose();
        super.setupAnim(player, swing, amount, age, yaw, pitch);
        // PlayerRenderer passe des zéros quand il rend séparément la main de première personne.
        if (age == 0) return;
        CombatClient.Frame frame = CombatClient.frame(player, Minecraft.getInstance().getFrameTime());
        if (frame == null) return;
        CombatAnimations.Clip clip = CombatAnimations.clip(frame.style(), frame.step());
        if (clip == null) return;

        float time = frame.progress();
        float weight = frame.blend();
        boolean mirror = player.getMainArm() == HumanoidArm.LEFT;
        Vector3f root = clip.sample("root", time).mul(weight);
        if (mirror) root.x = -root.x;
        Vector3f torso = mirror(clip.sample("body", time), mirror);
        Quaternionf swordTorso = frame.style() == CombatStyle.SWORD ? rotation(torso) : null;
        if (swordTorso != null && CombatStyle.SWORD.matches(player.getMainHandItem())) {
            swordWrist = mirror(clip.sample("weapon", time), mirror).mul(weight);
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
        if (hand == swordHand && swordWrist != null) rotateItemAtWrist(pose, hand, swordWrist);
    }

    static void rotateItemAtWrist(PoseStack pose, HumanoidArm hand, Vector3f wrist) {
        // Pivot de weapon par rapport à arm_right dans le rig, en unités de bloc.
        float x = (hand == HumanoidArm.LEFT ? 1 : -1) / 16f;
        pose.translate(x, 9 / 16f, -1 / 16f);
        pose.mulPose(rotation(wrist));
        pose.translate(-x, -9 / 16f, 1 / 16f);
    }

    static Quaternionf rotation(Vector3f angles) {
        return new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
    }

    static Vector3f mirror(Vector3f v, boolean mirror) {
        return mirror ? v.mul(1, -1, -1) : v;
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
        pose(arm, current.slerp(aim, weight).getEulerAnglesZYX(new Vector3f()), offset, 1);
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
