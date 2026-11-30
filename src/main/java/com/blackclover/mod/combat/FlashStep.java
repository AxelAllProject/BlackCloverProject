package com.blackclover.mod.combat;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.FlashStepPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.Set;

/**
 * Pas eclair, commun au joueur et aux PNJ : le corps disparait, un trait de la couleur de sa magie traverse
 * l'espace, et il reapparait sur une pose nette. Sert a la contre-teleportation apres une parade parfaite et
 * au dash instantane a Tempo eleve. Le serveur decide de tout ; le client ne fait que dessiner.
 */
public final class FlashStep {
    /** Trait neutre d'un combattant sans magie. */
    private static final int NEUTRAL = 0xDDEBFF;
    /** Ticks pendant lesquels le corps reste masque apres une contre-teleportation. */
    private static final int BLINK_HIDE = 3;

    private FlashStep() {}

    /** Couleur du trait selon la magie : lumiere doree, temps ambre, epee acier, tenebres violettes. */
    public static int color(LivingEntity entity) {
        String magic = null;
        if (entity instanceof ServerPlayer player) {
            MagicAttribute attribute = SpellUtil.attributeOf(player);
            if (attribute != null) magic = attribute.id().getPath();
        } else if (entity instanceof RpgNpcEntity npc) {
            ResourceLocation id = npc.definition().magic();
            if (id != null) magic = id.getPath();
        }
        if (magic == null) return NEUTRAL;
        return switch (magic) {
            case "light" -> 0xFFF0B8;
            case "time" -> 0xF2C45A;
            case "sword" -> 0xB8D6FF;
            case "dark" -> 0x8A4DFF;
            default -> NEUTRAL;
        };
    }

    /** Masque le corps le temps d'un trajet. */
    public static void hide(LivingEntity entity, int ticks) {
        send(entity, new FlashStepPacket(entity.getId(), entity.position(), entity.position(), color(entity),
                Mth.clamp(ticks, 0, 40)));
    }

    /** Trait entre deux points, a hauteur de buste. */
    public static void streak(LivingEntity entity, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < .25) return;
        send(entity, new FlashStepPacket(entity.getId(), from, to, color(entity), 0));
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

    /** Place libre et posee : le corps tient sans collision et un bloc le porte. */
    private static boolean free(ServerLevel level, LivingEntity entity, Vec3 spot) {
        AABB box = entity.getBoundingBox().move(spot.subtract(entity.position()));
        if (!level.noCollision(entity, box) || level.containsAnyLiquid(box)) return false;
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
