package com.blackclover.mod.combat;

import com.blackclover.mod.magic.Spell;

/**
 * Gestes de sort communs a tous les corps (tools/anim/cast_poses.py). Purement visuels : ils passent par le canal des
 * poses de melee, que tous les rendus lisent deja, et ne changent ni la duree ni l'engagement du sort. Un corps qui a son
 * propre clip pour ce sort le garde (voir {@code CombatClient.receive}).
 */
public enum CastGesture {
    /** Paume lancee devant soi : projectile, rayon, visee. */
    PUSH("push", 13, 3, 0),
    /** Revers qui ouvre un demi-cercle : salves et croissants. */
    SWEEP("sweep", 14, 3, 0),
    /** Bras jete vers le ciel : zones et effets venus d'en haut. */
    RAISE("raise", 17, 4, 0),
    /** Paume plaquee au sol. */
    SLAM("slam", 18, 4, 0),
    /** Bras croises puis ouverts : effet autour du lanceur. */
    BURST("burst", 16, 4, 0),
    /** Pose tenue pendant la charge, entretenue par le serveur tant qu'elle dure. */
    CHARGE("charge", 17, 5, 9);

    private static final CastGesture[] VALUES = values();
    private final String animation;
    final int ticks, contact, hold;

    CastGesture(String animation, int ticks, int contact, int hold) {
        this.animation = "cast." + animation;
        this.ticks = ticks;
        this.contact = contact;
        this.hold = hold;
    }

    /** Nom du clip, sans le style : le meme geste se joue arme ou mains nues. */
    public String animation() { return animation; }

    /** Creneau de pose, apres ceux de la melee. */
    public int slot() { return CombatAction.guardBreakSlot() + 1 + ordinal(); }

    /** Geste de ce creneau de pose, ou null pour un coup de melee. */
    public static CastGesture at(int slot) {
        int index = slot - CombatAction.guardBreakSlot() - 1;
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    static int count() { return VALUES.length; }

    /** Geste d'un sort ; null pour un sort qui a sa propre mise en scene, ou qui deplace aussitot le lanceur. */
    public static CastGesture of(Spell spell) {
        String id = spell.id();
        if (id.endsWith("_bolt")) return PUSH;
        if (id.endsWith("_field")) return id.contains("_earth_") || id.contains("_ice_") ? SLAM : RAISE;
        return switch (id) {
            case "time_acceleration", "shadow_dive", "shadow_corridor",
                 "arrows_of_judgment", "devil_king_gravity", "unite_four_devils",
                 "dark_cloaked_slash", "death_thrust", "ki_perception", "black_hole", "black_moon", "dimension_slash" -> null;
            case "light_sword_of_judgment", "bright_judgment_whip", "condensed_time", "dawn_crescent" -> SWEEP;
            case "chrono_stasis_grigora", "chrono_anastasis", "chrono_cataclysm", "gravity_reversal", "crown_of_blades" -> RAISE;
            case "gravity_crush", "shadow_bind", "dark_garden_invitation", "monument_of_atonement" -> SLAM;
            case "chrono_burst", "time_reversal", "healing_ray_of_light", "gravity_ring", "dark_prison_hunting_ground",
                 "unite_canis", "unite_equus", "unite_felis", "unite_gallus" -> BURST;
            default -> PUSH;
        };
    }
}
