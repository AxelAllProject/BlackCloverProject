package com.blackclover.mod.entity;

import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.gravity.DevilKingGravity;
import com.blackclover.mod.magic.gravity.DevilPresence;
import com.blackclover.mod.magic.gravity.GravityCombat;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Lucifero, Roi demon a 50 % (docs/gameplay/LUCIFERO.md). Il reprend l'IA commune des PNJ ({@code NpcCombatGoal}) avec
 * la magie de gravite, et y ajoute son apparition, sa barre de boss violette, le vol en combat et deux phases : sous
 * 60 % de vie ses recharges raccourcissent et l'aura grossit ; sous 40 %, une fois, il relache son ultime.
 */
public final class LuciferoEntity extends RpgNpcEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
    private static final EntityDataAccessor<Integer> ENTRANCE =
            SynchedEntityData.defineId(LuciferoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE =
            SynchedEntityData.defineId(LuciferoEntity.class, EntityDataSerializers.INT);
    /** Hauteur de vol au-dessus du sol : au repos, en combat a distance, au contact. */
    private static final double HOVER_IDLE = .3, HOVER_FIGHT = 3, HOVER_MELEE = .6;
    /** Seuils de phase (part de la vie). */
    private static final float PHASE_TWO = .6f, PHASE_THREE = .4f;
    /** Hauteur d'ou il sort de la sphere, au debut de l'apparition. */
    private static final double ENTRANCE_LIFT = 4.5;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossBar = new ServerBossEvent(Component.translatable("entity.blackclover.lucifero.boss"),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
    private boolean unleashed;

    public LuciferoEntity(EntityType<? extends LuciferoEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.LUCIFERO);
        setPersistenceRequired();
        setNoGravity(true);
        bossBar.setDarkenScreen(true);
        xpReward = 500;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 600)
                .add(Attributes.ARMOR, 14)
                .add(Attributes.MOVEMENT_SPEED, .32)
                .add(Attributes.ATTACK_DAMAGE, 12)
                .add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.KNOCKBACK_RESISTANCE, .9);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ENTRANCE, DevilPresence.ENTRANCE_TICKS);
        entityData.define(PHASE, 1);
    }

    /** Ticks d'apparition restants : Lucifero descend de sa sphere, intouchable et immobile. */
    public int entranceLeft() { return entityData.get(ENTRANCE); }

    /** Phase de combat : 1, 2 sous 60 % de vie, 3 sous 40 %. */
    public int phase() { return entityData.get(PHASE); }

    /** L'IA peut-elle relacher la Gravite du Roi demon ? Une seule fois, en troisieme phase. */
    public boolean mayUnleash() { return phase() >= 3 && !unleashed && entranceLeft() <= 0; }

    @Override
    public void tick() {
        super.tick();
        setNoGravity(true);
        fallDistance = 0;
    }

    @Override
    protected void customServerAiStep() {
        int entrance = entranceLeft();
        if (entrance > 0) {
            if (entrance == DevilPresence.ENTRANCE_TICKS) {
                // La sphere s'ouvre 8 blocs au-dessus du point d'apparition : il en sort, puis descend jusqu'au sol.
                DevilPresence.entrance(this, true);
                double lift = ENTRANCE_LIFT;
                while (lift > 0 && !level().noCollision(this, getBoundingBox().move(0, lift, 0))) lift -= .5;
                if (lift > 0) setPos(getX(), getY() + lift, getZ());
            }
            entityData.set(ENTRANCE, entrance - 1);
            getNavigation().stop();
            faceNearestPlayer();
            setDeltaMovement(0, entrance > 20 ? -ENTRANCE_LIFT / (DevilPresence.ENTRANCE_TICKS - 20) * 1.1 : 0, 0);
            if (entrance == 1) DevilPresence.landing(this);
            return;
        }
        super.customServerAiStep();
        updatePhase();
        if (!DevilKingGravity.active(this)) hover();
        if (tickCount % 10 == 0) DevilPresence.press((ServerLevel) level(), this);
        bossBar.setProgress(getHealth() / getMaxHealth());
    }

    /** Pendant l'apparition, il fait face au joueur le plus proche. */
    private void faceNearestPlayer() {
        var player = level().getNearestPlayer(this, 64);
        if (player == null) return;
        float yaw = (float) (Math.toDegrees(Math.atan2(player.getZ() - getZ(), player.getX() - getX())) - 90);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** Passe a la phase suivante quand la vie franchit un seuil ; jamais de retour en arriere. */
    public void updatePhase() {
        float health = getHealth() / getMaxHealth();
        int phase = health < PHASE_THREE ? 3 : health < PHASE_TWO ? 2 : 1;
        if (phase > phase()) entityData.set(PHASE, phase);
    }

    /**
     * Vol : Lucifero se tient au-dessus du sol (au repos a peine, a distance de trois blocs) et descend au contact.
     * Le deplacement horizontal reste celui de la navigation commune.
     */
    private void hover() {
        double goal = getTarget() == null ? HOVER_IDLE
                : distanceTo(getTarget()) < 5 || GravityCombat.committed(this) ? HOVER_MELEE : HOVER_FIGHT;
        var below = level().clip(new ClipContext(position().add(0, .5, 0), position().add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        double ground = below.getType() == HitResult.Type.MISS ? getY() - 8 : below.getLocation().y;
        double lift = ground + goal - getY();
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(motion.x, Math.max(-.6, Math.min(.4, lift * .2)), motion.z);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return entranceLeft() > 0 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                || super.isInvulnerableTo(source);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override
    protected float spellCooldownFactor() { return phase() >= 2 ? .75f : 1; }

    @Override
    public boolean isCommittedToSpell() { return super.isCommittedToSpell() || GravityCombat.committed(this); }

    @Override
    public void onSpellCast(Spell spell) {
        if (spell.isUltimate()) unleashed = true;
        triggerAnim("actions", spell.id());
    }

    @Override
    public void onCombatDash(Vec3 heading) { triggerAnim("actions", "dash"); }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    /** Visible pour les tests : la barre de boss et ses joueurs. */
    public ServerBossEvent bossBar() { return bossBar; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("LuciferoEntrance", entranceLeft());
        tag.putInt("LuciferoPhase", phase());
        tag.putBoolean("LuciferoUnleashed", unleashed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("LuciferoEntrance")) entityData.set(ENTRANCE, tag.getInt("LuciferoEntrance"));
        if (tag.contains("LuciferoPhase")) entityData.set(PHASE, Math.max(1, tag.getInt("LuciferoPhase")));
        unleashed = tag.getBoolean("LuciferoUnleashed");
    }

    /** Une apparition ne se rejoue pas : sans apparition a jouer (tests, commandes), le boss est pret tout de suite. */
    public void skipEntrance() { entityData.set(ENTRANCE, 0); }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Il glisse en flottant ({@code walk}) et plane en combat ({@code air}) : il ne pose jamais le pied.
        controllers.add(new AnimationController<>(this, "movement", 4, state -> state.setAndContinue(
                state.isMoving() ? WALK : getTarget() != null ? AIR : IDLE)));
        var actions = new AnimationController<>(this, "actions", 1, state -> PlayState.STOP)
                .triggerableAnim("dash", RawAnimation.begin().thenPlay("animation.dash"))
                .triggerableAnim("entrance", RawAnimation.begin().thenPlay("animation.entrance"));
        for (Spell spell : MagicAttributes.GRAVITY.spells()) {
            actions.triggerableAnim(spell.id(), RawAnimation.begin().thenPlay("animation." + spell.id()));
        }
        controllers.add(actions);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
