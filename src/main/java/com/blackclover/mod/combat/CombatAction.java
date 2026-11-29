package com.blackclover.mod.combat;

import com.blackclover.mod.combat.CombatStyle.Strike;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Server timings and presentation slots shared by player and NPC actions. */
public enum CombatAction {
    HEAVY("heavy", 14, 52, 4, 3.7, 44, 1.35, 8.4, 6),
    BARRAGE("barrage", 17, 75, 3, 3.1, 36, .22, 2.5, 4, 8, 12),
    RUSH("rush", 12, 46, 0, 3.85, 36, .8, 6.1, 5),
    AIR("air", 12, 38, 2, 3.7, 48, .75, 6.4, 5),
    DIVE("dive", 16, 64, 4, 4.1, 54, 1.05, 7.2, 7),
    GUARD("guard", 12, 42, 0, 0, 0, 0, 0);

    private static final CombatAction[] SLOTS = values();
    private static final Reaction[] REACTIONS = Reaction.values();
    private final String animation;
    private final int ticks;
    private final int cooldown;
    private final int arc;
    private final double reach;
    private final double angle;
    private final double recoil;
    private final double damage;
    private final int[] contacts;

    CombatAction(String animation, int ticks, int cooldown, int arc, double reach, double angle, double recoil,
                 double damage, int... contacts) {
        this.animation = animation;
        this.ticks = ticks;
        this.cooldown = cooldown;
        this.arc = arc;
        this.reach = reach;
        this.angle = angle;
        this.recoil = recoil;
        this.damage = damage;
        this.contacts = contacts;
    }

    public int slot() { return CombatStyle.COMBO_LENGTH + ordinal(); }

    public static int animationSlots() { return CombatStyle.COMBO_LENGTH + SLOTS.length + REACTIONS.length; }

    public static boolean isReaction(int slot) { return slot >= CombatStyle.COMBO_LENGTH + SLOTS.length; }

    public static String animation(CombatStyle style, int slot) {
        if (slot < CombatStyle.COMBO_LENGTH) return style.strike(slot).animation();
        if (isReaction(slot)) return REACTIONS[slot - CombatStyle.COMBO_LENGTH - SLOTS.length].animation;
        return SLOTS[slot - CombatStyle.COMBO_LENGTH].animation;
    }

    boolean availableIn(LivingEntity entity) {
        if (entity.isPassenger() || entity.isInWaterOrBubble() || entity.isInLava() || entity.isFallFlying()) return false;
        if (entity instanceof Player player && player.getAbilities().flying) return false;
        return switch (this) {
            case AIR, DIVE -> !entity.onGround() && !entity.onClimbable();
            default -> entity.onGround();
        };
    }

    int cooldown() { return cooldown; }
    int ticks() { return ticks; }
    int arc() { return arc; }
    int contactCount() { return contacts.length; }
    int contact(int index) { return contacts[index]; }

    Strike strike(CombatStyle style) {
        return new Strike(animation, ticks, contacts.length > 0 ? contacts[0] : 2,
                damage * (style == CombatStyle.SWORD ? 1.1 : 1), reach, angle, recoil);
    }

    double verticalReach() { return this == DIVE ? 3.5 : this == AIR ? 2.65 : 1.45; }
    double lift() { return this == HEAVY ? .43 : this == DIVE ? .24 : 0; }
    boolean heavyImpact() { return this == HEAVY || this == DIVE; }

    public enum Reaction {
        RECOIL("recoil", 5), LAUNCHED("launched", 10), LAND("land", 6);

        private final String animation;
        final int ticks;

        Reaction(String animation, int ticks) {
            this.animation = animation;
            this.ticks = ticks;
        }

        public int slot() { return CombatStyle.COMBO_LENGTH + SLOTS.length + ordinal(); }
    }
}
