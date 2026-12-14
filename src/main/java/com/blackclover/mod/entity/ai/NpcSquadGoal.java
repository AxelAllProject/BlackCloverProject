package com.blackclover.mod.entity.ai;

import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Hors combat, un mage sans nom suit le plus grade de son groupe. Le chef, lui, se promene. */
public final class NpcSquadGoal extends Goal {
    private static final double FOLLOW = 6, CLOSE = 3.5;

    private final RpgNpcEntity npc;
    private RpgNpcEntity leader;
    private long nextCheck;

    public NpcSquadGoal(RpgNpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        long now = npc.level().getGameTime();
        if (npc.squad() == null || npc.getTarget() != null || now < nextCheck) return false;
        nextCheck = now + 30 + npc.getRandom().nextInt(20);
        leader = npc.squadLeader();
        return leader != npc && leader != null && npc.distanceToSqr(leader) > FOLLOW * FOLLOW;
    }

    @Override
    public boolean canContinueToUse() {
        return npc.getTarget() == null && leader != null && leader.isAlive() && leader.level() == npc.level()
                && npc.distanceToSqr(leader) > CLOSE * CLOSE && !npc.getNavigation().isDone();
    }

    @Override
    public void start() { npc.getNavigation().moveTo(leader, 1); }

    @Override
    public void tick() {
        if (npc.tickCount % 20 == 0) npc.getNavigation().moveTo(leader, npc.distanceToSqr(leader) > 196 ? 1.25 : 1);
    }

    @Override
    public void stop() {
        npc.getNavigation().stop();
        leader = null;
    }
}
