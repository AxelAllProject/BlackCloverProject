package com.blackclover.mod.client.render;

import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.entity.LuciferoEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Rendus GeckoLib de Lucifero (modele {@code geometry.lucifero}, source {@code blockbench/lucifero.bbmodel}). Le
 * modele est aux proportions humaines de Yami : le boss est agrandi de 1,3 fois, la mêlee commune passe par
 * {@link GeoCombatPose}, et le masque emissif fait luire les iris.
 */
public final class LuciferoRenderers {
    /** Echelle du boss : 2,6 blocs pour un modele de deux blocs. */
    public static final float BOSS_SCALE = 1.3f;

    private LuciferoRenderers() {}

    public static GeoEntityRenderer<LuciferoEntity> boss(EntityRendererProvider.Context ctx) {
        var model = new BCGeoModel<LuciferoEntity>(lucifero -> lucifero.fullPower() ? "lucifero_full" : "lucifero",
                "entity", true) {
            /** La pleine puissance rejoue les clips du corps de base : memes os. */
            @Override
            public net.minecraft.resources.ResourceLocation getAnimationResource(LuciferoEntity lucifero) {
                return new net.minecraft.resources.ResourceLocation(com.blackclover.mod.BlackClover.MODID,
                        "animations/lucifero.animation.json");
            }

            @Override
            public void setCustomAnimations(LuciferoEntity lucifero, long instanceId, AnimationState<LuciferoEntity> state) {
                super.setCustomAnimations(lucifero, instanceId, state);
                var frame = CombatClient.frame(lucifero, Minecraft.getInstance().getFrameTime());
                if (frame == null) return;
                var clip = CombatAnimations.clip(frame.style(), frame.step());
                if (clip != null) GeoCombatPose.apply(getAnimationProcessor(), clip, frame, GeoCombatPose.LUCIFERO, lucifero,
                        Minecraft.getInstance().getFrameTime());
            }
        };
        var renderer = new GeoEntityRenderer<>(ctx, model);
        renderer.withScale(BOSS_SCALE);
        renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        return renderer;
    }
}
