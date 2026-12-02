package com.blackclover.mod.client.render;

import com.blackclover.mod.client.DarkFx;
import com.blackclover.mod.entity.DarkVisual;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ForgeRenderTypes;
import org.joml.Quaternionf;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Modeles Blockbench des tenebres (onde, fente, sphere, impact) portes par {@code dark_effect}. */
public class DarkEffectRenderer<T extends Entity & GeoEntity & DarkVisual> extends GeoEntityRenderer<T> {
    /** Hauteur de la Lune noire au-dessus de son porteur, en blocs. */
    public static final double MOON_HEIGHT = 8;

    public DarkEffectRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new BCGeoModel<T>(effect -> effect.form().model(), "entity", false));
        this.shadowRadius = 0;
    }

    /** Ecrit la profondeur, pour que le lisere violet passe bien derriere le noyau noir, et ignore l'ombrage. */
    @Override
    public RenderType getRenderType(T effect, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return ForgeRenderTypes.getUnlitTranslucent(texture);
    }

    /** GeckoLib retourne tout modele de 180 degres. L'orientation vient ici de la direction synchronisee. */
    @Override
    protected void applyRotations(T effect, PoseStack pose, float age, float yaw, float partialTick) {}

    @Override
    public void render(T effect, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = effect.tickCount + partialTick;
        float left = effect.lifetime() - age;
        float scale = effect.scale() * switch (effect.form()) {
            // Seules les formes sans clip d'entree ou de sortie grandissent et retrecissent ici.
            case TRAIL -> Mth.clamp(left / 3, 0, 1);
            case SPHERE -> Mth.clamp(age / 4, .05f, 1) * Mth.clamp(left / 2, 0, 1);
            case MOON -> easeOut(Mth.clamp(age / 8, .05f, 1)) * Mth.clamp(left / 10, 0, 1);
            case RIFT, BURST -> left > 0 ? 1 : 0;
        };
        if (scale <= .01f) return;
        Vec3 heading = effect.heading().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : effect.heading().normalize();
        Vec3 offset = heading.scale(Math.min(age * effect.speed(), effect.distance()));
        if (effect.form() == DarkVisual.Form.MOON) {
            Entity owner = effect.level().getEntity(effect.anchorId());
            if (owner != null) {
                offset = owner.getPosition(partialTick).add(0, MOON_HEIGHT, 0).subtract(effect.getPosition(partialTick));
            }
            DarkFx.keepMoon(effect.getId(), effect.anchorId(), effect.getPosition(partialTick).add(offset));
        }
        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(orientation(heading));
        pose.mulPose(Axis.ZP.rotationDegrees(effect.roll()));
        pose.scale(scale, scale, scale);
        super.render(effect, yaw, partialTick, pose, buffers, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** -Z du modele vers la direction, en gardant son haut vertical (rotationTo seul le ferait pencher). */
    private static Quaternionf orientation(Vec3 heading) {
        float yaw = (float) Math.atan2(-heading.x, -heading.z);
        float pitch = (float) Math.asin(Mth.clamp(heading.y, -1, 1));
        return new Quaternionf().rotationYXZ(yaw, pitch, 0);
    }

    private static float easeOut(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }
}
