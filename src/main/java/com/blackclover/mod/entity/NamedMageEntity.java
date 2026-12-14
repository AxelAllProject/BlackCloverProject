package com.blackclover.mod.entity;

import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.named.NamedSpell;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * PNJ nomme que personne ne joue : premiers boss de l'histoire (docs/gameplay/PREMIERS_BOSS.md). Une seule classe pour
 * tous : le modele porte le nom de la fiche, les sorts viennent de sa magie et l'IA est celle des autres PNJ.
 */
public final class NamedMageEntity extends RpgNpcEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private FloatingGrimoireEntity grimoire;
    private long castingUntil;

    public NamedMageEntity(EntityType<? extends NamedMageEntity> type, Level level, RpgNpcDefinition definition) {
        super(type, level, definition);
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
            grimoire = FloatingGrimoireEntity.create(this, magic());
            level().addFreshEntity(grimoire);
        }
        grimoire.openFor(44);
        if (spell instanceof NamedSpell named) castingUntil = level().getGameTime() + named.commitTicks();
        triggerAnim("actions", spell.id());
    }

    /** Pendant son geste il reste sur place, face a son adversaire : c'est le moment de s'ecarter ou de frapper. */
    @Override
    public boolean isCommittedToSpell() { return super.isCommittedToSpell() || level().getGameTime() < castingUntil; }

    @Override public void onCombatDash(Vec3 heading) { triggerAnim("actions", "dash"); }

    /** Paume droite : les sorts tenus en main en partent. */
    public static Vec3 hand(LivingEntity caster, float partialTick) {
        float yaw = Mth.lerp(partialTick, caster.yBodyRotO, caster.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-ahead.z, 0, ahead.x);
        return caster.getPosition(partialTick).add(ahead.scale(.75)).add(right.scale(.3)).add(0, caster.getBbHeight() * .68, 0);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 3, state ->
                state.setAndContinue(!onGround() ? AIR : state.isMoving() ? WALK : IDLE)));
        var actions = new AnimationController<>(this, "actions", 2, state -> PlayState.STOP)
                .triggerableAnim("dash", RawAnimation.begin().thenPlay("animation.dash"));
        MagicAttribute magic = MagicAttributes.get(definition().magic());
        if (magic != null) for (Spell spell : magic.spells()) {
            actions.triggerableAnim(spell.id(), RawAnimation.begin().thenPlay("animation." + spell.id()));
        }
        controllers.add(actions);
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
