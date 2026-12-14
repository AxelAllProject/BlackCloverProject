package com.blackclover.mod.client.render;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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

    private CharacterStyles() {}

    static void register(String model, Style style) { STYLES.put(model, style); }

    static Style of(String model) { return STYLES.getOrDefault(model, DEFAULT); }

    /** Modele de base du personnage de ce joueur, ou null s'il garde son skin ou a son propre rendu. */
    static String base(Player player) { return null; }
}
