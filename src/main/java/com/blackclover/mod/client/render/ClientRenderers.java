package com.blackclover.mod.client.render;

import com.blackclover.mod.client.ClientForms;
import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.FloatingGrimoireEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.PatryEntity;
import com.blackclover.mod.entity.YamiEntity;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.LightTechniqueFx;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttribute;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import java.util.HashMap;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Fabriques des rendus GeckoLib (modeles Blockbench). Classe client uniquement. */
public final class ClientRenderers {
    private ClientRenderers() {}

    public static BlockEntityWithoutLevelRenderer grimoireItemRenderer() {
        var minecraft = Minecraft.getInstance();
        // Un rendu par modele de grimoire (MagicAttribute.grimoireModel), cree a la premiere apparition ;
        // le grimoire vierge garde celui de Julius.
        var renderers = new HashMap<String, GeoItemRenderer<GrimoireItem>>();
        return new BlockEntityWithoutLevelRenderer(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels()) {
            @Override
            public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                     MultiBufferSource buffers, int lightLevel, int overlay) {
                var attribute = GrimoireItem.attributeOf(stack);
                var model = attribute == null ? "julius_grimoire" : attribute.grimoireModel();
                var renderer = renderers.computeIfAbsent(model, name -> new TintedBookItem(new BCGeoModel<>(name, "item", false)));
                renderer.renderByItem(stack, context, pose, buffers, lightLevel, overlay);
            }
        };
    }

    /** Le grimoire change avec la forme de son porteur. */
    private static String grimoire(FloatingGrimoireEntity grimoire) {
        var form = ClientForms.active(grimoire.ownerId());
        return form == null || form.grimoire() == null ? grimoire.modelName() : form.grimoire();
    }

    private static final float[] PLAIN = {1, 1, 1};

    /**
     * Le grimoire classique est dessine une fois, en cuir clair : ses os {@code cover_*} prennent la couleur de la magie.
     * Les autres grimoires n'ont pas ces os et gardent leur texture.
     */
    private static float[] coverTint(GeoBone bone, MagicAttribute attribute) {
        if (attribute == null || !bone.getName().startsWith("cover_")) return PLAIN;
        int color = attribute.color();
        return new float[]{(color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f};
    }

    private static final class TintedBookItem extends GeoItemRenderer<GrimoireItem> {
        TintedBookItem(BCGeoModel<GrimoireItem> model) { super(model); }

        @Override
        public void renderRecursively(PoseStack pose, GrimoireItem item, GeoBone bone, RenderType type, MultiBufferSource buffers,
                                      VertexConsumer buffer, boolean again, float partialTick, int light, int overlay,
                                      float red, float green, float blue, float alpha) {
            float[] tint = coverTint(bone, GrimoireItem.attributeOf(getCurrentItemStack()));
            super.renderRecursively(pose, item, bone, type, buffers, buffer, again, partialTick, light, overlay,
                    tint[0], tint[1], tint[2], alpha);
        }
    }

    private static final String[] CRYSTAL_ARMOR = {"crystal_body", "crystal_right", "crystal_left", "crystal_leg_right", "crystal_leg_left"};

    /** PNJ nomme non jouable : le modele porte le nom de sa fiche. {@code glowing} : la texture a un masque lumineux. */
    public static GeoEntityRenderer<NamedMageEntity> named(EntityRendererProvider.Context ctx, boolean glowing) {
        var model = new BCGeoModel<NamedMageEntity>(mage -> mage.definition().id(), "entity", true) {
            @Override
            public void setCustomAnimations(NamedMageEntity mage, long instanceId, AnimationState<NamedMageEntity> state) {
                super.setCustomAnimations(mage, instanceId, state);
                // Armure de cristal de Mars : ses os n'apparaissent que tant qu'elle tient.
                for (String part : CRYSTAL_ARMOR) {
                    var bone = getAnimationProcessor().getBone(part);
                    if (bone != null) bone.setHidden(mage.ward() != NamedMageEntity.Ward.CRYSTAL);
                }
                var frame = CombatClient.frame(mage, Minecraft.getInstance().getFrameTime());
                if (frame == null) return;
                var clip = CombatAnimations.clip(frame.style(), frame.step());
                if (clip != null) GeoCombatPose.apply(getAnimationProcessor(), clip, frame, GeoCombatPose.NAMED, mage,
                        Minecraft.getInstance().getFrameTime());
            }
        };
        var renderer = new GeoEntityRenderer<>(ctx, model);
        if (glowing) renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        return renderer;
    }

    public static GeoEntityRenderer<FloatingGrimoireEntity> floatingGrimoire(EntityRendererProvider.Context ctx) {
        GeoEntityRenderer<FloatingGrimoireEntity> r = new GeoEntityRenderer<>(ctx,
                new BCGeoModel<FloatingGrimoireEntity>(ClientRenderers::grimoire, "item", false)) {
            @Override
            public void render(FloatingGrimoireEntity grimoire, float yaw, float partialTick, PoseStack pose,
                               MultiBufferSource buffers, int light) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null
                        && grimoire.ownerId() == mc.getCameraEntity().getId()) return;
                super.render(grimoire, yaw, partialTick, pose, buffers, light);
            }

            @Override
            public void renderRecursively(PoseStack pose, FloatingGrimoireEntity grimoire, GeoBone bone, RenderType type, MultiBufferSource buffers,
                                          VertexConsumer buffer, boolean again, float partialTick, int light, int overlay,
                                          float red, float green, float blue, float alpha) {
                float[] tint = coverTint(bone, grimoire.attribute());
                super.renderRecursively(pose, grimoire, bone, type, buffers, buffer, again, partialTick, light, overlay,
                        tint[0], tint[1], tint[2], alpha);
            }
        };
        r.withScale(0.7f);
        return r;
    }

    public static HumanoidMobRenderer<RpgNpcEntity, CombatPlayerModel<RpgNpcEntity>> npc(EntityRendererProvider.Context ctx) {
        return new HumanoidMobRenderer<>(ctx, new CombatPlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), .48f) {
            private static final ResourceLocation LICHT = ResourceLocation.fromNamespaceAndPath("blackclover", "textures/entity/licht.png");
            /** Une texture par tenue et par variante ({@code tools/make_mage_outfits.py}). */
            private final HashMap<String, ResourceLocation> outfits = new HashMap<>();

            {
                addLayer(new ScabbardLayer<>(this));
                addLayer(new MageGearLayer(this));
            }

            @Override
            public ResourceLocation getTextureLocation(RpgNpcEntity entity) {
                if (!MageGearLayer.dresses(entity.definition())) return LICHT;
                // Un mort numerote garde le visage de son numero, 0 pour un corps leve sans numero.
                if (entity instanceof com.blackclover.mod.entity.UndeadEntity corpse && entity.definition() == com.blackclover.mod.rpg.RpgNpcDefinition.RADES_CORPSE) {
                    return outfits.computeIfAbsent("textures/entity/mage/rades_corpse_" + corpse.number() + ".png",
                            path -> ResourceLocation.fromNamespaceAndPath("blackclover", path));
                }
                return outfits.computeIfAbsent("textures/entity/mage/" + entity.definition().id() + "_" + entity.outfit() + ".png",
                        path -> ResourceLocation.fromNamespaceAndPath("blackclover", path));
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
        // Melee commune (poings Iron Lotus, epee Battle Arts) comme les autres PNJ GeckoLib.
        var model = new BCGeoModel<JuliusBossEntity>("julius_novachrono", "entity", true) {
            @Override
            public void setCustomAnimations(JuliusBossEntity julius, long instanceId, AnimationState<JuliusBossEntity> state) {
                super.setCustomAnimations(julius, instanceId, state);
                var frame = CombatClient.frame(julius, Minecraft.getInstance().getFrameTime());
                if (frame == null) return;
                var clip = CombatAnimations.clip(frame.style(), frame.step());
                if (clip != null) GeoCombatPose.apply(getAnimationProcessor(), clip, frame, GeoCombatPose.JULIUS, julius,
                        Minecraft.getInstance().getFrameTime());
            }
        };
        GeoEntityRenderer<JuliusBossEntity> r = new GeoEntityRenderer<>(ctx, model);
        r.withScale(0.95f);
        return r;
    }

    public static GeoEntityRenderer<PatryEntity> patry(EntityRendererProvider.Context ctx) {
        var model = new BCGeoModel<PatryEntity>(patry -> switch (patry.look()) {
            case BASE -> "patry";
            case DARK -> "patry_dark";
            case GUARDIAN -> "patry_elysia";
        }, "entity", true) {
            /** Les formes rejouent les clips de Patry. */
            @Override
            public ResourceLocation getAnimationResource(PatryEntity patry) {
                return new ResourceLocation(BlackClover.MODID, "animations/patry.animation.json");
            }

            @Override
            public void setCustomAnimations(PatryEntity patry, long instanceId, AnimationState<PatryEntity> state) {
                super.setCustomAnimations(patry, instanceId, state);
                var blade = getAnimationProcessor().getBone("sword");
                if (blade != null) blade.setHidden(!patry.getMainHandItem().is(ModItems.LIGHT_SWORD.get()));
                var frame = CombatClient.frame(patry, Minecraft.getInstance().getFrameTime());
                if (frame == null) return;
                var clip = CombatAnimations.clip(frame.style(), frame.step());
                if (clip == null) return;
                // Bras et tete enfants du buste, comme chez Yami : meme mise en repere.
                GeoCombatPose.apply(getAnimationProcessor(), clip, frame, GeoCombatPose.PATRY, patry,
                        Minecraft.getInstance().getFrameTime());
            }
        };
        var renderer = new GeoEntityRenderer<>(ctx, model);
        renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        return renderer;
    }

    /**
     * Yami PNJ : le modele de l'apparence de joueur ({@code yami_sukehiro}). Le katana tenu est la lame du modele (os
     * {@code weapon}) ; sans lui, il reste au fourreau. La cape du Taureau noir est portee. La melee commune passe par
     * {@link GeoCombatPose}, comme pour le joueur Yami.
     */
    public static GeoEntityRenderer<YamiEntity> yami(EntityRendererProvider.Context ctx) {
        var model = new BCGeoModel<YamiEntity>("yami_sukehiro", "entity", true) {
            @Override
            public void setCustomAnimations(YamiEntity yami, long instanceId, AnimationState<YamiEntity> state) {
                super.setCustomAnimations(yami, instanceId, state);
                // Os partages avec le rendu du joueur Yami : leur etat se repose a chaque image.
                boolean drawn = yami.getMainHandItem().is(ModItems.YAMI_KATANA.get());
                var processor = getAnimationProcessor();
                var weapon = processor.getBone("weapon");
                if (weapon != null) weapon.setHidden(!drawn);
                var hilt = processor.getBone("katana_hilt");
                if (hilt != null) hilt.setHidden(drawn);
                var cape = processor.getBone("cape");
                if (cape != null) cape.setHidden(false);
                var frame = CombatClient.frame(yami, Minecraft.getInstance().getFrameTime());
                if (frame == null) return;
                var clip = CombatAnimations.clip(frame.style(), frame.step());
                if (clip != null) GeoCombatPose.apply(processor, clip, frame, GeoCombatPose.YAMI, yami,
                        Minecraft.getInstance().getFrameTime());
            }
        };
        return new GeoEntityRenderer<>(ctx, model);
    }
}
