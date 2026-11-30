package com.blackclover.mod.anim;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.property.AnimationProperty;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Armatures;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bibliothèque d'animations physiques jouées sur l'armature Epic Fight.
 *
 * <p>La table {@code assets/blackclover/anim/bindings.json} associe un emplacement du moteur
 * ({@code style.animation}, tel que {@link CombatAction#animation}) à un clip au format Epic Fight
 * livré dans nos propres ressources. Un clip plus long ou plus court que le budget en ticks du
 * moteur est recalé à la lecture par un modificateur de vitesse constant, donc identique sur le
 * serveur et sur le client.
 *
 * <p>Seul le lecteur d'animation d'Epic Fight est utilisé : aucune compétence, aucune endurance et
 * aucune progression de ce mod n'entrent dans le moteur de combat Black Clover, qui garde les
 * temps, les dégâts et l'autorité serveur.
 */
public final class PhysicalAnimationLibrary {
    private static final String MANIFEST = "/assets/" + BlackClover.MODID + "/anim/bindings.json";
    private static final float CONVERT_TIME = .08f;
    /** slot ({@code style.animation}) -> clip. */
    private static final Map<String, String> SLOTS = new HashMap<>();
    /** clip -> budget déclaré, en ticks. */
    private static final Map<String, Integer> BUDGETS = new LinkedHashMap<>();
    private static final Map<String, AnimationAccessor<StaticAnimation>> CLIPS = new HashMap<>();

    static {
        load();
    }

    private PhysicalAnimationLibrary() {}

    private static void load() {
        try (InputStream stream = PhysicalAnimationLibrary.class.getResourceAsStream(MANIFEST)) {
            if (stream == null) return;
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var element : root.getAsJsonArray("bindings")) {
                JsonObject binding = element.getAsJsonObject();
                String slot = binding.get("slot").getAsString();
                String clip = binding.get("clip").getAsString();
                int ticks = binding.get("ticks").getAsInt();
                if (ticks <= 0) throw new IllegalArgumentException("budget invalide pour " + slot);
                Integer declared = BUDGETS.putIfAbsent(clip, ticks);
                if (declared != null && declared != ticks) {
                    // Un clip ne porte qu'une vitesse de lecture : deux budgets exigent deux fichiers.
                    throw new IllegalArgumentException(clip + " déclaré à " + declared + " et " + ticks + " ticks");
                }
                SLOTS.put(slot, clip);
            }
        } catch (Exception e) {
            SLOTS.clear();
            BUDGETS.clear();
            BlackClover.LOGGER.error("Cannot load animation bindings {}", MANIFEST, e);
        }
    }

    /** Enregistre les clips liés sur le builder commun ouvert par {@link EpicFightAnimationRegistry}. */
    public static void register(AnimationBuilder builder) {
        for (var entry : BUDGETS.entrySet()) {
            float seconds = entry.getValue() / 20f;
            CLIPS.put(entry.getKey(), builder.nextAccessor(entry.getKey(), accessor ->
                    new StaticAnimation(CONVERT_TIME, false, accessor, Armatures.BIPED)
                            .addProperty(AnimationProperty.StaticAnimationProperty.PLAY_SPEED_MODIFIER,
                                    (animation, patch, speed, elapsed, partial) ->
                                            animation.getTotalTime() / seconds)));
        }
    }

    /** Clip lié à cet emplacement du moteur, ou {@code null} si la table n'en déclare pas. */
    public static AnimationAccessor<StaticAnimation> accessor(CombatStyle style, int slot) {
        if (slot < 0 || slot >= CombatAction.animationSlots()) return null;
        String clip = SLOTS.get(style.id() + "." + CombatAction.animation(style, slot));
        return clip == null ? null : CLIPS.get(clip);
    }

    /** Budget déclaré pour cet emplacement, en ticks, ou 0. */
    public static int ticks(CombatStyle style, int slot) {
        if (slot < 0 || slot >= CombatAction.animationSlots()) return 0;
        String clip = SLOTS.get(style.id() + "." + CombatAction.animation(style, slot));
        return clip == null ? 0 : BUDGETS.getOrDefault(clip, 0);
    }

    /** Un clip de la bibliothèque est en cours de lecture sur cet animateur. */
    public static boolean isPlaying(Animator animator) {
        for (var clip : CLIPS.values()) {
            if (animator.getPlayer(clip).filter(player -> !player.isEnd()).isPresent()) return true;
        }
        return false;
    }

    /** Emplacements liés, pour la commande de test et les GameTests. */
    public static List<String> boundSlots() {
        return new ArrayList<>(SLOTS.keySet());
    }
}
