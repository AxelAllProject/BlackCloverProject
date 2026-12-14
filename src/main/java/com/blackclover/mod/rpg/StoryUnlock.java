package com.blackclover.mod.rpg;

import java.util.Locale;

/** Capacites ouvertes par un chapitre termine. Les formes d'un personnage s'ajoutent ici avec le personnage. */
public enum StoryUnlock {
    /** Passif : une couche de mana absorbe une part des degats. */
    MANA_SKIN,
    /** Actif : le mana ambiant renforce et deplace les competences compatibles. */
    MANA_ZONE;

    public String id() { return name().toLowerCase(Locale.ROOT); }
}
