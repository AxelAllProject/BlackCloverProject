package com.blackclover.mod.entity.ai;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.rpg.RpgNpcDefinition.CombatProfile;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;

/** One server-side movement goal for all NPC combat profiles. */
public final class NpcCombatGoal extends Goal {
    private static final Spell.NpcUse DEFAULT_SPELL_USE = new Spell.NpcUse(Spell.NpcRole.RANGED, 0, 24);
    private final RpgNpcEntity npc;
    private final NpcDash dash = new NpcDash();
    private LivingEntity opponent;
    private long nextDecision;
    private long nextSpell;
    private long nextPath;
    private long nextProjectileScan;
    private long castingUntil;
    private long lastSeen;
    private boolean opened;

    public NpcCombatGoal(RpgNpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = npc.getTarget();
        return target != null && npc.mayFight(target) && !TimeStop.isFrozen(npc);
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void stop() {
        dash.stop(npc);
        npc.getNavigation().stop();
        opponent = null;
    }

    @Override
    public void tick() {
        LivingEntity target = npc.getTarget();
        if (target == null || !npc.mayFight(target)) return;
        long now = npc.level().getGameTime();
        if (target != opponent) {
            opponent = target;
            lastSeen = now;
            nextDecision = nextPath = now;
            opened = false;
            dash.stop(npc);
        }
        double distance = npc.distanceTo(target);
        double follow = npc.getAttributeValue(Attributes.FOLLOW_RANGE);
        if (distance > follow + 4 || now - lastSeen > 80) {
            npc.setTarget(null);
            return;
        }
        npc.getLookControl().setLookAt(target, 40, 30);
        if (dash.active()) {
            dash.tick(npc);
            if (dash.active()) return;
            nextDecision = now;
        }
        if (now < castingUntil) return;

        var definition = npc.definition();
        CombatProfile profile = definition.combatProfile();
        double combatSpeed = profile.speed * definition.combatMobility();
        double reach = CombatEngine.npcReach(npc);
        boolean close = distance <= reach && Math.abs(target.getY() - npc.getY()) < 1.5;
        boolean retreat = npc.getHealth() < npc.getMaxHealth() * profile.retreatHealth;
        if (CombatEngine.hasActiveStrike(npc)) {
            nextDecision = Math.min(nextDecision, now + 1);
            if (!retreat && close && CombatEngine.canBufferNpcStrike(npc) && npc.getSensing().hasLineOfSight(target)) {
                lastSeen = now;
                face(target);
                CombatEngine.pressNpc(npc);
            }
            return;
        }
        if (now < nextDecision) return;
        boolean sees = npc.getSensing().hasLineOfSight(target);
        if (sees) lastSeen = now;
        boolean inReach = sees && close;
        int rank = definition.rank().ordinal();
        nextDecision = sees && distance <= reach + 3
                ? now + Math.max(2, 5 - rank / 2) + npc.getRandom().nextInt(2)
                : now + Math.max(3, 10 - rank) + npc.getRandom().nextInt(4);
        boolean ranged = profile == CombatProfile.RANGED && definition.magic() != null && npc.hasManaReserve()
                && (!definition.spells().isEmpty() || !definition.tacticalSpells().isEmpty());
        boolean pressure = distance < reach + .45 && CombatEngine.isWindingUp(target);
        boolean projectile = false;
        if (rank >= 3 && (ranged || profile == CombatProfile.DEFENSIVE || rank >= 5) && now >= nextProjectileScan) {
            nextProjectileScan = now + 14 + npc.getRandom().nextInt(9);
            projectile = incomingProjectile();
        }
        if ((pressure && sees || projectile) && wantsGuard(profile, rank) && use(CombatAction.GUARD, target)) return;
        if (now >= nextSpell) {
            nextSpell = now + 8;
            if (trySpell(target, profile, rank, distance, sees, retreat, pressure, inReach)) {
                castingUntil = now + 10;
                nextSpell = now + Math.max(26, 59 - rank * 4) + npc.getRandom().nextInt(12);
                npc.getNavigation().stop();
                return;
            }
        }

        Vec3 towards = target.position().subtract(npc.position()).multiply(1, 0, 1).normalize();
        double far = ranged ? profile.far : Math.min(profile.far, reach * .92);
        if (sees && (retreat || ranged && distance < profile.near)) {
            if (distance < profile.near + 2 && dash.start(npc, towards.scale(-1), profile.near + 2 - distance)) return;
            if (distance < far + 1) {
                retreatFrom(target, now, combatSpeed);
                return;
            }
        }
        if (sees && (pressure || projectile) && rank >= 5 && npc.getRandom().nextInt(10) < rank - 3) {
            Vec3 side = new Vec3(towards.z, 0, -towards.x).scale(npc.getRandom().nextBoolean() ? 1 : -1);
            if (dash.start(npc, side, 2.8) || dash.start(npc, side.scale(-1), 2.8)) return;
        }
        if (inReach && (!ranged || distance < 1.6)) {
            int variation = npc.getRandom().nextInt(20);
            if (!npc.onGround() && variation < rank + 1
                    && use(npc.getDeltaMovement().y < -.18 ? CombatAction.DIVE : CombatAction.AIR, target)) return;
            if (!opened && rank >= 2 && profile != CombatProfile.RANGED && !pressure && npc.onGround()) {
                opened = true;
                CombatAction opener = profile == CombatProfile.MELEE && variation >= 7
                        ? CombatAction.BARRAGE : CombatAction.HEAVY;
                if (use(opener, target)) return;
            }
            if (variation < 4 + rank / 2 && use(CombatAction.HEAVY, target)) return;
            if (variation >= 14 && rank >= 2 && !pressure && use(CombatAction.BARRAGE, target)) return;
            npc.getNavigation().stop();
            face(target);
            CombatEngine.pressNpc(npc);
        } else if (!sees || distance > far) {
            if (sees && !retreat && !ranged && distance <= reach + 1.8 && Math.abs(target.getY() - npc.getY()) < 1.1
                    && (!opened && rank >= 2 || npc.getRandom().nextInt(12) < 4 + rank / 2)
                    && use(CombatAction.RUSH, target)) {
                opened = true;
                return;
            }
            if (sees && !retreat && Math.abs(target.getY() - npc.getY()) < .8
                    && distance > far + 1.9 && distance < far + 7
                    && dash.start(npc, towards, distance - far + .35)) return;
            if (now >= nextPath) {
                double speed = sees && !ranged && !retreat ? combatSpeed * 1.24 : combatSpeed;
                npc.getNavigation().moveTo(target, speed);
                nextPath = now + 10 + npc.getRandom().nextInt(7);
            }
        } else {
            npc.getNavigation().stop();
        }
    }

    private boolean use(CombatAction action, LivingEntity target) {
        face(target);
        if (!CombatEngine.startNpcAction(npc, action)) return false;
        npc.getNavigation().stop();
        return true;
    }

    private boolean wantsGuard(CombatProfile profile, int rank) {
        int tendency = switch (profile) {
            case DEFENSIVE -> 7;
            case BALANCED, RANGED -> 4;
            case MELEE, AGGRESSIVE -> 2;
        };
        return npc.getRandom().nextInt(16) < tendency + rank / 2;
    }

    private boolean incomingProjectile() {
        for (Projectile shot : npc.level().getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(5.5),
                p -> p.getOwner() instanceof LivingEntity owner && npc.mayFight(owner))) {
            Vec3 velocity = shot.getDeltaMovement();
            Vec3 toNpc = npc.getBoundingBox().getCenter().subtract(shot.position());
            if (velocity.lengthSqr() > .22 && velocity.normalize().dot(toNpc.normalize()) > .92
                    && npc.hasLineOfSight(shot)) return true;
        }
        return false;
    }

    private void retreatFrom(LivingEntity target, long now, double speed) {
        if (now < nextPath) return;
        nextPath = now + 12 + npc.getRandom().nextInt(7);
        Vec3 away = DefaultRandomPos.getPosAway(npc, 7, 3, target.position());
        if (away != null) npc.getNavigation().moveTo(away.x, away.y, away.z, speed);
        else {
            npc.getNavigation().stop();
            face(target);
            npc.getMoveControl().strafe(-.6f, .35f);
        }
    }

    private boolean trySpell(LivingEntity target, CombatProfile profile, int rank, double distance,
                             boolean sees, boolean retreat, boolean pressure, boolean inReach) {
        var definition = npc.definition();
        var magic = MagicAttributes.get(definition.magic());
        if (magic == null) return false;
        var choices = new ArrayList<Choice>();
        for (Spell spell : magic.spells()) {
            if (!definition.knowsSpell(spell.id()) || !npc.canPay(spell)) continue;
            Spell.NpcUse use = spell.npcUse();
            if (use == null) use = DEFAULT_SPELL_USE;
            if (distance < use.minRange() || distance > use.maxRange() || !sees && use.role() != Spell.NpcRole.HEAL) continue;
            float reserve = .08f + rank * .012f;
            boolean lowMana = npc.manaAfter(spell) < reserve;
            int score = switch (use.role()) {
                case HEAL -> npc.getHealth() < npc.getMaxHealth() * .5f ? 90 : 0;
                case CONTROL -> TimeStop.isFrozen(target) ? 0 : (pressure || retreat ? 75 : 38 + rank * 3);
                case COUNTER -> 98;
                case AREA -> lowMana && !pressure ? 0 : (distance < 2.8 ? 62 : 46);
                case RANGED -> lowMana ? 0 : (profile == CombatProfile.RANGED ? 55 : inReach ? 12 : 37);
                case MOBILITY -> lowMana || retreat || distance <= profile.far ? 0 : (profile == CombatProfile.RANGED ? 28 : 54);
            };
            if (score >= (inReach ? 30 : 15)) choices.add(new Choice(spell, score + npc.getRandom().nextInt(18)));
        }
        if (choices.isEmpty()) return false;
        choices.sort(Comparator.comparingInt(Choice::score).reversed());
        face(target);
        for (Choice choice : choices) {
            if (SpellCaster.castNpc(npc, target, choice.spell.id())) return true;
        }
        return false;
    }

    private void face(LivingEntity target) {
        float yaw = (float) (Mth.atan2(target.getZ() - npc.getZ(), target.getX() - npc.getX()) * 180 / Math.PI) - 90;
        npc.setYHeadRot(yaw);
        npc.setYRot(yaw);
        npc.yBodyRot = yaw;
    }

    private record Choice(Spell spell, int score) {}
}
