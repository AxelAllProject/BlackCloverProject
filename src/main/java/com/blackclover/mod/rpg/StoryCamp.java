package com.blackclover.mod.rpg;

import java.util.Locale;

/**
 * Camp choisi a la creation, qui decide de la ligne d'histoire suivie (docs/gameplay/PROGRESSION.md). Les royaumes
 * humains suivent les chevaliers-mages ; une race demon, le personnage de Lucifero ou le royaume de Spade, tenu par
 * la Triade noire, suivent l'Enfer.
 */
public enum StoryCamp {
    KNIGHTS, ABYSS;

    public String id() { return name().toLowerCase(Locale.ROOT); }

    /** Camp du joueur, ou null tant que son personnage n'est pas cree. */
    public static StoryCamp of(RpgProfile profile) {
        if (profile == null || !profile.created()) return null;
        boolean devil = profile.race() == RpgRace.DEVIL || RpgCharacters.LUCIFERO.id().equals(profile.character());
        return devil || profile.kingdom() == RpgKingdom.SPADE ? ABYSS : KNIGHTS;
    }
}
