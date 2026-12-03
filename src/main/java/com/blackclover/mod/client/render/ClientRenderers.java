package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.FloatingGrimoireEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.PatryEntity;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.LightTechniqueFx;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttributes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Fabriques des rendus GeckoLib (modeles Blockbench). Classe client uniquement. */
public final class ClientRenderers {
    private ClientRenderers() {}

    public static BlockEntityWithoutLevelRenderer grimoireItemRenderer() {
        var minecraft = Minecraft.getInstance();
        var time = new GeoItemRenderer<GrimoireItem>(new BCGeoModel<>("julius_grimoire", "item", false));
        var light = new GeoItemRenderer<GrimoireItem>(new BCGeoModel<>("light_grimoire", "item", false));
        var dark = new GeoItemRenderer<GrimoireItem>(new BCGeoModel<>("yami_grimoire", "item", false));
        return new BlockEntityWithoutLevelRenderer(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels()) {
            @Override
            public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                     MultiBufferSource buffers, int lightLevel, int overlay) {
                var attribute = GrimoireItem.attributeOf(stack);
                var renderer = attribute == MagicAttributes.LIGHT ? light : attribute == MagicAttributes.DARK ? dark : time;
                renderer.renderByItem(stack, context, pose, buffers, lightLevel, overlay);
            }
        };
    }

    public static GeoEntityRenderer<FloatingGrimoireEntity> floatingGrimoire(EntityRendererProvider.Context ctx) {
        GeoEntityRenderer<FloatingGrimoireEntity> r = new GeoEntityRenderer<>(ctx,
                new BCGeoModel<FloatingGrimoireEntity>(FloatingGrimoireEntity::modelName, "item", false)) {
            @Override
            public void render(FloatingGrimoireEntity grimoire, float yaw, float partialTick, PoseStack pose,
                               MultiBufferSource buffers, int light) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null
                        && grimoire.ownerId() == mc.getCameraEntity().getId()) return;
                super.render(grimoire, yaw, partialTick, pose, buffers, light);
            }
        };
        r.withScale(0.7f);
        return r;
    }

    public static HumanoidMobRenderer<RpgNpcEntity, CombatPlayerModel<RpgNpcEntity>> npc(EntityRendererProvider.Context ctx) {
        return new HumanoidMobRenderer<>(ctx, new CombatPlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), .48f) {
            private static final ResourceLocation GUARD = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
            private static final ResourceLocation SCOUT = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/alex.png");
            private static final ResourceLocation CAPTAIN = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/noor.png");
            private static final ResourceLocation CLOVER_KNIGHT = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/sunny.png");
            private static final ResourceLocation BANDIT = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/kai.png");
            private static final ResourceLocation LICHT = ResourceLocation.fromNamespaceAndPath("blackclover", "textures/entity/licht.png");

            @Override
            public ResourceLocation getTextureLocation(RpgNpcEntity entity) {
                return switch (entity.definition()) {
                    case GUARD -> GUARD;
                    case CAPTAIN -> CAPTAIN;
                    case CLOVER_KNIGHT -> CLOVER_KNIGHT;
                    case BANDIT -> BANDIT;
                    case LICHT -> LICHT;
                    default -> SCOUT;
                };
            }
        };
    }

    /**
     * Modeles Blockbench des sorts de lumiere. Les geometries pointent vers -Z et l'entite ne tourne
     * pas : l'orientation vient de la direction synchronisee, l'etirement allonge la lame ou le rayon
     * jusqu'a sa portee reelle, et l'echelle finale ouvre puis referme l'effet.
     */
    public static GeoEntityRenderer<LightEffectEntity> lightEffect(EntityRendererProvider.Context ctx) {
        return new GeoEntityRenderer<>(ctx, new BCGeoModel<LightEffectEntity>(LightEffectEntity::modelName, "entity", false)) {
            @Override
            public RenderType getRenderType(LightEffectEntity effect, ResourceLocation texture,
                                            MultiBufferSource buffers, float partialTick) {
                return RenderType.entityTranslucentEmissive(texture);
            }

            @Override
            public void render(LightEffectEntity effect, float yaw, float partialTick, PoseStack pose,
                               MultiBufferSource buffers, int light) {
                // Les cinq techniques sont dessinees en volumes Blender par LightTechniqueFx ; l'ultime garde ce rendu.
                if (LightTechniqueFx.drawsMesh(effect)) return;
                float progress = effect.progress(partialTick);
                // Apparition sur les 15 premiers pour cent, effacement sur les 25 derniers.
                float grow = Math.min(1f, progress / .15f);
                float fade = progress > .75f ? (1 - progress) / .25f : 1f;
                float scale = effect.scale() * grow * Math.max(.05f, fade);
                if (scale <= .01f) return;
                Vec3 heading = effect.heading();
                pose.pushPose();
                pose.mulPose(new Quaternionf().rotationTo(0, 0, -1,
                        (float) heading.x, (float) heading.y, (float) heading.z));
                pose.scale(scale, scale, scale * effect.stretch());
                super.render(effect, yaw, partialTick, pose, buffers, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
        };
    }

    public static GeoEntityRenderer<JuliusBossEntity> julius(EntityRendererProvider.Context ctx) {
        GeoEntityRenderer<JuliusBossEntity> r = new GeoEntityRenderer<>(ctx, new BCGeoModel<>("julius_novachrono", "entity", true));
        r.withScale(0.95f);
        return r;
    }

    public static GeoEntityRenderer<PatryEntity> patry(EntityRendererProvider.Context ctx) {
        var model = new BCGeoModel<PatryEntity>("patry", "entity", true) {
            @Override
            public void setCustomAnimations(PatryEntity patry, long instanceId, AnimationState<PatryEntity> state) {
                super.setCustomAnimations(patry, instanceId, state);
                var blade = getAnimationProcessor().getBone("sword");
                if (blade != null) blade.setHidden(!patry.getMainHandItem().is(ModItems.LIGHT_SWORD.get()));
                var frame = CombatClient.frame(patry, Minecraft.getInstance().getFrameTime());
                if (frame == null) return;
                var clip = CombatAnimations.clip(frame.style(), frame.step());
                if (clip == null) return;
                for (String name : new String[]{"body", "arm_left", "arm_right", "leg_left", "leg_right", "weapon"}) {
                    var bone = getAnimationProcessor().getBone(name.equals("weapon") ? "sword" : name);
                    if (bone == null) continue;
                    var rotation = clip.sample(name, frame.progress());
                    bone.setRotX(Mth.lerp(frame.blend(), bone.getRotX(), -rotation.x));
                    bone.setRotY(Mth.lerp(frame.blend(), bone.getRotY(), -rotation.y));
                    bone.setRotZ(Mth.lerp(frame.blend(), bone.getRotZ(), rotation.z));
                }
            }
        };
        var renderer = new GeoEntityRenderer<>(ctx, model);
        renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        return renderer;
    }
}
