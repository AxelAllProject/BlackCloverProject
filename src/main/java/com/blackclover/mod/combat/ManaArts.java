package com.blackclover.mod.combat;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.StoryLine;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Ce que la Peau de mana ({@link ManaSkin}) et la Zone de mana ({@link ManaZone}) partagent : qui les maitrise, la
 * reserve de mana et la couleur de la magie, pour un joueur comme pour un PNJ.
 */
public final class ManaArts {
    /** Mana sans attribut : le bleu de la jauge. */
    public static final int NEUTRAL = 0x3FA9F5;

    private ManaArts() {}

    /**
     * Un joueur les tient de l'histoire ({@link StoryLine#unlocked}) et doit avoir une magie. Un PNJ les tient de son
     * rang, la meme regle pour tous : la puissance d'un Capitaine ou plus.
     */
    public static boolean masters(LivingEntity entity, StoryUnlock art) {
        if (entity instanceof ServerPlayer player) {
            ManaData data = ManaCapability.get(player).orElse(null);
            return data != null && !player.isSpectator() && data.attribute() != null && StoryLine.unlocked(data.rpg(), art);
        }
        return entity instanceof RpgNpcEntity npc && npc.definition().rank().atLeast(RpgRank.CAPTAIN)
                && NpcEndurance.live(npc);
    }

    public static float mana(LivingEntity entity) {
        if (entity instanceof RpgNpcEntity npc) return npc.mana();
        return entity instanceof ServerPlayer player ? ManaCapability.get(player).map(ManaData::mana).orElse(0f) : 0;
    }

    public static float maxMana(LivingEntity entity) {
        if (entity instanceof RpgNpcEntity npc) return npc.maxMana();
        return entity instanceof ServerPlayer player ? ManaCapability.get(player).map(d -> (float) d.maxMana()).orElse(0f) : 0;
    }

    /** Debite au plus {@code amount} et renvoie ce qui a ete paye. Le mode creatif ne paie rien. */
    public static float spend(LivingEntity entity, float amount) {
        if (entity instanceof ServerPlayer player && player.isCreative()) return amount;
        float paid = Math.min(amount, mana(entity));
        if (paid <= 0) return 0;
        if (entity instanceof RpgNpcEntity npc) npc.spendMana(paid);
        else if (entity instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> {
                data.addMana(-paid);
                RpgProgression.manaSpent(player, data, Mth.ceil(paid));
            });
        }
        return paid;
    }

    public static MagicAttribute magic(LivingEntity entity) {
        if (entity instanceof RpgNpcEntity npc) return MagicAttributes.get(npc.definition().magic());
        return entity instanceof ServerPlayer player ? ManaCapability.get(player).map(ManaData::attribute).orElse(null) : null;
    }

    static int color(LivingEntity entity) {
        MagicAttribute magic = magic(entity);
        return magic == null ? NEUTRAL : magic.color();
    }
}
