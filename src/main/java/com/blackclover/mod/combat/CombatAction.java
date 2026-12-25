package com.blackclover.mod.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Techniques au clavier, communes au joueur et aux PNJ (GUIDE_04) : l'Assaut (X), la Projection (W) et la
 * garde d'esquive (C maintenu). Les durees et les contacts suivent les clips de
 * {@code combat_commandes.animation.json} : l'arret a l'impact y est deja, la pose tenue aussi.
 */
public enum CombatAction {
    // animation, mouvement, pose tenue, recharge, arc de trainee, portee, angle, recul, degats, avancee,
    // posture par contact, contacts
    ASSAULT("assault", 41, 0, 80, 4, 3.6, 50, .25, 3.6, 0, 9, 5, 12, 19, 31),
    PROJECTION("projection", 18, 0, 50, 4, 3.7, 44, 1.6, 7.5, .6, 26, 7),
    /** Garde d'esquive. Sans contact : son tick 2 marque le debut de la protection. */
    GUARD("evade_stance", 20, 0, 6, 0, 0, 0, 0, 0, 0, 0);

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

    private static final int REACTION_BASE = CombatStyle.COMBO_LENGTH + SLOTS.length;
    /** Pose de brise-garde, apres les reactions. */
    private static final int GUARD_BREAK = REACTION_BASE + REACTIONS.length;

    public static int animationSlots() { return GUARD_BREAK + 1 + CastGesture.count(); }

    public static int guardBreakSlot() { return GUARD_BREAK; }

    public static boolean isReaction(int slot) { return slot >= REACTION_BASE && slot < GUARD_BREAK; }

    /**
     * Poids d'impact du creneau d'animation, sur l'echelle de degats du style : 0 pour le coup le plus
     * leger, 1 pour le plus lourd. Les reactions et la garde valent 0. Le client s'en sert pour la pause
     * visuelle, le serveur pour la secousse ; les deux lisent les memes valeurs de degats.
     */
    public static float impactWeight(CombatStyle style, int slot) {
        if (slot < 0 || slot >= animationSlots() || isReaction(slot) || slot >= GUARD_BREAK || slot == GUARD.slot()) return 0;
        double damage = slot < CombatStyle.COMBO_LENGTH
                ? style.strike(slot).damage()
                : SLOTS[slot - CombatStyle.COMBO_LENGTH].technique(style).damage();
        return style.impactWeight(damage);
    }

    /** Contact du creneau a vitesse 1, en ticks depuis le debut du coup ; 0 sans contact (garde, reactions). */
    public static int baseImpact(CombatStyle style, int slot) {
        if (slot < CombatStyle.COMBO_LENGTH) return style.strike(slot).impactTick();
        int action = slot - CombatStyle.COMBO_LENGTH;
        return action < SLOTS.length && SLOTS[action].contacts.length > 0 ? SLOTS[action].contacts[0] : 0;
    }

    public static String animation(CombatStyle style, int slot) {
        if (slot < CombatStyle.COMBO_LENGTH) return style.strike(slot).animation();
        if (isReaction(slot)) return REACTIONS[slot - REACTION_BASE].animation;
        if (slot == GUARD_BREAK) return "guard_break";
        if (slot > GUARD_BREAK) return CastGesture.at(slot).animation();
        return SLOTS[slot - CombatStyle.COMBO_LENGTH].animation;
    }

    /** Hors eau, monture et vol ; l'Assaut et la Projection partent du sol, la garde se prend partout. */
    boolean availableIn(LivingEntity entity) {
        if (entity.isPassenger() || entity.isInWaterOrBubble() || entity.isInLava() || entity.isFallFlying()) return false;
        if (entity instanceof Player player && player.getAbilities().flying) return false;
        return entity.onGround() || this == GUARD;
    }

    int cooldown() { return cooldown; }
    int arc() { return arc; }
    int contactCount() { return contacts.length; }

    /** La technique de l'action pour ce style. L'Assaut touche jusqu'a deux cibles par contact. */
    public Technique technique(CombatStyle style) {
        return new Technique(animation, ticks, contacts.length > 0 ? contacts : new int[]{2}, hold,
                damage * (style == CombatStyle.SWORD ? 1.1 : 1), reach, angle, 1.6, recoil, lift(),
                advance, this == ASSAULT ? 2 : 1, posture);
    }

    private double lift() { return this == PROJECTION ? .55 : 0; }

    /** Attaques qui se chargent visiblement chez les PNJ (GUIDE_04, section 7). */
    boolean telegraphed() { return this == PROJECTION || this == ASSAULT; }

    public enum Reaction {
        RECOIL("recoil", 5), LAUNCHED("launched", 10), LAND("land", 6),
        /** Ouverture apres une parade parfaite ; repli sur un clip existant dans la table des animations. */
        STAGGER("stagger", 10),
        /** Rencontre de deux coups de poids comparable. */
        CLASH("clash", 10),
        /** Deviation d'une attaque dans la fenetre de parade. */
        PARRY("parry_perfect", 8),
        /** Coup arrete depuis la garde d'esquive quand l'esquive n'est pas sortie. */
        BLOCK("block", 7),
        /** Arrivee d'une esquive par teleportation depuis la garde. */
        EVADE("evade", 8);

        private final String animation;
        final int ticks;

        Reaction(String animation, int ticks) {
            this.animation = animation;
            this.ticks = ticks;
        }

        public int slot() { return CombatStyle.COMBO_LENGTH + SLOTS.length + ordinal(); }
    }
}
