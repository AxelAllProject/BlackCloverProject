package com.blackclover.mod.combat;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.FlashStepPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.Set;

/**
 * Teleportation, la meme pour le joueur et tous les PNJ : le corps disparait, des traits de vitesse traversent
 * l'espace, et il reapparait sur une pose nette. Sert a l'esquive des competences, a la contre-teleportation
 * apres une parade parfaite (si elle est activee) et au dash instantane a Tempo eleve. Le serveur decide de
 * tout ; le client ne fait que dessiner. Un effet propre a chaque magie pourra venir plus tard.
 */
public final class FlashStep {
    /** Ticks pendant lesquels le corps reste masque apres une contre-teleportation. */
    private static final int BLINK_HIDE = 3;

    private FlashStep() {}

    /** Nature du deplacement : pas eclair (dash, riposte), saut d'esquive ou vacillement sur place. */
    public enum Kind { DASH, DODGE, FLICKER }

    /** Masque le corps le temps d'un trajet. */
    public static void hide(LivingEntity entity, int ticks) {
        send(entity, new FlashStepPacket(entity.getId(), entity.position(), entity.position(),
                Kind.DASH, Mth.clamp(ticks, 0, 40)));
    }

    /** Trait entre deux points, a hauteur de buste. */
    public static void streak(LivingEntity entity, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < .25) return;
        send(entity, new FlashStepPacket(entity.getId(), from, to, Kind.DASH, 0));
    }

    /**
     * Teleporte {@code defender} dans le dos de {@code attacker}, tourne vers lui. Essaie l'arriere puis les
     * deux flancs, a hauteur du sol ou une marche plus haut ou plus bas. Renvoie faux si aucune place n'est
     * libre : l'appelant garde alors le pas de cote.
     */
    public static boolean blinkBehind(LivingEntity defender, LivingEntity attacker, double gap) {
        if (!(defender.level() instanceof ServerLevel level) || defender.isPassenger()) return false;
        Vec3 facing = Vec3.directionFromRotation(0, attacker.getYRot());
        Vec3 side = new Vec3(facing.z, 0, -facing.x);
        double spacing = gap + (defender.getBbWidth() + attacker.getBbWidth()) * .5;
        Vec3[] offsets = {facing.scale(-spacing), side.scale(spacing), side.scale(-spacing)};
        for (Vec3 offset : offsets) {
            for (double lift : new double[]{0, 1, -1}) {
                Vec3 spot = attacker.position().add(offset).add(0, lift, 0);
                if (!free(level, defender, spot)) continue;
                Vec3 from = defender.position();
                // Le client fait glisser un PNJ deplace sur quelques ticks : le corps reste masque pendant ce
                // trajet, et ne reparait qu'une fois arrive.
                hide(defender, BLINK_HIDE);
                Vec3 look = attacker.position().subtract(spot);
                float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
                place(defender, spot, yaw);
                streak(defender, from, spot);
                SpellUtil.sound(level, spot, SoundEvents.ENDERMAN_TELEPORT, .55f, 1.7f);
                SpellUtil.sound(level, from, SoundEvents.PLAYER_ATTACK_SWEEP, .7f, 1.6f);
                return true;
            }
        }
        return false;
    }

    /**
     * Teleportation d'approche de l'Assaut : {@code attacker} reparait a {@code gap} de sa cible, sur la ligne
     * qui les joint, tourne vers elle. Essaie aussi les deux flancs, au sol ou une marche plus haut ou plus bas.
     * Faux si aucune place n'est libre : l'appelant passe alors au dash.
     */
    public static boolean blinkFacing(LivingEntity attacker, LivingEntity target, double gap) {
        if (!(attacker.level() instanceof ServerLevel level) || attacker.isPassenger()) return false;
        Vec3 toward = attacker.position().subtract(target.position()).multiply(1, 0, 1);
        if (toward.lengthSqr() < 1.0e-4) return false;
        toward = toward.normalize();
        Vec3 side = new Vec3(toward.z, 0, -toward.x);
        Vec3[] offsets = {toward.scale(gap), toward.add(side).normalize().scale(gap), toward.subtract(side).normalize().scale(gap)};
        for (Vec3 offset : offsets) {
            for (double lift : new double[]{0, 1, -1}) {
                Vec3 spot = target.position().add(offset).add(0, lift, 0);
                if (!free(level, attacker, spot)) continue;
                Vec3 from = attacker.position();
                hide(attacker, BLINK_HIDE);
                Vec3 look = target.position().subtract(spot);
                float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
                place(attacker, spot, yaw);
                streak(attacker, from, spot);
                SpellUtil.sound(level, spot, SoundEvents.ENDERMAN_TELEPORT, .55f, 1.7f);
                SpellUtil.sound(level, from, SoundEvents.PLAYER_ATTACK_SWEEP, .7f, 1.6f);
                return true;
            }
        }
        return false;
    }

    /**
     * Saut d'esquive : le defenseur disparait et reparait de 1,5 a 3 blocs hors de la ligne d'attaque. Face a un
     * lanceur eloigne il gagne aussi du terrain, pour que l'esquive ouvre une riposte. Faux si aucune place libre
     * et visible n'existe.
     */
    static boolean dodge(LivingEntity defender, LivingEntity attacker) {
        if (!(defender.level() instanceof ServerLevel level) || defender.isPassenger() || defender.isVehicle()) return false;
        Vec3 toward = attacker.position().subtract(defender.position()).multiply(1, 0, 1);
        double gap = toward.length();
        toward = gap < .1 ? Vec3.directionFromRotation(0, defender.getYRot()) : toward.scale(1 / gap);
        Vec3 side = new Vec3(toward.z, 0, -toward.x);
        if (defender.getRandom().nextBoolean()) side = side.scale(-1);
        Vec3 advance = gap > 5 ? toward.scale(.75) : Vec3.ZERO;
        for (double distance : new double[]{3, 2.2, 1.5}) {
            for (Vec3 heading : new Vec3[]{side.add(advance), side.scale(-1).add(advance), side, side.scale(-1)}) {
                for (double lift : new double[]{0, 1, -1}) {
                    Vec3 offset = heading.normalize().scale(distance).add(0, lift, 0);
                    Vec3 from = defender.position();
                    Vec3 spot = from.add(offset);
                    if (!free(level, defender, spot)) continue;
                    Vec3 eye = defender.getEyePosition();
                    if (level.clip(new ClipContext(eye, eye.add(offset), ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, defender)).getType() != HitResult.Type.MISS) continue;
                    // Le joueur garde sa visee ; un PNJ se retourne vers son attaquant.
                    float yaw = defender.getYRot();
                    if (!(defender instanceof ServerPlayer)) {
                        Vec3 look = attacker.position().subtract(spot);
                        yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
                    }
                    send(defender, new FlashStepPacket(defender.getId(), from, spot, Kind.DODGE, BLINK_HIDE));
                    place(defender, spot, yaw);
                    sound(level, from, .8f);
                    return true;
                }
            }
        }
        return false;
    }

    /** Vacillement : le corps se dissout deux ticks et se reforme sur place. */
    static void flicker(LivingEntity defender) {
        if (!(defender.level() instanceof ServerLevel level)) return;
        send(defender, new FlashStepPacket(defender.getId(), defender.position(), defender.position(),
                Kind.FLICKER, 2));
        sound(level, defender.position(), .4f);
    }

    /** Souffle bref, commun a tous. */
    private static void sound(ServerLevel level, Vec3 at, float volume) {
        SpellUtil.sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, volume * .7f, 1.8f);
        SpellUtil.sound(level, at, SoundEvents.ENDERMAN_TELEPORT, volume * .45f, 1.8f);
    }

    /** Place libre et posee : le corps tient sans collision et un bloc le porte. */
    private static boolean free(ServerLevel level, LivingEntity entity, Vec3 spot) {
        AABB box = entity.getBoundingBox().move(spot.subtract(entity.position()));
        if (!level.noCollision(entity, box) || RpgNpcEntity.wet(entity, box)) return false;
        if (!level.getWorldBorder().isWithinBounds(box)) return false;
        return level.getBlockCollisions(entity, box.move(0, -.4, 0)).iterator().hasNext()
                || !level.getBlockState(BlockPos.containing(spot.x, spot.y - .5, spot.z)).isAir();
    }

    private static void place(LivingEntity entity, Vec3 spot, float yaw) {
        if (entity instanceof ServerPlayer player) {
            player.connection.teleport(spot.x, spot.y, spot.z, yaw, player.getXRot(), Set.of());
        } else {
            entity.moveTo(spot.x, spot.y, spot.z, yaw, entity.getXRot());
            entity.setYHeadRot(yaw);
            entity.setYBodyRot(yaw);
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
    }

    private static void send(LivingEntity entity, FlashStepPacket packet) {
        if (entity instanceof ServerPlayer player) {
            if (player.connection == null) return;
            BCNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
        } else {
            BCNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
        }
    }
}
