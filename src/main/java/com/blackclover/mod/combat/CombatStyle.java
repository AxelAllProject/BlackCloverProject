package com.blackclover.mod.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.common.ToolActions;

public enum CombatStyle {
    // Coups de base du GUIDE_04 : trois frappes qui s'alternent, sans projection. Durees et contacts des clips
    // base_1 a base_3, arret a l'impact compris : 12 ticks et contact au tick 6, au rythme de la video de
    // reference (preparation 4, frappe 2, pose tenue 4, retour 2). Les deux styles frappent au meme tick, ce que
    // le clash suppose. Les deux derniers arguments sont l'avancee et la posture infligee.
    FISTS("fists",
            Technique.strike("base_1", 12, 6, 0, 3.6, 2.9, 30, 0.14, 0.5, 9),
            Technique.strike("base_2", 12, 6, 0, 3.9, 2.9, 36, 0.16, 0.5, 10),
            Technique.strike("base_3", 12, 6, 0, 4.3, 3.1, 32, 0.22, 0.6, 11)),
    SWORD("sword",
            Technique.strike("base_1", 12, 6, 0, 4.3, 3.4, 46, 0.14, 0.6, 10),
            Technique.strike("base_2", 12, 6, 0, 4.6, 3.5, 48, 0.16, 0.6, 11),
            Technique.strike("base_3", 12, 6, 0, 5.0, 3.6, 60, 0.2, 0.7, 12).sweeping(2));

    public static final int COMBO_LENGTH = 3;
    private final String id;
    private final Technique[] strikes;
    private final double lightest;
    private final double heaviest;

    CombatStyle(String id, Technique... strikes) {
        this.id = id;
        this.strikes = strikes;
        double min = strikes[0].damage();
        double max = strikes[0].damage();
        for (Technique strike : strikes) {
            min = Math.min(min, strike.damage());
            max = Math.max(max, strike.damage());
        }
        this.lightest = min;
        // L'Assaut et la Projection occupent le haut de l'echelle : un coup de base reste un coup leger.
        this.heaviest = max * 1.8;
    }

    public String id() { return id; }
    /** Coup de l'etape {@code step} du combo. */
    public Technique strike(int step) { return strikes[step]; }

    /**
     * Poids d'un impact sur l'echelle du style : 0 pour son coup le plus leger, 1 pour le plus lourd.
     * Echelle commune a la pause visuelle et a l'intensite de la secousse.
     */
    public float impactWeight(double damage) {
        if (heaviest - lightest < 1.0e-4) return 1;
        return (float) Mth.clamp((damage - lightest) / (heaviest - lightest), 0, 1);
    }

    public boolean matches(ItemStack item) {
        return this == FISTS ? item.isEmpty() : item.getItem() instanceof SwordItem || item.canPerformAction(ToolActions.SWORD_SWEEP);
    }
}
