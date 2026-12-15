package com.blackclover.mod.entity;

import com.blackclover.mod.form.Form;
import com.blackclover.mod.magic.light.LightAllies;
import com.blackclover.mod.magic.light.LightForm;
import com.blackclover.mod.magic.light.LightForms;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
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

    private static final EntityDataAccessor<Byte> LOOK = SynchedEntityData.defineId(PatryEntity.class, EntityDataSerializers.BYTE);

    public PatryEntity(EntityType<? extends PatryEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.PATRY);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LOOK, (byte) 0);
    }

    /** Forme connue des deux cotes : elle choisit le modele et la vitesse des clips. */
    public LightForm look() { return LightForm.byOrdinal(entityData.get(LOOK)); }

    /** Elfe noir, ou protecteur d'Elysia s'il se bat au cote d'un joueur qui lui est allie. */
    @Override
    protected Form combatForm() {
        boolean escort = LightAllies.near(this, 24).stream().anyMatch(ServerPlayer.class::isInstance);
        return escort ? LightForms.PROTECTOR : LightForms.DARK_ELF;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        entityData.set(LOOK, (byte) LightForm.of(this).ordinal());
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
        controllers.add(new AnimationController<>(this, "movement", 3, state -> {
            // Les files d'animation de GeckoLib gardent les os du modele pour lequel elles ont ete faites.
            if (drawn != look()) {
                drawn = look();
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(!onGround() ? AIR : state.isMoving() ? WALK : IDLE);
        }));
        var actions = new AnimationController<>(this, "actions", 1, state -> PlayState.STOP)
                .setAnimationSpeedHandler(patry -> (double) patry.clipSpeed())
                .triggerableAnim("dash", RawAnimation.begin().thenPlay("animation.dash"));
        for (Spell spell : MagicAttributes.LIGHT.spells()) {
            actions.triggerableAnim(spell.id(), RawAnimation.begin().thenPlay("animation." + spell.id()));
        }
        controllers.add(actions);
    }

    /** Forme du dernier rendu, cote client. */
    private LightForm drawn = LightForm.BASE;

    /** Le geste d'un sort suit la frise de sa forme. */
    private float clipSpeed() {
        var controller = cache.getManagerForId(getId()).getAnimationControllers().get("actions");
        var clip = controller == null ? null : controller.getCurrentAnimation();
        String name = clip == null ? "" : clip.animation().name();
        return name.startsWith("animation.") ? look().clipSpeed(name.substring("animation.".length())) : 1;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
