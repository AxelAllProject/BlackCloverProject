package com.blackclover.mod.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Server timings and presentation slots shared by player and NPC actions. */
public enum CombatAction {
    // animation, mouvement, pose tenue, recharge, arc de traînee, portee, angle, recul, degats, avancee,
    // posture par contact, contacts
    HEAVY("heavy", 16, 4, 52, 4, 3.7, 44, 1.35, 8.4, 1.0, 30, 7),
    BARRAGE("barrage", 18, 2, 75, 3, 3.1, 36, .22, 2.5, 0, 7, 4, 8, 12),
    RUSH("rush", 12, 2, 46, 0, 3.85, 36, .8, 6.1, 0, 16, 5),
    AIR("air", 12, 2, 38, 2, 3.7, 48, .75, 6.4, 0, 14, 5),
    DIVE("dive", 16, 3, 64, 4, 4.1, 54, 1.05, 7.2, 0, 22, 7),
    GUARD("guard", 12, 0, 42, 0, 0, 0, 0, 0, 0, 0);

    private static final CombatAction[] SLOTS = values();
    private static final Reaction[] REACTIONS = Reaction.values();
    private final String animation;
    private final int ticks;
    private final int hold;
    private final int cooldown;
    private final int arc;
    private final double reach;
    private final double angle;
    private final double recoil;
    private final double damage;
    private final double advance;
    private final double posture;
    private final int[] contacts;

    CombatAction(String animation, int ticks, int hold, int cooldown, int arc, double reach, double angle, double recoil,
                 double damage, double advance, double posture, int... contacts) {
        this.animation = animation;
        this.ticks = ticks;
        this.hold = hold;
        this.cooldown = cooldown;
        this.arc = arc;
        this.reach = reach;
        this.angle = angle;
        this.recoil = recoil;
        this.damage = damage;
        this.advance = advance;
        this.posture = posture;
        this.contacts = contacts;
    }

    public int slot() { return CombatStyle.COMBO_LENGTH + ordinal(); }

    /** Variantes de combo, dans l'ordre de {@link ComboBranch}. Ajoutees apres les reactions. */
    private static final String[] BRANCHES = {"branch_back", "branch_side", "branch_forward"};
    private static final int REACTION_BASE = CombatStyle.COMBO_LENGTH + SLOTS.length;
    private static final int BRANCH_BASE = REACTION_BASE + REACTIONS.length;

    /** Pose de brise-garde, ajoutee apres les variantes pour ne renumeroter aucun creneau existant. */
    private static final int GUARD_BREAK = BRANCH_BASE + BRANCHES.length;

    public static int animationSlots() { return GUARD_BREAK + 1; }

    public static int guardBreakSlot() { return GUARD_BREAK; }

    public static boolean isReaction(int slot) { return slot >= REACTION_BASE && slot < BRANCH_BASE; }

    static int branchSlot(int index) { return BRANCH_BASE + index; }

    /**
     * Poids d'impact du creneau d'animation, sur l'echelle de degats du style : 0 pour le coup le plus
     * leger, 1 pour le plus lourd. Les reactions et la garde valent 0. Le client s'en sert pour la pause
     * visuelle, le serveur pour la secousse ; les deux lisent les memes valeurs de degats.
     *
     * <p>Une branche conserve les degats de l'etape qu'elle remplace, que le creneau ne porte pas. Elle
     * prend donc le poids moyen des etapes qui peuvent brancher : plus juste que le poids d'une etape
     * empruntee, et sans champ supplementaire dans le paquet de pose.</p>
     */
    public static float impactWeight(CombatStyle style, int slot) {
        if (slot < 0 || slot >= animationSlots() || isReaction(slot) || slot == GUARD_BREAK) return 0;
        if (slot >= BRANCH_BASE) return style.branchWeight();
        double damage = slot < CombatStyle.COMBO_LENGTH
                ? style.strike(slot).damage()
                : SLOTS[slot - CombatStyle.COMBO_LENGTH].technique(style).damage();
        return style.impactWeight(damage);
    }

    public static String animation(CombatStyle style, int slot) {
        if (slot < CombatStyle.COMBO_LENGTH) return style.strike(slot).animation();
        if (isReaction(slot)) return REACTIONS[slot - REACTION_BASE].animation;
        if (slot == GUARD_BREAK) return "guard_break";
        if (slot >= BRANCH_BASE) return BRANCHES[slot - BRANCH_BASE];
        return SLOTS[slot - CombatStyle.COMBO_LENGTH].animation;
    }

    boolean availableIn(LivingEntity entity) {
        return availableIn(entity, false);
    }

    /** {@code groundedAir} leve la seule condition d'etre en l'air, pour l'enchainement du coup d'appel. */
    boolean availableIn(LivingEntity entity, boolean groundedAir) {
        if (entity.isPassenger() || entity.isInWaterOrBubble() || entity.isInLava() || entity.isFallFlying()) return false;
        if (entity instanceof Player player && player.getAbilities().flying) return false;
        return switch (this) {
            case AIR -> groundedAir && entity.onGround() || !entity.onGround() && !entity.onClimbable();
            case DIVE -> !entity.onGround() && !entity.onClimbable();
            default -> entity.onGround();
        };
    }

    int cooldown() { return cooldown; }
    int arc() { return arc; }
    int contactCount() { return contacts.length; }

    /**
     * La technique de l'action pour ce style. La garde n'a aucun contact : son tick 2 marque seulement le
     * debut de la protection.
     */
    public Technique technique(CombatStyle style) {
        return new Technique(animation, ticks, contacts.length > 0 ? contacts : new int[]{2}, hold,
                damage * (style == CombatStyle.SWORD ? 1.1 : 1), reach, angle, verticalReach(), recoil, lift(),
                advance, this == DIVE ? 2 : 1, posture);
    }

    private double verticalReach() { return this == DIVE ? 3.5 : this == AIR ? 2.65 : 1.45; }
    private double lift() { return this == HEAVY ? .43 : this == DIVE ? .24 : 0; }
    boolean heavyImpact() { return this == HEAVY || this == DIVE; }

    public enum Reaction {
        RECOIL("recoil", 5), LAUNCHED("launched", 10), LAND("land", 6),
        /**
         * Ouverture apres une parade parfaite. Valeur ajoutee en fin d'enumeration pour ne decaler
         * aucun creneau existant.
         *
         * <p>Le clip dedie reste a produire. Son nom propre est conserve : la table de liaison des
         * animations indexe par {@code style.animation}, donc emprunter le nom de {@code launched}
         * rendrait les deux reactions indiscernables. Le repli se declare dans cette table, en faisant
         * pointer {@code <style>.stagger} vers un clip existant, pas en renommant le creneau. Sans
         * entree ni clip, la reaction ne pose rien et l'ouverture se lit a l'arret de l'attaquant.</p>
         */
        STAGGER("stagger", 10),
        /** Rencontre de deux coups de poids comparable. */
        CLASH("clash", 10),
        /** Deviation d'une attaque dans la fenetre de parade. */
        PARRY("parry_perfect", 8);

        private final String animation;
        final int ticks;

        Reaction(String animation, int ticks) {
            this.animation = animation;
            this.ticks = ticks;
        }

        public int slot() { return CombatStyle.COMBO_LENGTH + SLOTS.length + ordinal(); }
    }
}
