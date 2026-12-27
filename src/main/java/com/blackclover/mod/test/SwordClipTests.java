package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.element.Element;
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
 * Coups d'epee poses a la main et gestes de sort communs (GUIDE_02, sections 3.4 quinquies et sexies) : lecture a
 * vitesse constante, contact cale sur celui du serveur, ni rotation qui saute ni membre plie au-dela de bendy-lib.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class SwordClipTests {
    private static final String FILE = "/assets/blackclover/animations/sword_strikes.animation.json", GESTURES = "/assets/blackclover/animations/cast_gestures.animation.json",
            AERIAL = "/assets/blackclover/animations/aerial_combat.animation.json";
    /** Rotation la plus forte admise d'une cle a la suivante, en degres par image a 60 i/s. Avant : 120 a 178. */
    private static final double MAX_STEP = 90;
    /** Au-dela, bendy-lib etire le membre en {@code tan(pli / 2)} : la manche part en lance. */
    private static final double MAX_BEND = 112;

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
        JsonObject animations = read(h, FILE);
        String[] clips = {"horizontal", "reverse", "diagonal", "circular", "cleave", "assault", "projection"};
        for (String name : clips) {
            JsonObject clip = animations.getAsJsonObject("animation.combat.sword." + name);
            h.assertTrue(clip != null, "Clip manquant : " + name);
            smooth(h, name, clip);
            float rate = clip.has("playback_rate") ? clip.get("playback_rate").getAsFloat() : 0;
            h.assertTrue(rate >= 1 && rate <= 4, name + " : vitesse de lecture " + rate);
            float impact = clip.get("impact_progress").getAsFloat();
            h.assertTrue(impact > 0 && impact < 1, name + " : contact " + impact);
        }
        h.succeed();
    }

    /** Chaque geste de sort a son clip, son creneau, et un contact accorde au clip. */
    @GameTest(template = "platform", batch = "sword_clips", timeoutTicks = 20)
    public static void castGesturesHaveTheirClips(GameTestHelper h) {
        JsonObject animations = read(h, GESTURES);
        for (CastGesture gesture : CastGesture.values()) {
            String name = gesture.animation();
            JsonObject clip = animations.getAsJsonObject("animation.combat." + name);
            h.assertTrue(clip != null, "Clip manquant : " + name);
            smooth(h, name, clip);
            h.assertTrue(CastGesture.at(gesture.slot()) == gesture && gesture.slot() < CombatAction.animationSlots(),
                    name + " : creneau " + gesture.slot());
            h.assertTrue(clip.has("playback_rate") != (gesture == CastGesture.CHARGE), name + " : mode de lecture");
        }
        h.assertTrue(CastGesture.at(CombatAction.guardBreakSlot()) == null, "Le brise-garde n'est pas un geste de sort");
        for (Element element : Element.values()) {
            for (Spell spell : MagicAttributes.of(element).spells()) {
                CastGesture wanted = spell.id().endsWith("_bolt") ? CastGesture.PUSH
                        : element == Element.EARTH || element == Element.ICE ? CastGesture.SLAM : CastGesture.RAISE;
                h.assertTrue(CastGesture.of(spell) == wanted, spell.id() + " : geste " + CastGesture.of(spell));
            }
        }
        for (Spell spell : MagicAttributes.DARK.spells()) {
            h.assertTrue(CastGesture.of(spell) == null, spell.id() + " a deja sa propre pose");
        }
        h.succeed();
    }

    /** Bonds, course et Plongeon : un clip par style, sans saut ; la course boucle sans raccord visible. */
    @GameTest(template = "platform", batch = "sword_clips", timeoutTicks = 20)
    public static void aerialClipsExistForBothStyles(GameTestHelper h) {
        JsonObject animations = read(h, AERIAL);
        for (CombatStyle style : CombatStyle.values()) {
            for (String name : new String[]{"leap", "backflip", "run", "plunge"}) {
                String full = style.id() + "." + name;
                JsonObject clip = animations.getAsJsonObject("animation.combat." + full);
                h.assertTrue(clip != null, "Clip manquant : " + full);
                smooth(h, full, clip);
                h.assertTrue(clip.has("playback_rate") == name.equals("plunge"), full + " : mode de lecture");
            }
        }
        h.succeed();
    }

    private static JsonObject read(GameTestHelper h, String file) {
        try (InputStream in = SwordClipTests.class.getResourceAsStream(file)) {
            h.assertTrue(in != null, "Fichier de clips introuvable : " + file);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("animations");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void smooth(GameTestHelper h, String name, JsonObject clip) {
        for (Map.Entry<String, JsonElement> bone : clip.getAsJsonObject("bones").entrySet()) {
            for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
                if (channel.getKey().equals("bend")) {
                    for (Map.Entry<String, JsonElement> key : channel.getValue().getAsJsonObject().entrySet()) {
                        JsonArray v = key.getValue().getAsJsonArray();
                        double fold = Math.sqrt(Math.pow(v.get(0).getAsDouble(), 2) + Math.pow(v.get(1).getAsDouble(), 2)
                                + Math.pow(v.get(2).getAsDouble(), 2));
                        h.assertTrue(fold <= MAX_BEND, String.format("%s : %s plie de %.0f degres", name, bone.getKey(), fold));
                    }
                }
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
}
