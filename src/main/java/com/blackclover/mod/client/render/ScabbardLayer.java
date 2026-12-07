package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Fourreau a la hanche gauche de tout humanoide qui tient une epee (GUIDE_04, « Katana »).
 *
 * Accroche au buste : il suit les poses de combat et le degainage. L'entree est devant la hanche, le
 * fourreau part vers l'arriere en descendant un peu, comme une lame passee dans la ceinture. Il est vide :
 * la lame est dans la main. Le modele GeckoLib de Yami a deja le sien (element {@code sheath}).
 * Texture : {@code tools/make_scabbard_texture.py}.
 */
public final class ScabbardLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "textures/entity/scabbard.png");
    private static ModelPart model;

    public ScabbardLayer(RenderLayerParent<T, M> parent) { super(parent); }

    /** Joueurs, sur les deux silhouettes ; les PNJ du RPG l'ajoutent dans {@link ClientRenderers#npc}. */
    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new ScabbardLayer<>(renderer));
            }
        }
    }

    /**
     * En pixels, dans le repere du buste (Y vers le bas, avant vers -Z, gauche du personnage vers +X) :
     * entree en (4,6 ; 11 ; -3), 14 px de long, pointe 23 degres sous l'horizontale et un peu vers l'exterieur.
     */
    private static ModelPart model() {
        if (model == null) {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("scabbard", CubeListBuilder.create()
                            .texOffs(0, 0).addBox(-.75f, -.75f, 0, 1.5f, 1.5f, 14)       // fourreau laque
                            .texOffs(0, 16).addBox(-.95f, -.95f, -.2f, 1.9f, 1.9f, 1)    // entree doree
                            .texOffs(8, 16).addBox(-.85f, -.85f, 13.2f, 1.7f, 1.7f, 1),  // bout dore
                    PartPose.offsetAndRotation(4.6f, 11, -3, -.4f, .12f, 0));
            model = LayerDefinition.create(mesh, 32, 32).bakeRoot();
        }
        return model;
    }

    /** Tout ce que le style epee reconnait comme une lame : epees et objets qui balaient comme elles. */
    public static boolean shows(LivingEntity entity) {
        return !entity.isInvisible() && !entity.getMainHandItem().isEmpty()
                && CombatStyle.SWORD.matches(entity.getMainHandItem());
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbAmount,
                       float partialTick, float age, float yaw, float pitch) {
        if (!shows(entity)) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        model().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
