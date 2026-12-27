package com.blackclover.mod.client;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** Teinte des effets de combat communs : celle de la magie du combattant, melee a la teinte neutre de l'effet. */
public final class CombatColors {
    private static final float TINT = .72f;

    private CombatColors() {}

    public static int of(LivingEntity entity, int neutral) {
        MagicAttribute magic = entity instanceof RpgNpcEntity npc ? npc.magic()
                : entity == Minecraft.getInstance().player ? ClientManaData.attribute() : null;
        return magic == null ? neutral : mix(neutral, magic.color());
    }

    private static int mix(int a, int b) {
        int r = Math.round(Mth.lerp(TINT, a >> 16 & 255, b >> 16 & 255));
        int g = Math.round(Mth.lerp(TINT, a >> 8 & 255, b >> 8 & 255));
        int blue = Math.round(Mth.lerp(TINT, a & 255, b & 255));
        return r << 16 | g << 8 | blue;
    }
}
