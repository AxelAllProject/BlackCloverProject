package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * Coups d'epee fluides (GUIDE_02, section 3.4 ter bis) : le client lit les clips Battle Arts a vitesse constante,
 * contact cale sur celui du serveur, et le script de reciblage borne la rotation par image.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class SwordClipTests {
    private static final String FILE = "/assets/blackclover/animations/sword_battle_arts.animation.json";
    /** Rotation la plus forte admise d'une cle a la suivante, en degres par image a 60 i/s. Avant : 120 a 178. */
    private static final double MAX_STEP = 90;

    private SwordClipTests() {}

    /** Le client recoit le contact de base de chaque creneau : celui du coup du combo, ou le premier de l'action. */
    @GameTest(template = "platform", batch = "sword_clips", timeoutTicks = 20)
    public static void baseImpactIsTheFirstServerContact(GameTestHelper h) {
        for (CombatStyle style : CombatStyle.values()) {
            for (int step = 0; step < CombatStyle.COMBO_LENGTH; step++) {
                h.assertTrue(CombatAction.baseImpact(style, step) == style.strike(step).impactTick(),
                        style.id() + " : contact de base du coup " + step);
            }
            for (CombatAction action : new CombatAction[]{CombatAction.ASSAULT, CombatAction.PROJECTION}) {
                h.assertTrue(CombatAction.baseImpact(style, action.slot()) == action.technique(style).impactTick(),
                        style.id() + " : contact de base de " + action);
            }
        }
        h.succeed();
    }

    /**
     * Chaque clip d'epee porte sa vitesse de lecture maximale et un contact interieur au clip, et aucune rotation
     * ne saute d'une cle a l'autre (torsion du bras, coude ou lame qui basculaient avant le 16 decembre 2026).
     */
    @GameTest(template = "platform", batch = "sword_clips", timeoutTicks = 20)
    public static void swordClipsPlayAtConstantSpeedWithoutJumps(GameTestHelper h) {
        JsonObject animations;
        try (InputStream in = SwordClipTests.class.getResourceAsStream(FILE)) {
            h.assertTrue(in != null, "Fichier de clips introuvable : " + FILE);
            animations = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("animations");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        String[] clips = {"horizontal", "reverse", "diagonal", "circular", "cleave", "assault", "projection"};
        for (String name : clips) {
            JsonObject clip = animations.getAsJsonObject("animation.combat.sword." + name);
            h.assertTrue(clip != null, "Clip manquant : " + name);
            float rate = clip.has("playback_rate") ? clip.get("playback_rate").getAsFloat() : 0;
            h.assertTrue(rate >= 1 && rate <= 4, name + " : vitesse de lecture " + rate);
            float impact = clip.get("impact_progress").getAsFloat();
            h.assertTrue(impact > 0 && impact < 1, name + " : contact " + impact);
            for (Map.Entry<String, JsonElement> bone : clip.getAsJsonObject("bones").entrySet()) {
                for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
                    if (!channel.getKey().startsWith("rotation")) continue;
                    TreeMap<Float, Quaternionf> keys = new TreeMap<>();
                    for (Map.Entry<String, JsonElement> key : channel.getValue().getAsJsonObject().entrySet()) {
                        JsonArray a = key.getValue().getAsJsonArray();
                        keys.put(Float.parseFloat(key.getKey()), new Quaternionf().rotationZYX(
                                (float) Math.toRadians(a.get(2).getAsFloat()), (float) Math.toRadians(a.get(1).getAsFloat()),
                                (float) Math.toRadians(a.get(0).getAsFloat())));
                    }
                    Map.Entry<Float, Quaternionf> previous = null;
                    for (Map.Entry<Float, Quaternionf> key : keys.entrySet()) {
                        if (previous != null) {
                            float dot = Math.min(1, Math.abs(previous.getValue().dot(key.getValue())));
                            double step = Math.toDegrees(2 * Math.acos(dot))
                                    / Math.max(1, (key.getKey() - previous.getKey()) * 60);
                            h.assertTrue(step <= MAX_STEP, String.format("%s : %s.%s tourne de %.0f degres par image a %.3f s",
                                    name, bone.getKey(), channel.getKey(), step, previous.getKey()));
                        }
                        previous = key;
                    }
                }
            }
        }
        h.succeed();
    }
}
