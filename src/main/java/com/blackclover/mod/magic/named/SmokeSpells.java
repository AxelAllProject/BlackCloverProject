package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Magie de la fumee de Lotus Whomalt : user l'adversaire plutot que le frapper. Des volutes l'entravent, un nuage lui
 * cache la vue, et lui-meme s'efface quand il est blesse.
 */
public final class SmokeSpells {
    public static final String BIND = "smoke_bind", CLOUD = "smoke_cloud", RETREAT = "smoke_retreat";
    /** Durees, en ticks : entraves, vue genee apres etre sorti du nuage, disparition. */
    public static final int BIND_TICKS = 44, HAZE_TICKS = 30, HIDDEN_TICKS = 30;

    private SmokeSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(BIND, 22, 90, new NpcUse(NpcRole.RANGED, 2, 16), 16, (caster, target) ->
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.SMOKE, NamedMagic.damage(caster, 1.1))),
                new NamedSpell(CLOUD, 34, 280, new NpcUse(NpcRole.CONTROL, 0, 14), 20, (caster, target) ->
                        NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.SMOKE_CLOUD, NamedMagic.damage(caster, 1.2))),
                // Role de soin : l'IA ne l'emploie que sous la moitie de ses PV.
                new NamedSpell(RETREAT, 24, 260, new NpcUse(NpcRole.HEAL, 0, 8), 6, SmokeSpells::retreat));
    }

    /** Les volutes ralentissent et amollissent les coups. */
    public static void bind(RpgNpcEntity caster, LivingEntity target) {
        int ticks = RpgStats.controlTicks(caster, target, BIND_TICKS);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 2, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0, false, false));
    }

    /** Dans le nuage on ne voit plus loin ; en sortir rend la vue aussitot ou presque. */
    public static void blur(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, HAZE_TICKS, 0, false, false));
    }

    /** Il se dissout et reparait huit a dix blocs plus loin, sans traverser de mur. Faux s'il est accule. */
    private static boolean retreat(RpgNpcEntity caster, LivingEntity target) {
        if (!blink(caster, target, NamedFieldEntity.Kind.SMOKE_PUFF, 10, 5)) return false;
        caster.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, HIDDEN_TICKS, 0, false, false));
        return true;
    }

    /**
     * Saut loin de la cible, de {@code far} a {@code near} blocs, sans traverser de mur ; {@code puff} marque le depart et
     * l'arrivee. Sert a la fumee de Lotus et aux portes de Valtos. Faux s'il est accule.
     */
    public static boolean blink(RpgNpcEntity caster, LivingEntity target, NamedFieldEntity.Kind puff, int far, int near) {
        Vec3 away = caster.position().subtract(target.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1e-4 ? caster.getLookAngle().multiply(-1, 0, -1).normalize() : away.normalize();
        for (int reach = far; reach >= near; reach--) {
            for (int turn : new int[]{0, 35, -35, 70, -70}) {
                Vec3 place = standing(caster, caster.position().add(away.yRot(turn * (float) Math.PI / 180).scale(reach)));
                if (place == null) continue;
                NamedFieldEntity.around(caster, puff, 0);
                caster.getNavigation().stop();
                caster.teleportTo(place.x, place.y, place.z);
                caster.setDeltaMovement(Vec3.ZERO);
                NamedFieldEntity.around(caster, puff, 0);
                return true;
            }
        }
        return false;
    }

    /** Sol libre le plus proche de ce point, atteignable en ligne droite. */
    private static Vec3 standing(RpgNpcEntity caster, Vec3 wanted) {
        ServerLevel level = (ServerLevel) caster.level();
        for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
            BlockPos feet = BlockPos.containing(wanted.x, caster.getY() + .01 + dy, wanted.z);
            if (!level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)) continue;
            Vec3 at = Vec3.atBottomCenterOf(feet);
            if (!level.noCollision(caster, caster.getType().getDimensions().makeBoundingBox(at)) || level.containsAnyLiquid(caster.getType().getDimensions().makeBoundingBox(at))) continue;
            var line = level.clip(new ClipContext(caster.getEyePosition(), at.add(0, caster.getEyeHeight(), 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (line.getType() == HitResult.Type.MISS) return at;
        }
        return null;
    }
}
