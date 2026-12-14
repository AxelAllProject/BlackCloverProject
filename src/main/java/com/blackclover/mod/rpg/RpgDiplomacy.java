package com.blackclover.mod.rpg;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.rpg.RpgKingdom.Relation;
import net.minecraft.server.level.ServerPlayer;

public final class RpgDiplomacy {
    private RpgDiplomacy() {}

    public static Relation between(RpgNpcEntity npc, ServerPlayer player) {
        RpgProfile profile = ManaCapability.get(player).map(data -> data.rpg()).orElse(null);
        Relation story = StoryLine.relation(profile, npc.definition());
        if (story != null) return story;
        int reputation = profile == null ? 0 : profile.reputation(npc.definition().kingdom());
        if (reputation <= RpgConfig.REPUTATION_HOSTILE.get()) return Relation.HOSTILE;
        if (reputation >= RpgConfig.REPUTATION_FRIENDLY.get()) return Relation.ALLIED;
        Relation relation = npc.definition().kingdom().relationTo(profile == null ? null : profile.kingdom());
        return switch (npc.definition().behavior()) {
            case DIPLOMATIC -> relation;
            case DEFENSIVE -> relation == Relation.HOSTILE ? Relation.NEUTRAL : relation;
            case HOSTILE -> relation == Relation.ALLIED ? relation : Relation.HOSTILE;
        };
    }

    public static Relation between(RpgNpcEntity a, RpgNpcEntity b) {
        return between(a.definition(), b.definition());
    }

    public static Relation between(RpgNpcDefinition a, RpgNpcDefinition b) {
        if (a.faction().equals(b.faction())) return Relation.ALLIED;
        if (a.hostileToFaction(b.faction()) || b.hostileToFaction(a.faction())) return Relation.HOSTILE;
        return a.kingdom().relationTo(b.kingdom());
    }

    static void onProvoked(RpgNpcEntity npc, ServerPlayer player, RpgProfile profile) {
        if (between(npc, player) != Relation.HOSTILE) {
            profile.adjustReputation(npc.definition().kingdom(), -RpgConfig.REPUTATION_AGGRESSION.get());
        }
    }

    static void onVictory(RpgNpcEntity npc, RpgProfile profile) {
        RpgKingdom kingdom = npc.definition().kingdom();
        // L'Oeil et les elfes vivent a Clover sans le servir : les combattre ne trahit pas le royaume, au contraire.
        if (StoryLine.elvenCause(npc.definition())) {
            if (StoryLine.relation(profile, npc.definition()) == Relation.HOSTILE) {
                profile.adjustReputation(profile.kingdom(), RpgConfig.REPUTATION_VICTORY.get());
            }
            return;
        }
        // Une cible du chapitre en cours ne coute rien : l'histoire l'exige.
        if (!StoryLine.hunted(profile, npc.definition())) {
            profile.adjustReputation(kingdom, -RpgConfig.REPUTATION_AGGRESSION.get());
        }
        for (RpgKingdom other : RpgKingdom.values()) {
            if (other.relationTo(kingdom) == Relation.HOSTILE) {
                profile.adjustReputation(other, RpgConfig.REPUTATION_VICTORY.get());
            }
        }
    }
}
