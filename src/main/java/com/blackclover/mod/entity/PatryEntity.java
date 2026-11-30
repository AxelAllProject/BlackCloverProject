package com.blackclover.mod.entity;

import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class PatryEntity extends RpgNpcEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private FloatingGrimoireEntity grimoire;

    public PatryEntity(EntityType<? extends PatryEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.PATRY);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (getTarget() == null && grimoire != null) {
            grimoire.discard();
            grimoire = null;
        }
    }

    @Override
    public void onSpellCast(Spell spell) {
        if (grimoire == null || grimoire.isRemoved()) {
            grimoire = FloatingGrimoireEntity.create(this, MagicAttributes.LIGHT);
            level().addFreshEntity(grimoire);
        }
        grimoire.openFor(spell.isUltimate() ? 80 : 38);
        triggerAnim("actions", spell.id());
    }

    @Override
    public void onCombatDash(Vec3 heading) {
        triggerAnim("actions", "dash");
        LightCombat.dashTrail(this, heading);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (recentlyHit) spawnAtLocation(GrimoireItem.create(MagicAttributes.LIGHT));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 3, state ->
                state.setAndContinue(!onGround() ? AIR : state.isMoving() ? WALK : IDLE)));
        var actions = new AnimationController<>(this, "actions", 1, state -> PlayState.STOP)
                .triggerableAnim("dash", RawAnimation.begin().thenPlay("animation.dash"));
        for (Spell spell : MagicAttributes.LIGHT.spells()) {
            actions.triggerableAnim(spell.id(), RawAnimation.begin().thenPlay("animation." + spell.id()));
        }
        controllers.add(actions);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
