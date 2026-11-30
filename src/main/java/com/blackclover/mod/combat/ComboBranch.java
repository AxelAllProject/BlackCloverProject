package com.blackclover.mod.combat;

import com.blackclover.mod.config.BCConfig;

/**
 * Variante de combo ouverte par la direction maintenue au moment du clic. Elle conserve les degats, la
 * portee et le timing du coup de l'etape : seuls l'animation, l'angle, la direction du recul et le
 * deplacement du lanceur changent.
 *
 * <p>Chaque branche a son propre creneau d'animation, apres les reactions dans la grille. Le creneau ne
 * porte pas les degats de l'etape remplacee : la pause visuelle du client prend le poids moyen des
 * etapes qui branchent, voir {@link CombatAction#impactWeight}.</p>
 */
public enum ComboBranch {
    NONE, BACK, SIDE_LEFT, SIDE_RIGHT, FORWARD;

    /** Avant et arriere priment sur le lateral quand deux axes sont tenus. */
    public static ComboBranch of(int forward, int left) {
        if (!BCConfig.COMBO_BRANCHES.get()) return NONE;
        if (forward > 0) return FORWARD;
        if (forward < 0) return BACK;
        if (left > 0) return SIDE_LEFT;
        if (left < 0) return SIDE_RIGHT;
        return NONE;
    }

    /** Creneau d'animation de la variante, ou l'etape elle-meme quand aucune direction n'est tenue. */
    public int slot(int step) {
        return switch (this) {
            case BACK -> CombatAction.branchSlot(0);
            case SIDE_LEFT, SIDE_RIGHT -> CombatAction.branchSlot(1);
            case FORWARD -> CombatAction.branchSlot(2);
            case NONE -> step;
        };
    }

    public boolean lateral() { return this == SIDE_LEFT || this == SIDE_RIGHT; }

    /** Le contournement balaie plus large, le recul frappe plus serre. */
    public double angleFactor() {
        return lateral() ? 1.4 : this == BACK ? .8 : 1;
    }

    /** Rotation du recul inflige, en radians : le contournement pousse la cible de cote. */
    public float recoilTurn() {
        return this == SIDE_LEFT ? .61f : this == SIDE_RIGHT ? -.61f : 0;
    }
}
