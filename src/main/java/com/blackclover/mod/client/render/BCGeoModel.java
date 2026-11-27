package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

import java.util.function.Function;

/**
 * Modele GeckoLib pour les fichiers exportes depuis Blockbench :
 * geo/<nom>.geo.json, animations/<nom>.animation.json, textures/<dossier>/<nom>.png.
 * Option : tourne l'os "head" vers l'endroit ou regarde l'entite.
 */
public class BCGeoModel<T extends GeoAnimatable> extends GeoModel<T> {
    private final Function<T, String> name;
    private final String textureFolder;
    private final boolean turnsHead;

    public BCGeoModel(String name, String textureFolder, boolean turnsHead) {
        this(t -> name, textureFolder, turnsHead);
    }

    public BCGeoModel(Function<T, String> name, String textureFolder, boolean turnsHead) {
        this.name = name;
        this.textureFolder = textureFolder;
        this.turnsHead = turnsHead;
    }

    @Override
    public ResourceLocation getModelResource(T animatable) {
        return new ResourceLocation(BlackClover.MODID, "geo/" + name.apply(animatable) + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return new ResourceLocation(BlackClover.MODID, "textures/" + textureFolder + "/" + name.apply(animatable) + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return new ResourceLocation(BlackClover.MODID, "animations/" + name.apply(animatable) + ".animation.json");
    }

    @Override
    public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> state) {
        if (!turnsHead) return;
        CoreGeoBone head = getAnimationProcessor().getBone("head");
        EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (head != null && data != null) {
            head.setRotX(head.getRotX() + data.headPitch() * Mth.DEG_TO_RAD);
            head.setRotY(head.getRotY() + data.netHeadYaw() * Mth.DEG_TO_RAD);
        }
    }
}
