package com.blackclover.mod.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.common.ToolActions;

public enum CombatStyle {
    // Combo au clic : cinq coups, le dernier projette (decision du 7 decembre 2026, qui garde ce combo malgre le
    // GUIDE_04). Budgets du GUIDE_02 (section 3.3) : leger 8 a 10 ticks, moyen 12 a 14, lourd 16 a 24. A l'epee,
    // les clips katana_* de Yami (Blockbench) sont cales sur ces durees et ces contacts. Les deux derniers
    // arguments sont l'avancee et la posture infligee.
    FISTS("fists",
            Technique.strike("jab", 8, 3, 0, 3.5, 2.8, 24, 0.65, 0.6, 8),          // Direct
            Technique.strike("hook", 10, 4, 1, 4.0, 2.9, 40, 0.70, 0.5, 11),       // Crochet
            Technique.strike("kick", 10, 4, 1, 4.5, 3.2, 28, 0.80, 0.7, 12),       // Coup de pied
            Technique.strike("uppercut", 11, 5, 2, 5.0, 2.8, 32, 0.75, 0.6, 14),   // Uppercut
            Technique.strike("finisher", 14, 7, 4, 8.0, 3.3, 43, 2.60, 1.4, 26)),   // Coup final : projette loin
    SWORD("sword",
            Technique.strike("horizontal", 10, 4, 1, 4.3, 3.4, 46, 0.65, 0.7, 10),
            Technique.strike("reverse", 10, 4, 1, 4.6, 3.5, 48, 0.70, 0.6, 11),
            Technique.strike("diagonal", 12, 5, 2, 5.2, 3.6, 27, 0.80, 0.9, 14),
            Technique.strike("circular", 12, 6, 2, 5.6, 3.7, 76, 0.85, 0.5, 15).sweeping(3),
            Technique.strike("cleave", 16, 8, 4, 9.0, 3.85, 38, 2.40, 1.6, 30));   // Coup final

    public static final int COMBO_LENGTH = 5;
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
        // L'Assaut et la Projection occupent le haut de l'echelle, au-dessus du coup final du combo.
        this.heaviest = max * 1.3;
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
