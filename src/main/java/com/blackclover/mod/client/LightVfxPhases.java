package com.blackclover.mod.client;

import net.minecraft.util.Mth;

/**
 * Frise visuelle des techniques de lumiere, deduite de l'age et de la duree de vie des
 * {@link com.blackclover.mod.entity.LightEffectEntity}. Calcul pur, sans dependance client : le rendu
 * ({@link LightTechniqueFx}) s'en sert, les GameTests le verifient contre la frise serveur de
 * {@code LightCombat} (voir {@code .maestro/lots/lumiere-refonte/11-competences.md}).
 *
 * <p>Rien ici n'arbitre : ces instants ne font que caler l'image sur les decisions deja prises par le
 * serveur (tirs, toucher, soins).</p>
 */
public final class LightVfxPhases {
    /** Duree de vie de l'orbe d'eclair d'indice 0 : {@code spawn(FLASH, ..., 23 - k)}. */
    public static final int FLASH_FIRST_LIFETIME = 23;
    public static final int FLASH_ORBS = 5;
    /** Frise de reference du rayon apres la liberation : 22 ticks. */
    public static final float SHAFT_TIMELINE = 22;
    public static final float SHAFT_SWELL_END = 4;
    public static final float SHAFT_HOLD_END = 12;
    public static final float SHAFT_FILAMENT_END = 17;
    /** Diametre du filet au depart, rapporte au diametre plein (0,3 sur 2,6 blocs). */
    public static final float SHAFT_THREAD = .3f / 2.6f;
    /** Ticks de dispersion des perles du soin, a la fin de la vie de l'effet. */
    public static final int HEAL_DISPERSE = 6;
    public static final int HEAL_APPEAR = 8;

    private LightVfxPhases() {}

    /**
     * Indice de tir {@code k} d'une orbe d'eclair, retrouve par sa duree de vie (23 - k), ou -1 si la
     * duree ne suit pas la frise (ancien serveur, autre lanceur) : l'orbe reste alors sans goutte.
     */
    public static int flashIndex(int lifetime) {
        int k = FLASH_FIRST_LIFETIME - lifetime;
        return k >= 0 && k < FLASH_ORBS ? k : -1;
    }

    /** Age de l'orbe {@code k} quand elle s'etire en goutte (tick serveur 12 + 3k, nee a 7 + k). */
    public static int flashDropAge(int k) { return 5 + 2 * k; }

    /** Age de l'orbe {@code k} au faisceau (tick serveur 14 + 3k). */
    public static int flashBeamAge(int k) { return 7 + 2 * k; }

    /** Tick serveur de naissance de l'orbe {@code k}. */
    public static int flashSpawnTick(int k) { return 7 + k; }

    /** Age ramene a la frise de 22 ticks du rayon, quelle que soit la duree de vie envoyee. */
    public static float shaftTime(float age, int lifetime) {
        return age * SHAFT_TIMELINE / Math.max(1, lifetime);
    }

    /** Diametre de la colonne, de 0 a 1 (1 = 2,6 blocs) : filet, gonflement en 4 ticks, tenue. */
    public static float shaftWidth(float u) {
        if (u < SHAFT_SWELL_END) return SHAFT_THREAD + (1 - SHAFT_THREAD) * smooth(u / SHAFT_SWELL_END);
        if (u < SHAFT_HOLD_END) return 1;
        return SHAFT_THREAD;
    }

    /** Vrai une fois la tenue finie : seul le filament (coeur du maillage) reste. */
    public static boolean shaftFilament(float u) { return u >= SHAFT_HOLD_END; }

    /** Opacite de la colonne : pleine jusqu'au filament, qui palit puis s'efface sur la retombee. */
    public static float shaftAlpha(float u) {
        if (u < SHAFT_HOLD_END) return 1;
        if (u < SHAFT_FILAMENT_END) return 1 - .45f * (u - SHAFT_HOLD_END) / (SHAFT_FILAMENT_END - SHAFT_HOLD_END);
        return .55f * Mth.clamp(1 - (u - SHAFT_FILAMENT_END) / (SHAFT_TIMELINE - SHAFT_FILAMENT_END), 0, 1);
    }

    /**
     * Rayon de l'essaim de perles du soin (blocs) : il apparait a 1,3, converge vers 0,35 pendant le soin,
     * puis s'ouvre a 1,8 sur les {@link #HEAL_DISPERSE} derniers ticks.
     */
    public static float healRadius(float age, int lifetime) {
        float disperse = lifetime - HEAL_DISPERSE;
        if (age >= disperse) return .35f + 1.45f * smooth((age - disperse) / HEAL_DISPERSE);
        return 1.3f - .95f * smooth(Mth.clamp(age / Math.max(1, disperse), 0, 1));
    }

    /** Opacite d'une perle : apparition echelonnee sur 8 ticks, extinction sur la dispersion. */
    public static float healAlpha(float age, int lifetime, int pearl, int pearls) {
        float appear = Mth.clamp((age - HEAL_APPEAR * pearl / (float) Math.max(1, pearls)) / 2, 0, 1);
        float disperse = lifetime - HEAL_DISPERSE;
        float fade = age >= disperse ? 1 - (age - disperse) / HEAL_DISPERSE : 1;
        return appear * Mth.clamp(fade, 0, 1);
    }

    public static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
