package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.RunPoses;
import com.blackclover.mod.combat.CastGesture;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Player Animator layer driven by the same confirmed timeline and clips as NPC combat: sword clips (Battle Arts)
 * and, since 8 December 2026, the Battle Arts fist clips (Iron Lotus), whenever the main hand matches the style.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SwordPlayerAnimation implements IAnimation {
    private final AbstractClientPlayer player;

    private SwordPlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "sword_combat"), 42, SwordPlayerAnimation::new));
    }

    private CombatClient.Frame frame(float delta) {
        CombatClient.Frame frame = RunPoses.pose(player, delta);
        return frame != null && frame.style().matches(player.getMainHandItem()) ? frame : null;
    }

    @Override
    public boolean isActive() { return frame(Minecraft.getInstance().getFrameTime()) != null; }

    @Override
    public void setupAnim(float tickDelta) {}

    /**
     * Premiere personne : le vrai modele anime, vu de la camera (bras et epee), comme Better Combat. La vue
     * subjective montre donc exactement le clip de la troisieme personne. Le rendu GeckoLib de Yami n'a pas ce
     * mode : il garde le trace de {@code CombatRenderEvents}.
     */
    @Override
    public Vec3f get3DTransform(String part, TransformType type, float delta, Vec3f original) {
        CombatClient.Frame frame = frame(delta);
        if (frame == null || type == TransformType.BEND) return original;
        CombatAnimations.Clip clip = CombatAnimations.clip(frame.style(), frame.step());
        if (clip == null) return original;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        String bone = bone(part, left);
        if (bone == null) return original;
        // Un geste de sort est celui de la main gauche : un objet tenu la suit.
        if (bone.equals("arm_left") && !player.getOffhandItem().isEmpty() && CastGesture.at(frame.step()) == null) return original;
        if (clip.baked()) return bakedTransform(clip, frame, part, bone, type, original, left);
        Vector3f torso = CombatPlayerModel.mirror(clip.sample("body", frame.progress()), left);
        Quaternionf trunk = CombatPlayerModel.rotation(torso);
        boolean arm = part.equals("rightArm") || part.equals("leftArm");
        if (type == TransformType.POSITION) {
            // Rotate the shoulder pivot around the torso, keeping the feet planted.
            if (!arm) return original;
            float x = part.equals("rightArm") ? -5 : 5;
            float y = player.getModelName().equals("slim") ? 2.5f : 2;
            Vector3f offset = trunk.transform(x, y, 0, new Vector3f()).sub(x, y, 0).mul(frame.blend());
            return original.add(new Vec3f(offset.x, offset.y, offset.z));
        }
        Vector3f rotation = CombatPlayerModel.mirror(clip.sample(bone, frame.progress()), left);
        if (arm) rotation = ZyxAngles.of(trunk.mul(CombatPlayerModel.rotation(rotation), new Quaternionf()));
        if (part.equals("head")) {
            rotation.add(torso).add(original.getX(), original.getY(), original.getZ());
        }
        float weight = frame.blend();
        Quaternionf from = new Quaternionf().rotationZYX(original.getZ(), original.getY(), original.getX());
        Vector3f blended = ZyxAngles.of(from.slerp(CombatPlayerModel.rotation(rotation), weight));
        return new Vec3f(blended.x, blended.y, blended.z);
    }

    /** Os du clip pour une partie du modele, en miroir pour un gaucher. */
    static String bone(String part, boolean left) {
        return switch (part) {
            case "torso" -> "body";
            case "head" -> "head";
            case "rightArm" -> left ? "arm_left" : "arm_right";
            case "leftArm" -> left ? "arm_right" : "arm_left";
            case "rightLeg" -> left ? "leg_left" : "leg_right";
            case "leftLeg" -> left ? "leg_right" : "leg_left";
            default -> null;
        };
    }

    static Vec3f bakedTransform(CombatAnimations.Clip clip, CombatClient.Frame frame, String part,
                                        String bone, TransformType type, Vec3f original, boolean left) {
        float time = frame.progress();
        float weight = frame.blend();
        if (type == TransformType.POSITION) {
            Vector3f offset = clip.limbPosition(bone, time).mul(weight);
            return original.add(new Vec3f(left ? -offset.x : offset.x, offset.y, offset.z));
        }
        Quaternionf from = new Quaternionf().rotationZYX(original.getZ(), original.getY(), original.getX());
        // Haut du membre quand le modele plie coudes et genoux : le pliage est pose par CombatPlayerModel.
        Quaternionf to = CombatPlayerModel.rotation(CombatPlayerModel.mirror(clip.limb(bone, time), left));
        if (part.equals("head")) from.mul(to, to);
        Vector3f result = ZyxAngles.of(from.slerp(to, weight));
        return new Vec3f(result.x, result.y, result.z);
    }
}
