package com.blackclover.mod.entity;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.ai.NpcCombatGoal;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgKingdom.Relation;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class RpgNpcEntity extends PathfinderMob {
    private final RpgNpcDefinition definition;
    private final Map<UUID, Long> grudges = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private float mana = Float.NaN;
    private boolean natural;
    private boolean manualSpawn;
    private long nextTargetSearch;

    public RpgNpcEntity(EntityType<? extends RpgNpcEntity> type, Level level, RpgNpcDefinition definition) {
        super(type, level);
        this.definition = definition;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 42).add(Attributes.MOVEMENT_SPEED, .27)
                .add(Attributes.ARMOR, 4).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 24);
    }

    public RpgNpcDefinition definition() { return definition; }
    public boolean naturallySpawned() { return natural; }
    public boolean manuallySpawned() { return manualSpawn; }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new NpcCombatGoal(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, .8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    public boolean mayFight(LivingEntity target) {
        if (target == this || !target.isAlive() || !target.isAttackable() || target.level() != level()
                || isAlliedTo(target)) return false;
        if (target instanceof ServerPlayer player) {
            return level().getDifficulty() != Difficulty.PEACEFUL && !player.isCreative() && !player.isSpectator()
                    && (grudges.getOrDefault(player.getUUID(), 0L) > level().getGameTime()
                    || RpgDiplomacy.between(this, player) == Relation.HOSTILE);
        }
        if (target instanceof RpgNpcEntity npc) return RpgDiplomacy.between(this, npc) == Relation.HOSTILE;
        return target == getTarget();
    }

    /** Returns true once per engagement. Reputation uses that edge, not every hit in the combo. */
    public boolean provokedBy(ServerPlayer player) {
        long now = level().getGameTime();
        long before = grudges.getOrDefault(player.getUUID(), 0L);
        grudges.put(player.getUUID(), now + 600);
        if (mayFight(player)) setTarget(player);
        return before <= now;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 1) {
            xpReward = definition.vanillaXp();
            mana = Float.isFinite(mana) ? Math.min(maxMana(), mana + (BCConfig.MANA_REGEN_PER_SECOND.get().floatValue()
                    + BCConfig.MANA_REGEN_PER_LEVEL.get().floatValue() * (definition.level() - 1)) * manaFactor()) : maxMana();
            RpgStats.applyAttributes(this);
            NpcEndurance.tick(this);
            grudges.values().removeIf(until -> until <= level().getGameTime());
            cooldowns.values().removeIf(until -> until <= level().getGameTime());
        }
        if (getTarget() != null && !mayFight(getTarget())) setTarget(null);
        long now = level().getGameTime();
        if (nextTargetSearch == 0) nextTargetSearch = now + Math.floorMod(getId(), 12);
        if (getTarget() == null && now >= nextTargetSearch) {
            nextTargetSearch = now + 16 + getRandom().nextInt(12);
            findCombatTarget();
        }
        CombatEngine.tickNpc(this);
    }

    /** Ecart maximal entre la tete et le buste, en degres, comme un joueur. */
    private static final float HEAD_TWIST = 50;

    @Override
    public void tick() {
        super.tick();
        // Le client deduit le buste du deplacement : en pas chasse ou en recul, il partait de cote pendant
        // que la tete fixait l'adversaire (tete retournee, corps vu par la tranche). Il suit la tete.
        if (level().isClientSide) {
            float twist = net.minecraft.util.Mth.wrapDegrees(yHeadRot - yBodyRot);
            if (Math.abs(twist) > HEAD_TWIST) {
                float turn = twist - Math.copySign(HEAD_TWIST, twist);
                yBodyRot += turn;
                yBodyRotO += turn;
            }
        }
    }

    private void findCombatTarget() {
        double range = getAttributeValue(Attributes.FOLLOW_RANGE);
        LivingEntity nearest = null;
        double best = range * range;
        for (LivingEntity candidate : level().getEntitiesOfClass(LivingEntity.class,
                getBoundingBox().inflate(range, Math.min(range, 12), range),
                e -> e instanceof RpgNpcEntity || e instanceof ServerPlayer)) {
            if (candidate instanceof RpgNpcEntity ally && ally != this && distanceToSqr(ally) < 100
                    && RpgDiplomacy.between(this, ally) == Relation.ALLIED) {
                LivingEntity attacker = ally.getLastHurtByMob();
                if (attacker == null || ally.tickCount - ally.getLastHurtByMobTimestamp() > 80
                        || distanceToSqr(attacker) > range * range || !hasLineOfSight(ally)) continue;
                if (mayFight(attacker) || canAssistAgainst(ally, attacker)) {
                    setTarget(attacker);
                    return;
                }
            } else {
                double distance = distanceToSqr(candidate);
                if (distance < best && mayFight(candidate) && hasLineOfSight(candidate)) {
                    nearest = candidate;
                    best = distance;
                }
            }
        }
        if (nearest != null) setTarget(nearest);
    }

    private boolean canAssistAgainst(RpgNpcEntity ally, LivingEntity attacker) {
        if (attacker instanceof Enemy) return attacker.isAlive() && !isAlliedTo(attacker);
        if (!(attacker instanceof ServerPlayer player) || !player.isAlive() || isAlliedTo(player) || !ally.mayFight(player)
                || level().getDifficulty() == Difficulty.PEACEFUL
                || RpgDiplomacy.between(this, player) == Relation.ALLIED) return false;
        grudges.put(player.getUUID(), level().getGameTime() + 100);
        return mayFight(player);
    }

    private int maxMana() {
        return (int) Math.round((BCConfig.BASE_MAX_MANA.get() + BCConfig.MANA_PER_LEVEL.get() * (definition.level() - 1)
                + definition.bonus(RpgStat.MANA)) * manaFactor());
    }

    /** Reserve et regeneration de mana de ce PNJ, relatives a la regle commune (Lucifero en a bien plus). */
    protected float manaFactor() { return 1; }

    public float manaAfter(Spell spell) {
        if (!Float.isFinite(mana)) mana = maxMana();
        return (mana - spell.manaCost()) / Math.max(1, maxMana());
    }

    public boolean hasManaReserve() { return !Float.isFinite(mana) || mana >= maxMana() * .18f; }

    public boolean canPay(Spell spell) {
        return manaAfter(spell) >= 0 && level().getGameTime() >= cooldowns.getOrDefault(spell.id(), 0L);
    }

    public void finishSpell(Spell spell) {
        mana -= spell.manaCost();
        cooldowns.put(spell.id(), level().getGameTime() + Math.round(spell.npcCooldownTicks() * spellCooldownFactor()));
    }

    /** Multiplicateur des recharges de sort de ce PNJ (Lucifero les raccourcit dans sa deuxieme phase). */
    protected float spellCooldownFactor() { return 1; }

    /**
     * Un PNJ en plein combat ne disparait pas, meme projete loin du joueur (Poing du roi, recul) : il ne redevient
     * effacable qu'une fois sans cible et sans coup recu depuis trente secondes.
     */
    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return getTarget() == null && tickCount - getLastHurtByMobTimestamp() > 600 && super.removeWhenFarAway(distanceSqr);
    }

    public void onCombatSwing() { swing(InteractionHand.MAIN_HAND); }
    public void onSpellCast(Spell spell) { swing(InteractionHand.MAIN_HAND); }
    public void onCombatDash(Vec3 heading) {}
    public boolean isCommittedToSpell() { return com.blackclover.mod.magic.light.LightCombat.committed(this); }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
                                        @Nullable SpawnGroupData group, @Nullable CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, type, group, tag);
        natural = type == MobSpawnType.NATURAL;
        manualSpawn = type == MobSpawnType.SPAWN_EGG || type == MobSpawnType.COMMAND;
        if (natural && definition.spawn().unique().get()) setPersistenceRequired();
        if (definition.style() == CombatStyle.SWORD && getMainHandItem().isEmpty()) {
            var sword = ForgeRegistries.ITEMS.getValue(definition.swordItem());
            ItemStack equipment = sword == null ? ItemStack.EMPTY : new ItemStack(sword);
            setItemSlot(EquipmentSlot.MAINHAND, CombatStyle.SWORD.matches(equipment) ? equipment : new ItemStack(Items.IRON_SWORD));
            setDropChance(EquipmentSlot.MAINHAND, 0);
        }
        xpReward = definition.vanillaXp();
        RpgStats.applyAttributes(this);
        NpcEndurance.applyHealth(this);
        setHealth(getMaxHealth());
        return result;
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (recentlyHit && definition.lootCount() > 0) {
            var item = ForgeRegistries.ITEMS.getValue(definition.loot());
            if (item != null && item != Items.AIR) spawnAtLocation(new ItemStack(item, definition.lootCount()));
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("BlackCloverNaturalNpc", natural);
        if (manualSpawn) tag.putBoolean("BlackCloverManualNpc", true);
        if (Float.isFinite(mana)) tag.putFloat("BlackCloverNpcMana", mana);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        natural = tag.getBoolean("BlackCloverNaturalNpc");
        manualSpawn = tag.getBoolean("BlackCloverManualNpc");
        mana = tag.contains("BlackCloverNpcMana") ? Math.max(0, tag.getFloat("BlackCloverNpcMana")) : Float.NaN;
        if (!level().isClientSide) RpgStats.applyAttributesOnLoad(this);
    }
}
