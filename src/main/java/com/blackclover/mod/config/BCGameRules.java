package com.blackclover.mod.config;

import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;

public final class BCGameRules {
    /** /gamerule bcSpellDestruction false : les sorts ne cassent plus de blocs. */
    public static final GameRules.Key<GameRules.BooleanValue> SPELL_DESTRUCTION =
            GameRules.register("bcSpellDestruction", GameRules.Category.MISC, GameRules.BooleanValue.create(true));

    private BCGameRules() {}

    public static void init() {}

    public static boolean destructionAllowed(Level level) {
        return BCConfig.SPELL_DESTRUCTION.get() && level.getGameRules().getBoolean(SPELL_DESTRUCTION);
    }
}
