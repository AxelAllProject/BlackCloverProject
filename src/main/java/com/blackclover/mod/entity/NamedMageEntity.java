package com.blackclover.mod.entity;

import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.named.NamedSpell;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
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

    /** Protection passagere dressee par un sort : part des degats arretee, points absorbes avant de ceder, et demi-angle couvert. */
    public enum Ward {
        NONE(0, 0, 0),
        /** Rempart de Heath : fixe dans la direction ou il est leve, donc contournable. */
        ICE(.75f, 14, 80),
        /** Armure de Mars : elle couvre tout, arrete moins, tient plus longtemps. */
        CRYSTAL(.45f, 24, 180),
        /** Coque de gelee de Sally : elle amortit de partout, et fond vite. */
        GEL(.55f, 18, 180),
        /** Bouclier que Carl, mort numero 1, dresse sur Rades. */
        BARRIER(.5f, 20, 180);

        private final float cut, strength, angle;

        Ward(float cut, float strength, float angle) {
            this.cut = cut;
            this.strength = strength;
            this.angle = angle;
        }
    }

    private static final EntityDataAccessor<Byte> WARD = SynchedEntityData.defineId(NamedMageEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private FloatingGrimoireEntity grimoire;
    private long castingUntil, wardUntil;
    private float wardLeft, wardYaw;

    public NamedMageEntity(EntityType<? extends NamedMageEntity> type, Level level, RpgNpcDefinition definition) {
        super(type, level, definition);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (ward() != Ward.NONE && level().getGameTime() >= wardUntil) entityData.set(WARD, (byte) 0);
        if (getTarget() == null && grimoire != null) {
            grimoire.discard();
            grimoire = null;
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(WARD, (byte) 0);
    }

    // ---------------------------------------------------------------- protection

    public Ward ward() { return Ward.values()[Math.floorMod(entityData.get(WARD), Ward.values().length)]; }

    /** Dresse une protection, tournee vers ou il regarde. Faux si une autre tient encore. */
    public boolean raiseWard(Ward ward, int ticks) {
        if (ward() != Ward.NONE) return false;
        entityData.set(WARD, (byte) ward.ordinal());
        wardUntil = level().getGameTime() + ticks;
        wardLeft = ward.strength;
        wardYaw = getYRot();
        return true;
    }

    /** La protection encaisse sa part du coup et cede quand elle en a trop pris. Un coup dans le dos passe entier. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        Ward ward = ward();
        if (level().isClientSide || ward == Ward.NONE || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        Vec3 from = source.getEntity() != null ? source.getEntity().position() : source.getSourcePosition();
        if (from != null && ward.angle < 180) {
            Vec3 to = from.subtract(position());
            float bearing = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            if (Math.abs(Mth.wrapDegrees(bearing - wardYaw)) > ward.angle) return super.hurt(source, amount);
        }
        float stopped = amount * ward.cut;
        boolean hurt = super.hurt(source, amount - stopped);
        if (hurt) {
            wardLeft -= stopped;
            level().playSound(null, blockPosition(), SoundEvents.GLASS_HIT, SoundSource.HOSTILE, 1, .8f);
            if (wardLeft <= 0) {
                entityData.set(WARD, (byte) 0);
                // Le rempart de glace tombe avec sa propre entite ; l'armure, elle, vole en eclats sur lui.
                if (ward == Ward.GEL && level() instanceof ServerLevel level) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SLIME_BLOCK.defaultBlockState()), getX(), getY() + 1.1, getZ(), 40, .45, .6, .45, .1);
                    level.playSound(null, blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.4f, .7f);
                }
                if (ward == Ward.CRYSTAL && level() instanceof ServerLevel level) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIAMOND_BLOCK.defaultBlockState()), getX(), getY() + 1.1, getZ(), 50, .45, .6, .45, .1);
                    level.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.5f, .6f);
                }
            }
        }
        return hurt;
    }

    // ---------------------------------------------------------------- sorts

    @Override
    public void onSpellCast(Spell spell) {
        if (hasEffect(MobEffects.INVISIBILITY)) {
            // Cache dans la fumee, son grimoire ne doit pas le trahir.
            if (grimoire != null) grimoire.discard();
            grimoire = null;
        } else {
            if (grimoire == null || grimoire.isRemoved()) {
                grimoire = FloatingGrimoireEntity.create(this, magic());
                level().addFreshEntity(grimoire);
            }
            grimoire.openFor(44);
        }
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
