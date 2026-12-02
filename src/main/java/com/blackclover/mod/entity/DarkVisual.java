package com.blackclover.mod.entity;

import net.minecraft.world.phys.Vec3;

/**
 * Ce que le rendu attend de l'entite visuelle {@code blackclover:dark_effect}. Les modeles pointent
 * vers -Z et l'entite ne tourne pas, comme {@link LightEffectEntity}.
 */
public interface DarkVisual {
    /** Le modele, et les clips que l'entite doit jouer. */
    enum Form {
        /** Onde : animation.slash puis animation.idle. */
        TRAIL("dark_trail"),
        /** Fente : animation.open, animation.idle, puis animation.close sur les 8 derniers ticks. */
        RIFT("dark_rift"),
        /** Coeur du trou noir : animation.idle. */
        SPHERE("dark_effect"),
        /** Lune noire : animation.idle, portee par {@link #anchorId()}. */
        MOON("dark_effect"),
        /** Impact : animation.burst, 8 ticks de vie. */
        BURST("dark_effect");

        private final String model;

        Form(String model) { this.model = model; }

        public String model() { return model; }
    }

    Form form();

    float scale();

    /** Direction du modele, normee. Pour une fente : la normale de son plan. */
    Vec3 heading();

    /** Roulis autour de la direction, en degres. */
    float roll();

    /** Vitesse de defilement du modele, en blocs par tick (0 : immobile). L'entite reste a son origine. */
    float speed();

    /** Distance au bout de laquelle le defilement s'arrete. */
    float distance();

    /** Entite que l'effet suit a l'ecran (Lune), ou -1. */
    int anchorId();

    int lifetime();
}
