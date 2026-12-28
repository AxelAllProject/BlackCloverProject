package com.blackclover.mod.entity.ai;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.FlashStep;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.CombatTempo;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.time.TimeOffense;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.rpg.RpgNpcDefinition.CombatProfile;
import com.blackclover.mod.rpg.RpgRank;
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
    /** Puissance de l'elite (Vice-capitaine) : esquives, interceptions et decisions rapides. */
    private static final double ELITE_POWER = 6;
    /** Fenetre de riposte sur une cible que le PNJ vient de figer : le temps d'un Assaut teleporte. */
    private static final int FROZEN_PUNISH_TICKS = 40;
    private static final Spell.NpcUse DEFAULT_SPELL_USE = new Spell.NpcUse(Spell.NpcRole.RANGED, 0, 24);
    private final RpgNpcEntity npc;
    private final NpcDash dash = new NpcDash();
    private final NpcLeap leap = new NpcLeap();
    /** Fin de l'echange en cours (0 : pas au contact), fin du recul qui suit une rupture, prochain envol permis. */
    private long exchangeEnds;
    private long standoffUntil;
    private long nextClimb;
    /** Ticks sans voir l'adversaire avant le pas eclair qui le rejoint. */
    private static final int REJOIN = 35;
    /** Prochain essai pour sortir d'un trou. */
    private long nextEscape;
    private LivingEntity opponent;
    private long nextDecision;
    private long nextSpell;
    private long nextSpellCheck;
    private long nextPath;
    private long nextProjectileScan;
    private long castingUntil;
    private long counterUntil;
    /** Prochaine garde permise : sans ce delai, un PNJ presse reprend la garde a chaque coup et n'attaque plus. */
    private long nextGuard;
    /** Ancienne recharge de la garde, avant le GUIDE_04 : une garde au plus toutes les deux secondes. */
    private static final int GUARD_INTERVAL = 42;
    private long lastSeen;
    private boolean dodging;
    private boolean opened;
    private int flank;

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
        leap.stop(npc);
        npc.getNavigation().stop();
        opponent = null;
        dodging = false;
        counterUntil = 0;
    }

    @Override
    public void tick() {
        LivingEntity target = npc.getTarget();
        if (target == null || !npc.mayFight(target) || TimeStop.isFrozen(npc)) return;
        long now = npc.level().getGameTime();
        if (target != opponent) {
            opponent = target;
            lastSeen = now;
            nextDecision = nextPath = now;
            opened = false;
            dodging = false;
            counterUntil = 0;
            flank = npc.getRandom().nextBoolean() ? 1 : -1;
            dash.stop(npc);
            leap.stop(npc);
            exchangeEnds = standoffUntil = 0;
        }
        double distance = npc.distanceTo(target);
        double follow = npc.getAttributeValue(Attributes.FOLLOW_RANGE);
        if (distance > follow + 4 || now - lastSeen > 80) {
            npc.setTarget(null);
            // Oublier l'adversaire : sinon la meme cible, retrouvee aussitot, garde son vieux lastSeen et serait
            // relachee a chaque tick (PNJ passif jusqu'a la fin du duel).
            opponent = null;
            return;
        }
        npc.getLookControl().setLookAt(target, 40, 30);
        if (npc.isCommittedToSpell()) {
            dash.stop(npc);
            leap.stop(npc);
            npc.getNavigation().stop();
            return;
        }
        if (leap.active()) {
            face(target);
            leap.tick(npc);
            if (leap.active()) return;
            nextDecision = nextPath = now;
            if (leap.completed() && leap.climbing() && npc.getSensing().hasLineOfSight(target)
                    && use(CombatAction.PLUNGE, target)) return;
        }
        if (dash.active()) {
            dash.tick(npc);
            if (dash.active()) return;
            if (dodging && dash.completed()) counterUntil = now + 10;
            dodging = false;
            nextDecision = nextPath = now;
        }

        var definition = npc.definition();
        CombatProfile profile = definition.combatProfile();
        // Les seuils de l'IA comptent en paliers entiers de puissance ; l'elite commence au Vice-capitaine (6).
        double power = definition.rank().power();
        int rank = (int) Math.floor(power);
        boolean elite = power >= ELITE_POWER;
        double combatSpeed = profile.speed * definition.combatMobility();
        Vec3 delta = target.position().subtract(npc.position());
        double horizontal = delta.horizontalDistance();
        double height = Math.abs(delta.y);
        Vec3 towards = delta.multiply(1, 0, 1).normalize();
        double reach = CombatEngine.npcReach(npc);
        boolean close = distance <= reach && height < 1.45;
        boolean retreat = npc.getHealth() < npc.getMaxHealth() * profile.retreatHealth;
        boolean striking = CombatEngine.hasActiveStrike(npc);
        boolean sees = npc.getSensing().hasLineOfSight(target);
        if (sees) lastSeen = now;
        boolean launch = elite && CombatEngine.launchedBy(target, npc) && !TimeStop.isFrozen(target);
        // Poursuite : la cible projetee est encore en l'air, il monte la rabattre au sol.
        if (launch && sees && !retreat && !target.onGround() && target.getY() > npc.getY() + .9
                && horizontal <= CombatEngine.PLUNGE_RANGE && (!striking || CombatEngine.canCancelRecovery(npc))
                && use(CombatAction.PLUNGE, target)) return;
        if (launch && sees && !retreat && horizontal <= reach + 4
                && (!striking || CombatEngine.canPursueDuringRecovery(npc))
                && (!target.onGround() || target.getDeltaMovement().y > .05 || horizontal > reach * .8)
                && dash.intercept(npc, target, reach)) return;
        if (striking) {
            nextDecision = Math.min(nextDecision, now + 1);
            if (!retreat && close && sees && CombatEngine.canBufferNpcStrike(npc)) {
                face(target);
                CombatEngine.pressNpc(npc);
            }
            return;
        }
        if (now < standoffUntil && horizontal < 4) standoffUntil = now;
        if (horizontal > 6) exchangeEnds = 0;
        else if (exchangeEnds == 0) exchangeEnds = now + exchangeTicks(elite);
        // Une grotte ou une paroi les separe : entre combattants d'elite, un pas eclair renoue le duel. Jamais contre un
        // joueur, qui doit pouvoir se cacher.
        if (elite && !sees && now - lastSeen > REJOIN && target instanceof RpgNpcEntity && now % 10 == 0
                && FlashStep.blinkBehind(npc, target, 2.5)) {
            lastSeen = now;
            exchangeEnds = 0;
            return;
        }
        // Au fond d'un trou, un combattant d'elite en ressort et attend l'autre au bord.
        if (elite && !retreat && now >= nextEscape && npc.grounded() && !CombatEngine.hasCounterOn(npc, target)) {
            nextEscape = now + 15;
            if (leap.escape(npc)) {
                nextEscape = now + 60;
                exchangeEnds = 0;
                standoffUntil = now + 45;
                return;
            }
        }
        // Rupture : l'echange a assez dure, il s'arrache d'un salto arriere et le combat change de place.
        if (exchangeEnds > 0 && now >= exchangeEnds && sees && !launch && npc.grounded() && !CombatEngine.hasCounterOn(npc, target)
                && !TimeStop.isFrozen(target) && !CombatEngine.isStunned(target)) {
            exchangeEnds = now + 12;
            double reachOfLeap = elite ? 8 + npc.getRandom().nextDouble() * 5 : 4.5 + npc.getRandom().nextDouble() * (1.5 + rank * .4);
            if (leap.breakAway(npc, target, reachOfLeap, elite ? 2.2 + npc.getRandom().nextDouble() * 1.6 : 1.3 + rank * .1)) {
                exchangeEnds = 0;
                standoffUntil = now + 16 + npc.getRandom().nextInt(elite ? 12 : 20);
                // Le recul sert a lancer un sort : il n'attend pas la recharge commune, seulement celle du sort.
                nextSpell = Math.min(nextSpell, now + 12);
                nextClimb = Math.min(nextClimb, now + 20);
                return;
            }
        }
        boolean inReach = sees && close;
        boolean caster = profile == CombatProfile.RANGED && npc.hasManaReserve() && npc.knowsMagic();
        // Riposte ouverte par sa propre esquive, une parade, ou une cible qu'il vient de figer.
        boolean counter = now < counterUntil || CombatEngine.hasCounterOn(npc, target);
        boolean ranged = caster && !counter && (now >= nextSpell || distance > reach + 1.5);
        boolean pressure = sees && distance < reach + .45 && CombatEngine.isWindingUp(target);
        Vec3 incoming = null;
        if ((elite || rank >= 3 && (caster || profile == CombatProfile.DEFENSIVE)) && now >= nextProjectileScan) {
            nextProjectileScan = now + (elite ? 2 : 9);
            incoming = incomingProjectile();
            if (incoming == null && elite) incoming = TimeOffense.incomingDirection(npc);
        }
        boolean projectile = incoming != null;
        boolean danger = pressure || projectile;
        if (now >= nextDecision || projectile) {
            nextDecision = now + (elite ? (distance <= reach + 3 ? 1 : 3)
                    : (distance <= reach + 3 ? 4 : 7) + npc.getRandom().nextInt(3));
            if (danger && elite && !counter && (projectile || npc.getRandom().nextInt(10) < rank - 3)) {
                Vec3 threat = projectile ? incoming : towards;
                Vec3 side = new Vec3(threat.z, 0, -threat.x).normalize().scale(flank);
                if (dash.evade(npc, side, 2.65) || dash.evade(npc, side.scale(-1), 2.65)) {
                    dodging = true;
                    flank = -flank;
                    return;
                }
            }
            decision:
            if (now >= castingUntil) {
                // Un coup qu'il ne peut pas devancer : il tient la garde d'esquive le temps qu'il passe. Un lanceur
                // dont le sort est pret le devance plutot ; une garde deja tenue n'est pas prolongee.
                boolean spellReady = caster && now >= nextSpell;
                if (danger && !counter && !spellReady && now >= nextGuard && !CombatEngine.isGuardHeld(npc)
                        && wantsGuard(profile, rank) && CombatEngine.holdNpcGuard(npc, 8 + npc.getRandom().nextInt(8))) {
                    nextGuard = now + GUARD_INTERVAL;
                    face(target);
                    return;
                }
                if (now >= nextSpell && (counter || now >= nextSpellCheck)) {
                    nextSpellCheck = now + (elite ? 4 : 8);
                    boolean wasFrozen = TimeStop.isFrozen(target);
                    if (trySpell(target, profile, rank, distance, sees, retreat, danger, inReach, counter)) {
                        castingUntil = now + (elite ? 3 : 6);
                        nextSpell = now + Math.max(16, 47 - rank * 4) + npc.getRandom().nextInt(6);
                        counterUntil = 0;
                        // Arret du temps puis punition : la cible figee prend une riposte (Assaut ou coup au contact).
                        if (!wasFrozen && TimeStop.isFrozen(target)) {
                            CombatEngine.openCounter(npc, target, FROZEN_PUNISH_TICKS);
                            nextDecision = now + 1;
                        }
                        return;
                    }
                }
                // Une garde d'esquive pleine absorberait l'attaque : il attend qu'elle tombe ou que la reserve se vide.
                boolean waits = CombatEngine.isGuardHeld(target) && !counter
                        && CombatEvasion.reserve(target) > CombatEvasion.maxReserve(target) * .25;
                if (inReach && !retreat && !waits && (!ranged || distance < 2.2)
                        && attackClose(target, profile, rank, pressure, counter)) return;
                if (now < standoffUntil) break decision;
                // Envol puis Plongeon : la reprise vient du ciel, une fois sur deux ou trois. Un cratere ou une marche
                // entre eux (aucun coup au sol ne porte) : il bondit toujours, au lieu de tourner autour du trou.
                boolean uneven = height > 1.2 && horizontal > .8;
                if (sees && !retreat && !waits && npc.grounded() && (uneven || horizontal > 4.5) && horizontal < (elite ? 17 : 9)
                        && (uneven || now >= nextClimb && npc.getRandom().nextInt(10) < (elite ? 5 : 2))) {
                    if (leap.climb(npc, target, elite ? 3.6 + power * .25 + npc.getRandom().nextDouble() : 2.2 + power * .3)) {
                        nextClimb = now + (elite ? 70 : 130) + npc.getRandom().nextInt(50);
                        return;
                    }
                    nextClimb = now + 20;
                }
                // Assaut a distance : l'approche du grade (bond, dash ou teleportation) le porte sur la cible.
                if (sees && !retreat && !ranged && !waits && height < 1.5 && horizontal > reach
                        && horizontal <= CombatEngine.assaultRange(npc)
                        && (elite || !opened && rank >= 2 || npc.getRandom().nextInt(12) < 4 + rank / 2)
                        && use(CombatAction.ASSAULT, target)) {
                    opened = true;
                    return;
                }
            }
        }

        if (sees && elite && !retreat && (!npc.onGround() || delta.y > 1.2)
                && height > 1.2 && height <= 5 && horizontal <= reach + 4
                && dash.intercept(npc, target, reach)) return;
        double near = ranged && elite ? 2.2 : profile.near;
        double far = ranged ? (elite ? 6.0 : profile.far) : Math.min(profile.far, reach * .92);
        if (sees && retreat && distance < Math.max(far + 1, profile.near + 2)) {
            if (distance < near + 1.8 && dash.start(npc, towards.scale(-1), near + 2 - distance)) return;
            retreatFrom(target, now, combatSpeed);
            return;
        }
        if (sees && !retreat && now < standoffUntil) {
            // Recul tenu : il court en arc de cercle, face a l'adversaire, au lieu de revenir aussitot.
            npc.getNavigation().stop();
            if (elite && npc.getRandom().nextInt(9) == 0) {
                face(target);
                Vec3 side = new Vec3(towards.z, 0, -towards.x).scale(flank);
                if (dash.start(npc, side.add(towards.scale(.2)), 4 + npc.getRandom().nextDouble() * 3)) return;
            }
            circle(target, combatSpeed * (elite ? 1.45 : 1.25), 1);
            return;
        }
        if (!sees || distance > far) {
            if (sees && !retreat && height < .8 && distance > far + 1.5 && distance < far + 8
                    && dash.start(npc, towards, distance - far + .35)) return;
            if (now >= nextPath) {
                double speed = sees && !retreat ? combatSpeed * (elite ? 1.38 : 1.24) : combatSpeed;
                npc.getNavigation().moveTo(target, speed);
                nextPath = now + (elite ? 5 : 9) + npc.getRandom().nextInt(4);
            }
        } else if (npc.grounded()) {
            // Les combattants d'elite tournent autour de leur cible par bonds lateraux : le combat se deplace sur le
            // terrain au lieu de rester sur place.
            if (elite && sees && !retreat && npc.getRandom().nextInt(9) == 0) {
                Vec3 side = new Vec3(towards.z, 0, -towards.x).scale(flank);
                if (dash.start(npc, side.add(towards.scale(.25)), 3.5 + npc.getRandom().nextDouble() * 2.5)) {
                    if (npc.getRandom().nextBoolean()) flank = -flank;
                    return;
                }
            }
            npc.getNavigation().stop();
            if (sees && horizontal > 2.6) {
                circle(target, combatSpeed * (elite ? 1.38 : 1.2), distance < near ? 1.15 : distance > reach ? .7 : 1);
                return;
            }
            face(target);
            npc.getMoveControl().strafe(distance < near ? -.35f : distance > reach ? .58f : .22f, flank * .72f);
        }
    }

    /** Duree d'un echange au contact avant la rupture : une a deux secondes et demie entre combattants d'elite. */
    private int exchangeTicks(boolean elite) {
        return elite ? 24 + npc.getRandom().nextInt(28) : 55 + npc.getRandom().nextInt(45);
    }

    private boolean attackClose(LivingEntity target, CombatProfile profile, int rank, boolean pressure, boolean counter) {
        int variation = npc.getRandom().nextInt(20);
        if (!opened && rank >= 2 && profile != CombatProfile.RANGED && !pressure && npc.onGround()) {
            opened = true;
            CombatAction opener = profile == CombatProfile.MELEE && variation >= 9 ? CombatAction.ASSAULT : CombatAction.PROJECTION;
            if (use(opener, target)) return true;
        }
        // Riposte ou ouverture : la Projection, un seul coup marque.
        if ((counter || variation < 4 + rank / 2) && use(CombatAction.PROJECTION, target)) {
            counterUntil = 0;
            return true;
        }
        if (variation >= 13 && rank >= 2 && !pressure && use(CombatAction.ASSAULT, target)) return true;
        face(target);
        if (!CombatEngine.pressNpc(npc)) return false;
        npc.getNavigation().stop();
        counterUntil = 0;
        return true;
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
        // Chaque parade parfaite de la serie rend la suivante plus probable : plus on pare, plus on pare.
        return npc.getRandom().nextInt(16) < tendency + rank / 2 + 3 * CombatEngine.parryStreak(npc);
    }

    private Vec3 incomingProjectile() {
        for (Projectile shot : npc.level().getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(5.5),
                p -> p.getOwner() instanceof LivingEntity owner && npc.mayFight(owner))) {
            Vec3 velocity = shot.getDeltaMovement();
            if (velocity.lengthSqr() < .04) continue;
            Vec3 toNpc = npc.getBoundingBox().getCenter().subtract(shot.position());
            double arrival = toNpc.dot(velocity) / velocity.lengthSqr();
            if (arrival > 0 && arrival <= 5 && toNpc.subtract(velocity.scale(arrival)).lengthSqr() < 1.25
                    && npc.hasLineOfSight(shot)) return velocity;
        }
        return null;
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
                             boolean sees, boolean retreat, boolean pressure, boolean inReach, boolean counter) {
        var magic = npc.magic();
        if (magic == null) return false;
        var choices = new ArrayList<Choice>();
        // Finisher : une cible figee ou bien entamee appelle le gros sort, comme l'enchainement d'un joueur.
        boolean finisher = TimeStop.isFrozen(target) || target.getHealth() < target.getMaxHealth() * .4f;
        for (Spell spell : magic.spells()) {
            if (!npc.knowsSpell(spell.id()) || !npc.canPay(spell)) continue;
            Spell.NpcUse use = spell.npcUse();
            if (use == null) use = DEFAULT_SPELL_USE;
            if (distance < use.minRange() || distance > use.maxRange() || !sees && use.role() != Spell.NpcRole.HEAL) continue;
            float reserve = .08f + rank * .012f;
            boolean lowMana = npc.manaAfter(spell) < reserve;
            int score = switch (use.role()) {
                case HEAL -> npc.getHealth() < npc.getMaxHealth() * .5f || spell.npcAssists(npc) ? 90 : 0;
                case CONTROL -> TimeStop.isFrozen(target) ? 0 : (pressure || retreat || counter ? 75 : 38 + rank * 3);
                // Un contre ne sert que sous la menace : sans elle, l'Anneau de Lucifero vidait sa reserve.
                case COUNTER -> pressure || inReach || counter ? 98 : 0;
                case AREA -> lowMana && !pressure ? 0 : (distance < 2.8 || counter ? 62 : 46);
                case RANGED -> lowMana ? 0 : (profile == CombatProfile.RANGED || counter ? 55 : inReach ? 12 : 37);
                case MOBILITY -> lowMana || retreat || distance <= profile.far ? 0 : (profile == CombatProfile.RANGED ? 28 : 54);
                case BUFF -> lowMana || CombatTempo.surging(npc) || distance > 10 ? 0 : (pressure || counter ? 72 : 58);
            };
            // Un ultime pret part en priorite : sa longue recharge suffit a l'espacer.
            if (spell.isUltimate() && score > 0) score += 30;
            if (finisher && score > 0 && (use.role() == Spell.NpcRole.AREA || use.role() == Spell.NpcRole.RANGED)) {
                score += spell.isUltimate() ? 42 : 26;
            }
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

    /**
     * Course en arc de cercle autour de la cible, corps tourne vers sa course et regard sur elle : le pas de cote
     * vanilla avance a l'allure de la marche. Un mur ou un vide inverse le sens.
     *
     * @param radius rayon vise par rapport a la distance actuelle : sous 1, il se rapproche en spirale. Une course a
     *               distance constante tournait sans fin autour d'un adversaire plus lent, sans jamais conclure.
     */
    private void circle(LivingEntity target, double speed, double radius) {
        Vec3 from = npc.position().subtract(target.position()).multiply(1, 0, 1);
        for (int turn = 0; turn < 2; turn++) {
            Vec3 spot = target.position().add(from.yRot(flank * (float) Math.min(1.1, 3 / Math.max(1, from.length()))).scale(radius));
            spot = new Vec3(spot.x, npc.getY(), spot.z);
            if (!(npc.horizontalCollision && turn == 0) && footing(spot)) {
                npc.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, speed);
                return;
            }
            flank = -flank;
        }
        face(target);
        npc.getMoveControl().strafe(.1f, flank * .85f);
    }

    /** Place libre a hauteur du corps, avec un sol a deux blocs au plus dessous. */
    private boolean footing(Vec3 spot) {
        var box = npc.getBoundingBox().move(spot.subtract(npc.position()));
        return npc.level().noCollision(npc, box.move(0, .6, 0)) && !npc.level().noCollision(npc, box.move(0, -2, 0))
                && !npc.shunsFloor(box.move(0, -1, 0));
    }

    private void face(LivingEntity target) {
        float yaw = (float) (Mth.atan2(target.getZ() - npc.getZ(), target.getX() - npc.getX()) * 180 / Math.PI) - 90;
        npc.setYHeadRot(yaw);
        npc.setYRot(yaw);
        npc.yBodyRot = yaw;
    }

    private record Choice(Spell spell, int score) {}
}
