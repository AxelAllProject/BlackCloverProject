package com.blackclover.mod.rpg;

import net.minecraft.network.chat.Component;

/**
 * Renommee de combat : elle ne vient que des victoires contre des PNJ et des exploits d'histoire, et ne baisse jamais.
 * Plus elle est haute, plus les factions ennemies envoient de monde au joueur ({@link StoryLine#spawnChance}).
 */
public final class StoryFame {
    public static final int MAX = 1_000_000;
    private static final int[] TIERS = {0, 40, 150, 400, 900, 2000, 4000};

    private StoryFame() {}

    public static int tier(int fame) {
        int tier = 0;
        while (tier + 1 < TIERS.length && fame >= TIERS[tier + 1]) tier++;
        return tier;
    }

    /** Renommee du prochain titre, 0 une fois le dernier atteint. */
    public static int next(int fame) {
        int tier = tier(fame);
        return tier + 1 < TIERS.length ? TIERS[tier + 1] : 0;
    }

    public static Component title(int fame) { return Component.translatable("rpg.blackclover.fame." + tier(fame)); }

    /**
     * Renommee d'une victoire : 5 pour un bandit, une cinquantaine pour un capitaine, 70 pour un demon supreme. Un
     * adversaire nettement plus faible (trois paliers) ne rapporte plus que le quart : on ne devient pas celebre en
     * chassant des debutants.
     */
    public static int earned(double defeated, double winner) {
        double base = 3 + 2 * Math.pow(Math.max(0, defeated), 1.6);
        if (winner - defeated >= 3) base /= 4;
        return Math.max(1, (int) Math.round(base * RpgConfig.FAME_MULTIPLIER.get()));
    }
}
