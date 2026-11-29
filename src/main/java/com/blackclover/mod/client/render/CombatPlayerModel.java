package com.blackclover.mod.client.render;

import com.blackclover.mod.client.CombatClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector3f;

/** Pose le modèle vanilla, en conservant le skin, les surcouches et les points d'attache d'équipement. */
final class CombatPlayerModel extends PlayerModel<AbstractClientPlayer> {
    CombatPlayerModel(ModelPart root, boolean slim) { super(root, slim); }

    @Override
    public void setupAnim(AbstractClientPlayer player, float swing, float amount, float age, float yaw, float pitch) {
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
        pose(body, torso, root, weight);
        Vector3f headPose = mirror(clip.sample("head", time), mirror).add(torso);
        headPose.y += head.yRot;
        headPose.x += head.xRot;
        pose(head, headPose, root, weight);
        arm(rightArm, clip.sample(mirror ? "arm_left" : "arm_right", time), root, torso, weight, mirror);
        arm(leftArm, clip.sample(mirror ? "arm_right" : "arm_left", time), root, torso, weight, mirror);
        pose(rightLeg, mirror(clip.sample(mirror ? "leg_left" : "leg_right", time), mirror), root, weight);
        pose(leftLeg, mirror(clip.sample(mirror ? "leg_right" : "leg_left", time), mirror), root, weight);
        jacket.copyFrom(body);
        hat.copyFrom(head);
        rightSleeve.copyFrom(rightArm);
        leftSleeve.copyFrom(leftArm);
        rightPants.copyFrom(rightLeg);
        leftPants.copyFrom(leftLeg);
    }

    private static Vector3f mirror(Vector3f v, boolean mirror) {
        return mirror ? v.mul(1, -1, -1) : v;
    }

    private void arm(ModelPart arm, Vector3f rotation, Vector3f root, Vector3f torso, float weight, boolean mirror) {
        Vector3f pivot = new Vector3f(arm.x - body.x + root.x, arm.y - body.y + root.y, arm.z - body.z + root.z);
        Vector3f offset = new Vector3f(pivot).rotateX(torso.x).rotateY(torso.y).rotateZ(torso.z).sub(pivot).mul(weight).add(root);
        pose(arm, mirror(rotation, mirror).add(torso), offset, weight);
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
