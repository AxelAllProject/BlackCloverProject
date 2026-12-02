package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Apparence B : poses des sorts de tenebres sur le skin, devant la couche de melee et sur son propre canal. */
public final class DarkPlayerAnimation implements IAnimation {
    private static ItemStack blade = ItemStack.EMPTY;
    private final AbstractClientPlayer player;

    private DarkPlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class DarkAnimationSetup {
        @SubscribeEvent
        public static void register(FMLClientSetupEvent event) {
            event.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                    ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "dark_spells"), 43, DarkPlayerAnimation::new));
        }

        @SubscribeEvent
        public static void addBlade(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new BladeLayer(renderer));
            }
        }
    }

    /** Katana montre pendant un sort quand le joueur ne tient pas l'objet. */
    static ItemStack blade() {
        if (blade.isEmpty()) blade = new ItemStack(ModItems.YAMI_KATANA.get());
        return blade;
    }

    @Override
    public boolean isActive() { return DarkPoses.frame(player, Minecraft.getInstance().getFrameTime()) != null; }

    @Override
    public void setupAnim(float tickDelta) {}

    @Override
    public Vec3f get3DTransform(String part, TransformType type, float delta, Vec3f original) {
        DarkPoses.Frame frame = DarkPoses.frame(player, delta);
        if (frame == null || type != TransformType.POSITION && type != TransformType.ROTATION) return original;
        CombatAnimations.Clip clip = CombatAnimations.dark(frame.clip());
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        String bone = SwordPlayerAnimation.bone(part, left);
        if (clip == null || bone == null || !frame.legs() && bone.startsWith("leg_")) return original;
        return SwordPlayerAnimation.bakedTransform(clip, frame.asCombat(), part, bone, type, original, left);
    }

    /** Lame en main nue ; un objet deja tenu garde sa place, deux objets se chevaucheraient. */
    private static final class BladeLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        BladeLayer(PlayerRenderer renderer) { super(renderer); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
            if (!player.getMainHandItem().isEmpty()) return;
            DarkPoses.Frame frame = DarkPoses.frame(player, partialTick);
            if (frame == null || !frame.blade()) return;
            boolean left = player.getMainArm() == HumanoidArm.LEFT;
            pose.pushPose();
            getParentModel().translateToHand(player.getMainArm(), pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate((left ? -1 : 1) / 16f, .125, -.625);
            Minecraft.getInstance().getItemRenderer().renderStatic(player, blade(),
                    left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    left, pose, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
            pose.popPose();
        }
    }
}
