package com.blackclover.mod.entity;

import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.shadow.FourDevils;
import com.blackclover.mod.magic.shadow.ShadowCombat;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ShadowFxPacket;
import com.blackclover.mod.network.ShadowFxPacket.Clip;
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
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Nacht Faust, vice-capitaine du Taureau noir (docs/gameplay/NACHT.md). IA commune des PNJ ({@code NpcCombatGoal}),
 * magie d'ombre ({@code ShadowCombat}) et Unions ({@code NachtForms}). Meme corps et memes clips que le joueur : le
 * serveur envoie les clips par {@link ShadowFxPacket}, le client les joue ({@code NachtRenderers}).
 */
public final class NachtEntity extends RpgNpcEntity implements GeoEntity {
    /** Pose par le client : les clips viennent de {@code CharacterClips}, inconnu d'un serveur dedie. */
    public static AnimationController.AnimationStateHandler<NachtEntity> animator = state -> PlayState.STOP;
    private static final int DASH_TICKS = 8;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private FloatingGrimoireEntity grimoire;

    public NachtEntity(EntityType<? extends NachtEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.NACHT);
    }

    /** Juste sous Yami (210 PV) : plus fragile, plus rapide, il vit de ses formes. */
    public static AttributeSupplier.Builder createAttributes() {
        return RpgNpcEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 190).add(Attributes.ARMOR, 7).add(Attributes.ATTACK_DAMAGE, 6.5)
                .add(Attributes.MOVEMENT_SPEED, .36).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.KNOCKBACK_RESISTANCE, .2);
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
    public boolean isCommittedToSpell() { return super.isCommittedToSpell() || ShadowCombat.busy(this); }

    @Override
    public void onSpellCast(Spell spell) {
        if (grimoire == null || grimoire.isRemoved()) {
            grimoire = FloatingGrimoireEntity.create(this, MagicAttributes.SHADOW);
            level().addFreshEntity(grimoire);
        }
        grimoire.openFor(spell.isUltimate() ? 180 : 38);
    }

    @Override
    public void onCombatDash(Vec3 heading) {
        if (!FourDevils.active(this)) BCNetwork.sendNear(this, ShadowFxPacket.clip(getId(), Clip.DASH, DASH_TICKS));
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (recentlyHit) spawnAtLocation(GrimoireItem.create(MagicAttributes.SHADOW));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, state -> animator.handle(state)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
