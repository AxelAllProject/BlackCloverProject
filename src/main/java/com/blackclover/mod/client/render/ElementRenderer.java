package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.ElementBoltEntity;
import com.blackclover.mod.entity.ElementFieldEntity;
import com.blackclover.mod.magic.element.Element;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Matiere des sorts de terre et de glace : de vrais blocs tailles et inclines. Les lueurs sont dans {@code ElementFx}. */
public final class ElementRenderer<T extends Entity> extends EntityRenderer<T> {
    private static final int SPIKES = 9;

    public ElementRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(T entity) { return TextureAtlas.LOCATION_BLOCKS; }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = entity.tickCount + partialTick;
        if (entity instanceof ElementBoltEntity bolt) bolt(bolt, age, pose, buffers, light);
        else if (entity instanceof ElementFieldEntity field) spikes(field, age, pose, buffers, light);
    }

    private static void bolt(ElementBoltEntity bolt, float age, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, bolt.getBbHeight() / 2, 0);
        if (bolt.element() == Element.EARTH) {
            Quaternionf tumble = new Quaternionf().rotateXYZ(age * .42f, age * .31f, age * .17f);
            block(Blocks.COBBLESTONE.defaultBlockState(), pose, buffers, light, Vec3.ZERO, tumble, .42f, .38f, .42f);
            for (int i = 0; i < 4; i++) {
                float angle = age * .55f + i * Mth.HALF_PI;
                Vec3 at = new Vec3(Mth.cos(angle) * .38, Mth.sin(angle * 1.3f) * .22, Mth.sin(angle) * .38);
                block(Blocks.COARSE_DIRT.defaultBlockState(), pose, buffers, light, at, tumble, .14f, .14f, .14f);
            }
        } else if (bolt.element() == Element.ICE) {
            Vec3 heading = bolt.getDeltaMovement().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : bolt.getDeltaMovement().normalize();
            Quaternionf aim = new Quaternionf().rotationTo(0, 1, 0, (float) heading.x, (float) heading.y, (float) heading.z);
            BlockState ice = Blocks.BLUE_ICE.defaultBlockState();
            block(ice, pose, buffers, 0xF000F0, Vec3.ZERO, new Quaternionf(aim).rotateY(Mth.PI / 4), .2f, .85f, .2f);
            block(Blocks.PACKED_ICE.defaultBlockState(), pose, buffers, 0xF000F0, heading.scale(-.16), new Quaternionf(aim), .29f, .42f, .29f);
        }
        pose.popPose();
    }

    /** Pics qui jaillissent d'un coup, penches vers l'exterieur, puis rentrent dans le sol. */
    private static void spikes(ElementFieldEntity field, float age, PoseStack pose, MultiBufferSource buffers, int light) {
        Element element = field.element();
        if (element != Element.EARTH && element != Element.ICE) return;
        float time = age - element.fieldDelay();
        if (time < 0) return;
        float out = (1 - (float) Math.pow(1 - Mth.clamp(time / 3, 0, 1), 3))
                * Mth.clamp((ElementFieldEntity.AFTERGLOW - time) / 5, 0, 1);
        if (out <= .02f) return;
        boolean ice = element == Element.ICE;
        for (int i = 0; i < SPIKES; i++) {
            boolean heart = i == 0;
            float angle = i * 2.39996f, reach = heart ? 0 : ElementFieldEntity.RADIUS * (i % 2 == 0 ? .78f : .48f);
            float height = (heart ? 2.3f : i % 2 == 0 ? 1.15f : 1.7f) * (.8f + .4f * DarkShapes.noise(field.getId(), i));
            float width = (heart ? .62f : .42f) * (ice ? .75f : 1.1f);
            Vec3 foot = new Vec3(Mth.cos(angle) * reach, 0, Mth.sin(angle) * reach);
            // Penche vers l'exterieur, autour de l'axe horizontal perpendiculaire au rayon.
            Quaternionf lean = new Quaternionf().rotateAxis(heart ? .06f : .42f, Mth.sin(angle), 0, -Mth.cos(angle)).rotateY(angle * 1.7f);
            BlockState lower = ice ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            BlockState upper = ice ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            // Trois troncons de plus en plus fins : une pointe, pas un poteau.
            for (int part = 0; part < 3; part++) {
                float slim = width * (1 - part * .32f), length = height / 3;
                Vec3 middle = foot.add(rotate(lean, (part + .5f) * length - height * (1 - out)));
                block(part == 2 ? upper : lower, pose, buffers, ice ? 0xF000F0 : light, middle, lean, slim, length * 1.06f, slim);
            }
        }
    }

    private static Vec3 rotate(Quaternionf turn, float up) {
        var axis = turn.transform(new org.joml.Vector3f(0, up, 0));
        return new Vec3(axis.x, axis.y, axis.z);
    }

    private static void block(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, Vec3 at, Quaternionf turn,
                              float x, float y, float z) {
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(turn);
        pose.scale(x, y, z);
        pose.translate(-.5, -.5, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY,
                net.minecraftforge.client.model.data.ModelData.EMPTY, null);
        pose.popPose();
    }
}
