package com.blackclover.mod.rpg;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.network.BCNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class RpgIdentity {
    private RpgIdentity() {}

    public static boolean create(ServerPlayer player, ManaData data, ResourceLocation characterId,
                                 RpgRace race, RpgKingdom kingdom, CombatStyle style) {
        if (data.rpg().created() || race == null || kingdom == null || style == null || !player.isAlive()) return false;
        RpgCharacters.Character character = RpgCharacters.get(characterId);
        if (character == null || (data.attribute() == null ? !character.magic().offeredToPlayers()
                : character.magic() != data.attribute())) return false;
        boolean newMage = data.attribute() == null;
        data.rpg().create(character.id(), race, kingdom);
        if (newMage) {
            data.setAttribute(character.magic().id());
            data.setMana(data.maxMana());
            if (!GrimoireItem.hasOwnGrimoire(player, character.magic().id())) {
                var grimoire = GrimoireItem.createBound(character.magic(), player);
                if (!player.addItem(grimoire)) player.drop(grimoire, false);
            }
        }
        CombatEngine.selectStyle(player, style);
        RpgStats.applyAttributes(player);
        data.setMana(data.mana());
        BCNetwork.syncMana(player, data);
        return true;
    }
}
