package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CastGesture;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kosmx.playerAnim.impl.Helper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Échantillonne les animations de combat sur les os du modèle de joueur. */
public final class CombatAnimations {
    /** Part de la sortie, après le contact, à laquelle le coup marque sa pose tenue. */
    private static final float DEFAULT_HOLD = .25f;
    private static final ResourceLocation FILE = new ResourceLocation(BlackClover.MODID, "animations/humanoid_combat.animation.json");
    private static final ResourceLocation BLENDER_FISTS = new ResourceLocation(BlackClover.MODID, "animations/fists_blender.animation.json");
    private static final ResourceLocation BLENDER_COMBAT = new ResourceLocation(BlackClover.MODID, "animations/physical_combat.animation.json");
    // Clips recibles depuis l'armature Epic Fight par tools/anim/retarget_ef_to_bedrock.py.
    // Absent par defaut : la copie du fichier d'apercu dans les ressources suffit a l'activer.
    private static final ResourceLocation RETARGETED = new ResourceLocation(BlackClover.MODID, "animations/retargeted.animation.json");
    // Clips de la grammaire de combat : clash, parade, encaissement et branches de combo.
    private static final ResourceLocation GRAMMAR = new ResourceLocation(BlackClover.MODID, "animations/grammar_combat.animation.json");
    // Clips du GUIDE_04 (coups de base, Assaut, Projection, garde d'esquive), exportes de combat_commandes.blend.
    private static final ResourceLocation COMMANDS = new ResourceLocation(BlackClover.MODID, "animations/combat_commandes.animation.json");
    // Poses des sorts de tenebres (Player Animator), lues par nom : elles n'occupent aucun creneau de melee.
    private static final ResourceLocation DARK = new ResourceLocation(BlackClover.MODID, "animations/yami_player.animation.json");
    // Coups d'epee de tous les personnages : style Ronin de Battle Arts (Forixaim, CC-BY-SA), recibles par
    // tools/anim/battle_arts_to_bedrock.py. Lu en dernier : il remplace les clips d'epee precedents.
    private static final ResourceLocation SWORD = new ResourceLocation(BlackClover.MODID, "animations/sword_battle_arts.animation.json");
    // Coups de poing de tous les personnages (combo, Assaut, Projection) : style Iron Lotus de Battle Arts
    // (Forixaim, CC-BY-SA), recible par tools/anim/battle_arts_fists_to_bedrock.py. Lu en dernier : il remplace
    // les clips de poings precedents (Blender, combat_commandes).
    private static final ResourceLocation FISTS = new ResourceLocation(BlackClover.MODID, "animations/fists_battle_arts.animation.json");
    // Coups d'epee poses a la main (tools/anim/sword_poses.py) : combo continu, Assaut, Projection. Lu apres SWORD,
    // dont il remplace tous les clips.
    private static final ResourceLocation STRIKES = new ResourceLocation(BlackClover.MODID, "animations/sword_strikes.animation.json");
    // Gestes de sort communs (tools/anim/cast_poses.py), lus par leur nom quel que soit le style.
    private static final ResourceLocation GESTURES = new ResourceLocation(BlackClover.MODID, "animations/cast_gestures.animation.json");
    // Bonds et Plongeon communs (tools/anim/aerial_poses.py).
    private static final ResourceLocation AERIAL = new ResourceLocation(BlackClover.MODID, "animations/aerial_combat.animation.json");
    /**
     * Pliage maximal d'un coude ou d'un genou. bendy-lib etire la jonction du membre en {@code tan(pli / 2)} : a
     * 150 degres et plus, la manche part en lance a travers l'ecran.
     */
    private static final float MAX_BEND = 112 * Mth.DEG_TO_RAD;
    private static Map<String, Clip> clips = Map.of();
    /** Pistes du membre plie par bendy-lib : haut du membre (rotation, position) et pliage de la moitie basse. */
    private static final String BENT = "#bent", BEND = "#bend";

    private CombatAnimations() {}

    static void reload(ResourceManager manager) {
        Map<String, Clip> loaded = read(manager, FILE, false);
        if (loaded == null) return;
        if (manager.getResource(BLENDER_FISTS).isPresent()) {
            Map<String, Clip> fists = read(manager, BLENDER_FISTS, true);
            if (fists != null) loaded.putAll(fists);
        }
        if (manager.getResource(BLENDER_COMBAT).isPresent()) {
            Map<String, Clip> combat = read(manager, BLENDER_COMBAT, true);
            if (combat != null) loaded.putAll(combat);
        }
        if (manager.getResource(RETARGETED).isPresent()) {
            Map<String, Clip> retargeted = read(manager, RETARGETED, true);
            if (retargeted != null) loaded.putAll(retargeted);
        }
        if (manager.getResource(GRAMMAR).isPresent()) {
            Map<String, Clip> grammar = read(manager, GRAMMAR, true);
            if (grammar != null) loaded.putAll(grammar);
        }
        if (manager.getResource(COMMANDS).isPresent()) {
            Map<String, Clip> commands = read(manager, COMMANDS, true);
            if (commands != null) loaded.putAll(commands);
        }
        if (manager.getResource(DARK).isPresent()) {
            Map<String, Clip> dark = read(manager, DARK, true);
            if (dark != null) loaded.putAll(dark);
        }
        if (manager.getResource(SWORD).isPresent()) {
            Map<String, Clip> sword = read(manager, SWORD, true);
            if (sword != null) loaded.putAll(sword);
        }
        if (manager.getResource(STRIKES).isPresent()) {
            Map<String, Clip> strikes = read(manager, STRIKES, true);
            if (strikes != null) loaded.putAll(strikes);
        }
        if (manager.getResource(FISTS).isPresent()) {
            Map<String, Clip> fists = read(manager, FISTS, true);
            if (fists != null) loaded.putAll(fists);
        }
        if (manager.getResource(GESTURES).isPresent()) {
            Map<String, Clip> gestures = read(manager, GESTURES, true);
            if (gestures != null) loaded.putAll(gestures);
        }
        if (manager.getResource(AERIAL).isPresent()) {
            Map<String, Clip> aerial = read(manager, AERIAL, true);
            if (aerial != null) loaded.putAll(aerial);
        }
        clips = Map.copyOf(loaded);
    }

    private static Map<String, Clip> read(ResourceManager manager, ResourceLocation file, boolean baked) {
        Map<String, Clip> loaded = new HashMap<>();
        try (var reader = manager.openAsReader(file)) {
            JsonObject animations = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
            for (var entry : animations.entrySet()) {
                if (baked && !entry.getKey().startsWith("animation.combat.")) continue;
                JsonObject animation = entry.getValue().getAsJsonObject();
                Map<String, NavigableMap<Float, Vector3f>> channels = new HashMap<>();
                Map<String, NavigableMap<Float, Vector3f>> positions = new HashMap<>();
                for (var bone : animation.getAsJsonObject("bones").entrySet()) {
                    String name = bone.getKey();
                    JsonObject data = bone.getValue().getAsJsonObject();
                    if (name.equals("root")) readTrack(channels, name, data, "position");
                    else readTrack(channels, name, data, "rotation");
                    if (baked && !name.equals("root")) {
                        readTrack(positions, name, data, "position");
                        readTrack(channels, name + BENT, data, "rotation_bent");
                        readTrack(positions, name + BENT, data, "position_bent");
                        readTrack(channels, name + BEND, data, "bend");
                    }
                }
                float length = animation.get("animation_length").getAsFloat();
                float impact = baked ? animation.get("impact_progress").getAsFloat() : .5f;
                // hold_progress : instant de la pose tenue dans la sortie. time_snap : courbe deja cuite dans le
                // clip (1 pour une captation recadree par tools/anim/mixamo_to_bedrock.py) ; absent, la config.
                float hold = animation.has("hold_progress") ? animation.get("hold_progress").getAsFloat() : DEFAULT_HOLD;
                float snap = animation.has("time_snap") ? animation.get("time_snap").getAsFloat() : 0;
                // playback_rate : clip anime a la main, lu a vitesse constante, au plus a ce multiple de sa vitesse
                // d'origine (avant le gain de cadence du personnage). Absent : courbe de temps x^snap.
                float rate = animation.has("playback_rate") ? animation.get("playback_rate").getAsFloat() : 0;
                if (!(length > 0 && impact > 0 && impact < 1 && hold > 0 && hold < 1 && snap >= 0 && rate >= 0)) {
                    throw new IllegalArgumentException(entry.getKey());
                }
                // La lame se calcule sur le pliage d'origine : borner le coude ne change pas son orientation.
                Map<String, NavigableMap<Float, Quaternionf>> blades = baked ? blades(channels) : Map.of();
                channels.forEach((bone, keys) -> {
                    if (bone.endsWith(BEND)) keys.values().forEach(CombatAnimations::limitBend);
                });
                loaded.put(entry.getKey(), new Clip(length, channels, positions, baked, impact, hold, snap, rate, blades));
            }
        } catch (IOException | RuntimeException e) {
            BlackClover.LOGGER.error("Cannot load combat animation {}", file, e);
            return null;
        }
        return loaded;
    }

    /**
     * Orientation de la lame dans le repere du modele a chaque cle : bras (redresse, ou haut du bras puis pliage du
     * coude) puis poignet. Le poignet affiche s'en deduit a chaque image, depuis le bras interpole : interpoler bras et
     * poignet chacun de son cote faisait tournoyer la lame entre deux cles quand le bras tourne vite sur lui-meme
     * (main pres de l'epaule, coude replie a fond), alors que la lame, elle, bouge peu.
     */
    private static Map<String, NavigableMap<Float, Quaternionf>> blades(Map<String, NavigableMap<Float, Vector3f>> channels) {
        Map<String, NavigableMap<Float, Quaternionf>> blades = new HashMap<>();
        NavigableMap<Float, Vector3f> arm = channels.get("arm_right"), weapon = channels.get("weapon");
        if (arm != null && weapon != null && arm.size() > 1) {
            NavigableMap<Float, Quaternionf> keys = new TreeMap<>();
            weapon.forEach((time, wrist) -> keys.put(time, CombatPlayerModel.rotation(key(arm, time))
                    .mul(CombatPlayerModel.rotation(wrist))));
            blades.put("weapon", keys);
        }
        NavigableMap<Float, Vector3f> upper = channels.get("arm_right" + BENT), bend = channels.get("arm_right" + BEND),
                bentWeapon = channels.get("weapon" + BENT);
        if (upper != null && bend != null && bentWeapon != null && upper.size() > 1) {
            NavigableMap<Float, Quaternionf> keys = new TreeMap<>();
            bentWeapon.forEach((time, wrist) -> keys.put(time, CombatPlayerModel.rotation(key(upper, time))
                    .mul(elbow(key(bend, time))).mul(CombatPlayerModel.rotation(wrist))));
            blades.put("weapon" + BENT, keys);
        }
        return blades;
    }

    private static Vector3f key(NavigableMap<Float, Vector3f> keys, float time) {
        var entry = keys.floorEntry(time);
        return entry != null ? entry.getValue() : keys.firstEntry().getValue();
    }

    /** Rotation du coude telle que la pose {@code CombatPlayerModel.translateToHand} : axe (x, 0, z), angle |bend|. */
    static Quaternionf elbow(Vector3f bend) {
        float angle = bend.length();
        float axis = (float) Math.sqrt(bend.x * bend.x + bend.z * bend.z);
        if (angle < 1e-4f || axis < 1e-6f) return new Quaternionf();
        return new Quaternionf().rotationAxis(angle, bend.x / axis, 0, bend.z / axis);
    }

    private static void limitBend(Vector3f bend) {
        float angle = bend.length();
        if (angle > MAX_BEND) bend.mul(MAX_BEND / angle);
    }

    private static void readTrack(Map<String, NavigableMap<Float, Vector3f>> tracks, String bone, JsonObject data,
                                  String channel) {
        var track = data.get(channel);
        if (track == null) return;
        NavigableMap<Float, Vector3f> keys = new TreeMap<>();
        if (track.isJsonArray()) keys.put(0f, vector(track.getAsJsonArray(), channel));
        else track.getAsJsonObject().entrySet().forEach(key ->
                keys.put(Float.parseFloat(key.getKey()), vector(key.getValue().getAsJsonArray(), channel)));
        if (!keys.isEmpty()) tracks.put(bone, keys);
    }

    private static Vector3f vector(JsonArray values, String channel) {
        float x = values.get(0).getAsFloat();
        float y = values.get(1).getAsFloat();
        float z = values.get(2).getAsFloat();
        if (channel.startsWith("position")) return new Vector3f(-x, -y, z);
        // Pliage : vecteur axe * angle du repere local de la partie, tel que bendy-lib le lit.
        if (channel.equals("bend")) return new Vector3f(x, y, z).mul(Mth.DEG_TO_RAD);
        return new Vector3f(x * Mth.DEG_TO_RAD, -y * Mth.DEG_TO_RAD, -z * Mth.DEG_TO_RAD);
    }

    static Clip clip(CombatStyle style, int index) {
        CastGesture gesture = CastGesture.at(index);
        if (gesture != null) return clips.get("animation.combat." + gesture.animation());
        Clip clip = clips.get("animation.combat." + style.id() + "." + CombatAction.animation(style, index));
        // Le brise-garde reprend la pose d'encaissement tant que son propre clip n'existe pas.
        if (clip == null && index == CombatAction.guardBreakSlot()) {
            clip = clips.get("animation.combat." + style.id() + ".stagger");
        }
        return clip;
    }

    /** Rythme de lecture d'un créneau : instant de la pose tenue, courbe de temps, lecture à vitesse constante. */
    public static Timing timing(CombatStyle style, int index) {
        Clip clip = clip(style, index);
        float global = BCConfig.COMBAT_SNAP.get().floatValue();
        if (clip == null) return new Timing(DEFAULT_HOLD, global, 0, 0, 0);
        return new Timing(clip.hold(), clip.snap() > 0 ? clip.snap() : global, clip.length(), clip.impact(), clip.rate());
    }

    /**
     * @param length durée du clip en secondes
     * @param impact part du clip au contact
     * @param rate   vitesse de lecture maximale par rapport au clip d'origine ; 0 pour la courbe {@code x^snap}
     */
    public record Timing(float hold, float snap, float length, float impact, float rate) {
        public boolean constant() { return rate > 0; }
    }

    static Clip dark(String name) { return clips.get("animation.combat.dark." + name); }

    /** bendy-lib est charge : le modele vanilla peut plier coudes et genoux. */
    static boolean bendable() { return Helper.isBendEnabled(); }

    record Clip(float length, Map<String, NavigableMap<Float, Vector3f>> channels,
                Map<String, NavigableMap<Float, Vector3f>> positions, boolean baked, float impact, float hold,
                float snap, float rate, Map<String, NavigableMap<Float, Quaternionf>> blades) {
        Vector3f sample(String bone, float progress) {
            NavigableMap<Float, Quaternionf> blade = blades.get(bone);
            if (blade != null) {
                // Poignet = bras interpole, inverse, puis lame interpolee : la lame suit son propre chemin.
                Quaternionf arm = bone.equals("weapon")
                        ? CombatPlayerModel.rotation(sample("arm_right", progress))
                        : CombatPlayerModel.rotation(sample("arm_right" + BENT, progress))
                                .mul(elbow(sampleBend(channels.get("arm_right" + BEND), progress)));
                return ZyxAngles.of(arm.conjugate().mul(slerpTrack(blade, progress)));
            }
            return sampleTrack(channels.get(bone), progress, !bone.equals("root"));
        }

        private float time(float progress) {
            // Le moteur transmet .5 à l'impact. Le clip conserve sa propre répartition des phases.
            return length * (progress <= .5f
                    ? Mth.lerp(progress * 2, 0, impact)
                    : Mth.lerp(progress * 2 - 1, impact, 1));
        }

        private Quaternionf slerpTrack(NavigableMap<Float, Quaternionf> keys, float progress) {
            float time = time(progress);
            var from = keys.floorEntry(time);
            var to = keys.ceilingEntry(time);
            if (from == null) return new Quaternionf(to.getValue());
            if (to == null || from.getKey().equals(to.getKey())) return new Quaternionf(from.getValue());
            float t = (time - from.getKey()) / (to.getKey() - from.getKey());
            return new Quaternionf(from.getValue()).slerp(to.getValue(), t);
        }

        Vector3f position(String bone, float progress) {
            return sampleTrack(positions.get(bone), progress, false);
        }

        /** Ce membre se joue plie sur le modele vanilla : haut du membre, puis pliage de la moitie basse. */
        boolean bends(String bone) {
            return channels.containsKey(bone + BEND) && bendable();
        }

        /** Rotation du membre pour le modele vanilla : haut du membre s'il se plie, sinon membre redresse. */
        Vector3f limb(String bone, float progress) {
            return sample(bends(bone) || bone.equals("weapon") && bends("arm_right") ? bone + BENT : bone, progress);
        }

        Vector3f limbPosition(String bone, float progress) {
            return position(bends(bone) && positions.containsKey(bone + BENT) ? bone + BENT : bone, progress);
        }

        /** Pliage (axe * angle, repere local de la partie), nul si le membre ne se plie pas. */
        Vector3f bend(String bone, float progress) {
            return bends(bone) ? sampleBend(channels.get(bone + BEND), progress) : new Vector3f();
        }

        private Vector3f sampleTrack(NavigableMap<Float, Vector3f> keys, float progress, boolean rotation) {
            if (keys == null) return new Vector3f();
            float time = time(progress);
            var from = keys.floorEntry(time);
            var to = keys.ceilingEntry(time);
            if (from == null) return new Vector3f(to.getValue());
            if (to == null || from.getKey().equals(to.getKey())) return new Vector3f(from.getValue());
            Vector3f a = from.getValue();
            Vector3f b = to.getValue();
            float duration = to.getKey() - from.getKey();
            float t = (time - from.getKey()) / duration;
            if (baked) {
                if (!rotation) return a.lerp(b, t, new Vector3f());
                // Les angles d'Euler peuvent changer de représentation entre deux poses équivalentes.
                Quaternionf start = new Quaternionf().rotationZYX(a.z, a.y, a.x);
                Quaternionf end = new Quaternionf().rotationZYX(b.z, b.y, b.x);
                return ZyxAngles.of(start.slerp(end, t));
            }
            Vector3f slope = new Vector3f(b).sub(a).div(duration);
            var before = keys.lowerEntry(from.getKey());
            var after = keys.higherEntry(to.getKey());
            Vector3f in = before == null ? new Vector3f() : tangent(slope,
                    new Vector3f(a).sub(before.getValue()).div(from.getKey() - before.getKey()));
            Vector3f out = after == null ? new Vector3f() : tangent(slope,
                    new Vector3f(after.getValue()).sub(b).div(after.getKey() - to.getKey()));
            Vector3f result = a.lerp(b, t * t * (3 - 2 * t), new Vector3f());
            float remaining = 1 - t;
            return result.fma(duration * t * remaining * remaining, in)
                    .fma(-duration * t * t * remaining, out);
        }

        private Vector3f sampleBend(NavigableMap<Float, Vector3f> keys, float progress) {
            if (keys == null) return new Vector3f();
            float time = time(progress);
            var from = keys.floorEntry(time);
            var to = keys.ceilingEntry(time);
            if (from == null) return new Vector3f(to.getValue());
            if (to == null || from.getKey().equals(to.getKey())) return new Vector3f(from.getValue());
            return polar(from.getValue(), to.getValue(), (time - from.getKey()) / (to.getKey() - from.getKey()));
        }

        /**
         * Pliage interpole en angle et en direction d'axe (dans le plan XZ) : un coude replie presque a fond dont
         * l'axe tourne garde son pliage, au lieu de se deplier a mi-chemin comme avec un melange de vecteurs.
         */
        private static Vector3f polar(Vector3f a, Vector3f b, float t) {
            float la = a.length(), lb = b.length();
            if (la < 1e-4f || lb < 1e-4f) return a.lerp(b, t, new Vector3f());
            float from = (float) Math.atan2(a.z, a.x);
            float turn = Mth.wrapDegrees(((float) Math.atan2(b.z, b.x) - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            float angle = from + turn * t, length = Mth.lerp(t, la, lb);
            return new Vector3f(Mth.cos(angle) * length, 0, Mth.sin(angle) * length);
        }

        // Conserve la vitesse entre les poses et freine aux changements de direction sans dépasser les clés.
        private static Vector3f tangent(Vector3f a, Vector3f b) {
            return new Vector3f(tangent(a.x, b.x), tangent(a.y, b.y), tangent(a.z, b.z));
        }

        private static float tangent(float a, float b) {
            return a * b > 0 ? 2 * a * b / (a + b) : 0;
        }
    }
}
