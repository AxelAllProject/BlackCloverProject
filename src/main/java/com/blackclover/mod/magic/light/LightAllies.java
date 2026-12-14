package com.blackclover.mod.magic.light;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.rpg.RpgKingdom.Relation;
import com.blackclover.mod.rpg.RpgDiplomacy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Ceux que le protecteur d'Elysia couvre : equipe, familiers, PNJ en relation alliee, joueurs qui ne le combattent pas. */
public final class LightAllies {
    private LightAllies() {}

    public static boolean isAlly(LivingEntity caster, LivingEntity other) {
        if (other == caster || !other.isAlive() || other.isSpectator()) return false;
        if (caster.isAlliedTo(other)) return true;
        if (other instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID())) return true;
        if (caster instanceof RpgNpcEntity npc) {
            if (other instanceof RpgNpcEntity mate) {
                return npc.getTarget() != mate && mate.getTarget() != npc && RpgDiplomacy.between(npc, mate) == Relation.ALLIED;
            }
            return other instanceof ServerPlayer player && friends(npc, player);
        }
        if (!(caster instanceof ServerPlayer player)) return false;
        if (other instanceof RpgNpcEntity npc) return friends(npc, player);
        return other instanceof ServerPlayer mate && (!player.canHarmPlayer(mate)
                || player.getLastHurtByMob() != mate && mate.getLastHurtByMob() != player);
    }

    private static boolean friends(RpgNpcEntity npc, ServerPlayer player) {
        return npc.getTarget() != player && !npc.mayFight(player) && RpgDiplomacy.between(npc, player) == Relation.ALLIED;
    }

    /** Allies a moins de {@code range} blocs du lanceur, sans lui. */
    public static List<LivingEntity> near(LivingEntity caster, double range) {
        if (!(caster.level() instanceof ServerLevel level)) return List.of();
        return level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                other -> isAlly(caster, other) && other.distanceToSqr(caster) <= range * range);
    }

    static List<LivingEntity> in(ServerLevel level, LivingEntity caster, AABB area) {
        return level.getEntitiesOfClass(LivingEntity.class, area, other -> isAlly(caster, other));
    }

    static boolean wounded(LivingEntity caster, double range) {
        return near(caster, range).stream().anyMatch(ally -> ally.getHealth() < ally.getMaxHealth());
    }
}
