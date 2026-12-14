package com.blackclover.mod.client.render;

import com.blackclover.mod.client.ClientAppearance;
import com.blackclover.mod.client.shadow.ShadowFx;
import com.blackclover.mod.config.BCClientConfig;
import com.blackclover.mod.network.AppearancePacket.Look;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Reglages de rendu de chaque modele de personnage ou de forme dessine par {@link CharacterPlayerRenderer}. */
final class CharacterStyles {
    /** Os a montrer ou cacher selon l'etat de l'etre, avant chaque rendu : les os sont communs a tous. */
    interface Dress {
        void apply(LivingEntity entity, Function<String, CoreGeoBone> bones);
    }

    /** @param glow le modele a un masque emissif {@code <nom>_glowmask.png} */
    record Style(GeoCombatPose.Rig rig, float scale, boolean glow, Dress dress) {}

    private static final Style DEFAULT = new Style(GeoCombatPose.LUCIFERO, 1, false, (entity, bones) -> {});
    private static final Map<String, Style> STYLES = new HashMap<>();
    /** Corps de Nacht : os d'armes et de membres croises (docs/gameplay/NACHT.md, section 2). */
    private static final GeoCombatPose.Rig NACHT = new GeoCombatPose.Rig(new Vector3f(-1, 1, -1), "weapon",
            "leg_left", "leg_right", 11, "arm_left", "arm_right");

    static {
        for (String body : new String[]{"nacht_faust", "nacht_unite_canis", "nacht_unite_equus", "nacht_unite_felis", "nacht_unite_gallus"}) {
            register(body, new Style(NACHT, 1, false, (entity, bones) -> {}));
        }
        register("nacht_unite_four", new Style(NACHT, 1, true, CharacterStyles::shields));
    }

    private CharacterStyles() {}

    /** Un bouclier brise disparait le temps de se reformer ; son os est sur le corps, l'etat dans {@link ShadowFx}. */
    private static void shields(LivingEntity entity, Function<String, CoreGeoBone> bones) {
        for (int i = 0; i < 4; i++) {
            CoreGeoBone shield = bones.apply("shield_" + (i + 1));
            if (shield != null) shield.setHidden(ShadowFx.shieldDown(entity.getId(), i));
        }
    }

    static void register(String model, Style style) { STYLES.put(model, style); }

    static Style of(String model) { return STYLES.getOrDefault(model, DEFAULT); }

    /** Modele de base du personnage de ce joueur, ou null s'il garde son skin ou a son propre rendu. */
    static String base(Player player) {
        return ClientAppearance.look(player.getId()) == Look.NACHT && BCClientConfig.NACHT_APPEARANCE.get() ? "nacht_faust" : null;
    }
}
