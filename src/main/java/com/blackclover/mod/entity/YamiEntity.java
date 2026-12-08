package com.blackclover.mod.entity;

import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.dark.DarkCombat;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
 * Yami Sukehiro, capitaine du Taureau noir (docs/gameplay/YAMI_PNJ.md). IA commune des PNJ ({@code NpcCombatGoal}),
 * magie des tenebres ({@code DarkCombat}) et katana en main ; modele GeckoLib {@code yami_sukehiro}, celui de
 * l'apparence de joueur, avec son grimoire des tenebres flottant.
 */
public final class YamiEntity extends RpgNpcEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
    /** Clip de la cinematique de l'ultime, de la meme duree que sa liberation (DimensionTimeline.RELEASE). */
    private static final String ULTIMATE = "dimension_slash_ultimate";
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private FloatingGrimoireEntity grimoire;

    public YamiEntity(EntityType<? extends YamiEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.YAMI);
    }

    /** Nettement sous Licht (260), Patry (271) et Julius (300) ; bien au-dessus d'un capitaine ordinaire (42). */
    public static AttributeSupplier.Builder createAttributes() {
        return RpgNpcEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 210).add(Attributes.ARMOR, 8).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.MOVEMENT_SPEED, .34).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.KNOCKBACK_RESISTANCE, .3);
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
    public boolean isCommittedToSpell() { return super.isCommittedToSpell() || DarkCombat.committed(this); }

    @Override
    public void onSpellCast(Spell spell) {
        if (grimoire == null || grimoire.isRemoved()) {
            grimoire = FloatingGrimoireEntity.create(this, MagicAttributes.DARK);
            level().addFreshEntity(grimoire);
        }
        grimoire.openFor(spell.isUltimate() ? 210 : 38);
        triggerAnim("actions", spell.isUltimate() ? ULTIMATE : spell.id());
    }

    @Override
    public void onCombatDash(Vec3 heading) { triggerAnim("actions", "dash"); }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (recentlyHit) spawnAtLocation(GrimoireItem.create(MagicAttributes.DARK));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 3, state ->
                state.setAndContinue(!onGround() ? AIR : state.isMoving() ? WALK : IDLE)));
        // Clips de yami_sukehiro.animation.json : animation.<identifiant du sort>, dash et la cinematique de l'ultime.
        var actions = new AnimationController<>(this, "actions", 1, state -> PlayState.STOP)
                .triggerableAnim("dash", RawAnimation.begin().thenPlay("animation.dash"))
                .triggerableAnim(ULTIMATE, RawAnimation.begin().thenPlay("animation." + ULTIMATE));
        for (Spell spell : MagicAttributes.DARK.spells()) {
            if (!spell.isUltimate()) actions.triggerableAnim(spell.id(), RawAnimation.begin().thenPlay("animation." + spell.id()));
        }
        controllers.add(actions);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
