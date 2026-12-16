package com.blackclover.mod.magic.gravity;

import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.GravityFxPacket.Shape;
import com.blackclover.mod.registry.ModSounds;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Forme de Lucifero : la puissance entiere de son demi-corps (ch. 324-329, docs/gameplay/LUCIFERO.md, sections 11.4 et
 * 12). Blesse, il cesse de se retenir : pointes, cornes epaissies, troisieme oeil. En la prenant, il tord l'espace en
 * sphere autour de lui, ce qui dechire la Zone de mana de ses ennemis, et sa gravite leur broie les bras (ch. 325).
 */
public final class GravityForms {
    /** Rayon de la sphere d'espace distordu de l'entree. */
    public static final double TEAR_RADIUS = 10;
    /** Duree des bras broyes : Faiblesse et Lenteur de minage. */
    public static final int CRUSHED_ARMS = 120;

    public static final Form FULL_POWER = Forms.register(Form.builder("devil_king_full_power").model("lucifero_full")
            .color(GravityMagic.COLOR).duration(900).cooldown(2400).mana(.25f, .015f).power(1.25f).keyed()
            .unlock(StoryUnlock.LUCIFERO_FULL_POWER).magic(GravityMagic.ID).behavior(new Form.Behavior() {
                @Override
                public void enter(LivingEntity entity) { tearSpace(entity); }
            }).build());

    private GravityForms() {}

    /** Declare la forme des deux cotes, avec la magie. */
    static void init() {}

    /**
     * La sphere d'espace distordu de l'entree : les ennemis proches perdent leur Zone de mana (avec sa recharge), sont
     * rejetes hors de la sphere et gardent les bras broyes six secondes. Renvoie le nombre d'etres touches.
     */
    public static int tearSpace(LivingEntity devil) {
        if (!(devil.level() instanceof ServerLevel level)) return 0;
        Vec3 heart = devil.getBoundingBox().getCenter();
        GravityCombat.fx(devil, Shape.RING, devil.position(), devil.position(), (float) TEAR_RADIUS * .6f, 30);
        GravityCombat.fx(devil, Shape.IMPACT, heart, heart, (float) TEAR_RADIUS, 14);
        SpellUtil.sound(level, heart, ModSounds.GRAVITY_RING.get(), 2f, .6f);
        SpellUtil.sound(level, heart, ModSounds.GRAVITY_IMPLODE.get(), 1.6f, .7f);
        SpellUtil.screenFx(level, heart, TEAR_RADIUS * 3, 1.2f, 16, .1f, 4, GravityMagic.COLOR);
        int touched = 0;
        for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, devil.getBoundingBox().inflate(TEAR_RADIUS),
                foe -> foe != devil && foe.isAlive() && GravityCombat.canHit(devil, foe)
                        && foe.distanceTo(devil) <= TEAR_RADIUS)) {
            if (ManaZone.active(foe)) ManaZone.close(foe);
            Vec3 away = foe.position().subtract(devil.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
            foe.setDeltaMovement(away.normalize().scale(1.8).add(0, .35, 0));
            foe.hurtMarked = true;
            foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, CRUSHED_ARMS, 1, false, true, true));
            foe.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, CRUSHED_ARMS, 1, false, true, true));
            touched++;
        }
        return touched;
    }
}
