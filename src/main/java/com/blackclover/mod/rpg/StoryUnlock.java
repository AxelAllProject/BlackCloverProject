package com.blackclover.mod.rpg;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * Capacites ouvertes par un chapitre termine. Les formes d'un personnage s'ajoutent ici avec le personnage, en nommant
 * sa magie : la capacite n'est alors annoncee et affichee qu'a ceux qui la portent.
 */
public enum StoryUnlock {
    /** Passif : une couche de mana absorbe une part des degats. */
    MANA_SKIN,
    /** Actif : le mana ambiant renforce et deplace les competences compatibles. */
    MANA_ZONE,
    /** Patry : l'elfe noir, puis le protecteur d'Elysia. */
    PATRY_DARK_ELF("light"),
    PATRY_PROTECTOR("light"),
    /** Les cinq formes de Nacht (docs/gameplay/NACHT.md, section 4). */
    UNION_CANIS("shadow"), UNION_EQUUS("shadow"), UNION_FELIS("shadow"), UNION_GALLUS("shadow"), UNION_FOUR("shadow"),
    /** Lucifero : la puissance entiere de son demi-corps (docs/gameplay/LUCIFERO.md, section 12). */
    LUCIFERO_FULL_POWER("gravity");

    private final String magic;

    /** Capacite commune a toutes les magies. */
    StoryUnlock() { this(null); }

    /** @param magic chemin de la magie qui porte cette capacite, par exemple {@code "light"} */
    StoryUnlock(String magic) { this.magic = magic; }

    /** Cette capacite concerne-t-elle un porteur de cette magie (null : sans magie) ? */
    public boolean concerns(ResourceLocation attribute) {
        return magic == null || attribute != null && attribute.equals(ResourceLocation.fromNamespaceAndPath("blackclover", magic));
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
}
