package com.blackclover.mod.entity.ai;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundMotion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Bonds des PNJ (GUIDE_02, section 6.1 bis), sur une courbe calculee d'avance. La rupture est une cloche qui eloigne le
 * combattant de son adversaire ; l'envol monte au-dessus de lui et s'arrete au sommet, d'ou part le Plongeon. Un coup recu
 * coupe le bond.
 */
final class NpcLeap {
    private static final double[] ANGLES = {0, 35, -35, 70, -70, 105, -105};

    private Vec3 from, to;
    private double height;
    private int duration, step, hurtAtStart;
    private boolean climb, rim, completed;
    private LivingEntity prey;

    boolean active() { return from != null; }
    boolean completed() { return completed; }
    /** Envol vers la cible, a conclure par un Plongeon. */
    boolean climbing() { return climb; }

    /**
     * Rupture : bond de {@code distance} blocs a l'oppose de {@code threat}, devie sur les cotes si un mur ou un vide le
     * gene. Faux s'il n'y a de place nulle part.
     */
    boolean breakAway(RpgNpcEntity npc, LivingEntity threat, double distance, double height) {
        if (!ready(npc)) return false;
        Vec3 away = npc.position().subtract(threat.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0e-3 ? Vec3.directionFromRotation(0, npc.getYRot()).scale(-1) : away.normalize();
        // Rarement tout droit en arriere : les combattants tournent sur le terrain au lieu de finir dos au mur.
        double first = (npc.getRandom().nextBoolean() ? 1 : -1) * npc.getRandom().nextInt(50);
        for (double share : new double[]{1, .6}) {
            for (double angle : ANGLES) {
                Vec3 heading = away.yRot((float) Math.toRadians(first + angle));
                Vec3 landing = landing(npc, npc.position().add(heading.scale(distance * share)));
                if (landing == null || !clear(npc, landing, height)) continue;
                launch(npc, landing, height, (int) Math.round(Mth.clamp(distance * share * 1.05, 8, 14)), null);
                return true;
            }
        }
        return false;
    }

    /** Envol : monte a {@code height} blocs, a quelques pas de la cible. */
    boolean climb(RpgNpcEntity npc, LivingEntity target, double height) {
        if (!ready(npc)) return false;
        Vec3 summit = summit(npc, target, height);
        AABB box = npc.getBoundingBox();
        for (double t : new double[]{.4, .7, 1}) {
            if (!npc.level().noCollision(npc, box.move(at(npc.position(), summit, 0, t, true).subtract(npc.position())))) return false;
        }
        int ticks = (int) Math.round(Mth.clamp(npc.position().distanceTo(summit) * .95, 7, 11));
        launch(npc, summit, height, ticks, target);
        return true;
    }

    /** Hauteur a partir de laquelle un combattant est « au fond d'un trou », et plus haut bond pour en sortir. */
    private static final int BURIED = 6, ESCAPE = 48;

    /**
     * Sortie d'un trou : un seul bond jusqu'a un rebord. Les duels d'elite creusent ; sans cela ils
     * finissaient dans le noir, au fond d'une grotte ou d'une fosse.
     */
    boolean escape(RpgNpcEntity npc) {
        if (!ready(npc) || !buried(npc)) return false;
        int turn = npc.getRandom().nextInt(12);
        for (double distance : new double[]{5, 9, 14}) {
            for (int i = 0; i < 12; i++) {
                Vec3 landing = ledge(npc, npc.position().add(new Vec3(distance, 0, 0).yRot((float) (Math.PI / 6 * (i + turn)))));
                if (landing == null) continue;
                launch(npc, landing, 2.5, (int) Math.round(Mth.clamp((landing.y - npc.getY()) * .7, 10, 22)), null, true);
                return true;
            }
        }
        return false;
    }

    /** Des parois sur au moins six cotes sur huit, a hauteur de {@link #BURIED} blocs. */
    private static boolean buried(RpgNpcEntity npc) {
        Vec3 eye = npc.position().add(0, BURIED - .5, 0);
        int walls = 0;
        for (int i = 0; i < 8; i++) {
            Vec3 end = eye.add(new Vec3(16, 0, 0).yRot((float) (Math.PI / 4 * i)));
            if (npc.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc)).getType()
                    != HitResult.Type.MISS) walls++;
        }
        return walls >= 6;
    }

    /**
     * Le plus haut rebord de cette colonne que le bond atteint sans rien toucher. L'altitude vue du ciel ne suffit pas :
     * un toit ou un surplomb la fausse.
     */
    private static Vec3 ledge(RpgNpcEntity npc, Vec3 spot) {
        if (!npc.level().hasChunkAt(BlockPos.containing(spot))) return null;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int up = ESCAPE; up >= BURIED; up--) {
            at.set(spot.x, npc.getY() + up, spot.z);
            if (!npc.level().getBlockState(at).isAir() || npc.level().getBlockState(at.below()).isAir()) continue;
            Vec3 landing = landing(npc, new Vec3(spot.x, at.getY(), spot.z));
            if (landing != null && landing.y >= npc.getY() + BURIED - 1 && rises(npc, landing)) return landing;
        }
        return null;
    }

    private static boolean rises(RpgNpcEntity npc, Vec3 landing) {
        AABB box = npc.getBoundingBox();
        for (int i = 1; i < 16; i++) {
            if (!npc.level().noCollision(npc, box.move(rim(npc.position(), landing, 2.5, i / 16.0).subtract(npc.position())))) return false;
        }
        return true;
    }

    /** Montee presque droite, puis passage par-dessus le bord. */
    private static Vec3 rim(Vec3 from, Vec3 to, double height, double t) {
        Vec3 flat = from.lerp(to, t * t * t);
        return new Vec3(flat.x, Mth.lerp(1 - (1 - t) * (1 - t) * (1 - t), from.y, to.y) + 4 * height * t * (1 - t), flat.z);
    }

    private static Vec3 summit(RpgNpcEntity npc, LivingEntity target, double height) {
        Vec3 delta = target.position().subtract(npc.position()).multiply(1, 0, 1);
        double gap = delta.horizontalDistance();
        Vec3 heading = gap < 1.0e-3 ? Vec3.ZERO : delta.scale(1 / gap);
        return npc.position().add(heading.scale(Math.max(0, gap - 4.2))).add(0, height + Math.max(0, target.getY() - npc.getY()), 0);
    }

    private void launch(RpgNpcEntity npc, Vec3 to, double height, int ticks, LivingEntity prey) { launch(npc, to, height, ticks, prey, false); }

    private void launch(RpgNpcEntity npc, Vec3 to, double height, int ticks, LivingEntity prey, boolean rim) {
        from = npc.position();
        this.to = to;
        this.height = height;
        this.prey = prey;
        climb = prey != null;
        this.rim = rim;
        duration = ticks;
        step = 0;
        completed = false;
        hurtAtStart = npc.getLastHurtByMobTimestamp();
        npc.getNavigation().stop();
        npc.softLanding();
        npc.playSound(SoundEvents.TRIDENT_RIPTIDE_1, .55f, climb ? 1.5f : 1.25f);
        CombatEngine.leapPose(npc, !climb, ticks + (climb ? 3 : 1));
        tick(npc);
    }

    void tick(RpgNpcEntity npc) {
        if (!active()) return;
        if (npc.getLastHurtByMobTimestamp() != hurtAtStart || TimeStop.isFrozen(npc) || npc.isInWaterOrBubble()
                || prey != null && !prey.isAlive()) {
            stop(npc);
            return;
        }
        step++;
        if (step > duration) {
            completed = true;
            from = null;
            // Rupture : il se recoit net. Envol : il reste suspendu le temps que le Plongeon parte.
            npc.setDeltaMovement(0, climb ? .08 : Math.min(0, npc.getDeltaMovement().y), 0);
            npc.hurtMarked = true;
            return;
        }
        if (prey != null && step < duration * .7) to = summit(prey, height);
        double t = step / (double) duration;
        Vec3 wanted = (rim ? rim(from, to, height, t) : at(from, to, height, t, climb)).subtract(npc.position());
        Vec3 allowed = GroundMotion.clipStep(npc, wanted, false);
        if (step > 2 && wanted.lengthSqr() > .05 && allowed.lengthSqr() < .01) {
            // Mur ou plafond imprevu : le bond s'arrete la, il retombe.
            completed = !climb;
            from = null;
            return;
        }
        npc.setZza(0);
        npc.setXxa(0);
        npc.setDeltaMovement(allowed);
        npc.hurtMarked = true;
    }

    private Vec3 summit(LivingEntity target, double height) {
        Vec3 delta = target.position().subtract(from).multiply(1, 0, 1);
        double gap = delta.horizontalDistance();
        // La cible peut s'eloigner pendant l'envol : le sommet suit, sans depasser la portee du depart de trois blocs.
        double reach = Mth.clamp(gap - 4.2, 0, from.subtract(to).horizontalDistance() + 3);
        return gap < 1.0e-3 ? to : from.add(delta.scale(reach / gap)).add(0, to.y - from.y, 0);
    }

    /** Bond coupe : l'elan de la courbe tombe avec lui, sinon le corps continue sur sa lancee, tres haut. */
    void stop(RpgNpcEntity npc) {
        if (active()) {
            Vec3 motion = npc.getDeltaMovement();
            npc.setDeltaMovement(motion.x * .4, Math.min(.2, motion.y), motion.z * .4);
            npc.hurtMarked = true;
        }
        from = null;
        prey = null;
    }

    /** Point de la courbe a la part {@code t} : cloche symetrique, ou montee qui freine jusqu'au sommet. */
    private static Vec3 at(Vec3 from, Vec3 to, double height, double t, boolean climb) {
        Vec3 flat = from.lerp(to, climb ? t * (1.6 - .6 * t) : t);
        double y = climb ? Mth.lerp(1 - (1 - t) * (1 - t), from.y, to.y) : Mth.lerp(t, from.y, to.y) + 4 * height * t * (1 - t);
        return new Vec3(flat.x, y, flat.z);
    }

    private boolean ready(RpgNpcEntity npc) {
        return !active() && npc.isAlive() && npc.grounded() && !npc.isPassenger() && !npc.isInWaterOrBubble() && !npc.isInLava()
                && !TimeStop.isFrozen(npc) && !CombatEngine.isStunned(npc);
    }

    /** Sol ferme sous le point d'arrivee, de deux blocs au-dessus a trois en dessous, ou {@code null}. */
    private static Vec3 landing(RpgNpcEntity npc, Vec3 spot) {
        if (!(npc.level() instanceof ServerLevel level)) return null;
        BlockPos column = BlockPos.containing(spot);
        if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) return null;
        AABB box = npc.getBoundingBox().move(spot.subtract(npc.position()));
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos floor = column.offset(0, dy - 1, 0);
            // Vu par le PNJ : la surface de l'eau porte un combattant.
            var shape = level.getBlockState(floor).getCollisionShape(level, floor, CollisionContext.of(npc));
            if (shape.isEmpty()) continue;
            Vec3 landing = new Vec3(spot.x, floor.getY() + shape.max(net.minecraft.core.Direction.Axis.Y), spot.z);
            AABB there = box.move(0, landing.y - spot.y + .01, 0);
            return level.noCollision(npc, there) && !RpgNpcEntity.wet(npc, there) ? landing : null;
        }
        return null;
    }

    private static boolean clear(RpgNpcEntity npc, Vec3 landing, double height) {
        AABB box = npc.getBoundingBox();
        for (double t : new double[]{.15, .35, .55, .8}) {
            Vec3 point = at(npc.position(), landing, height, t, false);
            if (!npc.level().noCollision(npc, box.move(point.subtract(npc.position())))) return false;
        }
        return true;
    }
}
