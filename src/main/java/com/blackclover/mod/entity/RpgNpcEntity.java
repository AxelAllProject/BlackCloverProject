package com.blackclover.mod.entity;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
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
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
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

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, true) {
            @Override
            protected void checkAndPerformAttack(LivingEntity target, double squaredDistance) {
                if (squaredDistance <= getAttackReachSqr(target) && mayFight(target)) {
                    CombatEngine.pressNpc(RpgNpcEntity.this);
                }
            }
        });
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, .8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, ServerPlayer.class, 10, true, false, this::mayFight));
    }

    public boolean mayFight(LivingEntity target) {
        if (target == this || isAlliedTo(target)) return false;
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
            mana = Float.isFinite(mana) ? Math.min(maxMana(), mana + BCConfig.MANA_REGEN_PER_SECOND.get().floatValue()
                    + BCConfig.MANA_REGEN_PER_LEVEL.get().floatValue() * (definition.level() - 1)) : maxMana();
            RpgStats.applyAttributes(this);
            grudges.values().removeIf(until -> until <= level().getGameTime());
        }
        if (getTarget() != null && !mayFight(getTarget())) setTarget(null);
        CombatEngine.tickNpc(this);
        LivingEntity target = getTarget();
        if (target != null && tickCount % 60 == 0 && distanceToSqr(target) <= 24 * 24 && hasLineOfSight(target)) {
            useMagic(target);
        }
    }

    protected void useMagic(LivingEntity target) {
        for (String id : definition.spells()) if (SpellCaster.castNpc(this, target, id)) return;
    }

    private int maxMana() {
        return BCConfig.BASE_MAX_MANA.get() + BCConfig.MANA_PER_LEVEL.get() * (definition.level() - 1)
                + (int) Math.round(definition.bonus(RpgStat.MANA));
    }

    public boolean canPay(Spell spell) {
        if (!Float.isFinite(mana)) mana = maxMana();
        return mana >= spell.manaCost() && level().getGameTime() >= cooldowns.getOrDefault(spell.id(), 0L);
    }

    public void finishSpell(Spell spell) {
        mana -= spell.manaCost();
        cooldowns.put(spell.id(), level().getGameTime() + spell.cooldownTicks());
    }

    public void onCombatSwing() { swing(InteractionHand.MAIN_HAND); }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
                                        @Nullable SpawnGroupData group, @Nullable CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, type, group, tag);
        natural = type == MobSpawnType.NATURAL;
        if (natural && definition.spawn().unique().get()) setPersistenceRequired();
        if (definition.style() == CombatStyle.SWORD && getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            setDropChance(EquipmentSlot.MAINHAND, 0);
        }
        xpReward = definition.vanillaXp();
        RpgStats.applyAttributes(this);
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
        if (Float.isFinite(mana)) tag.putFloat("BlackCloverNpcMana", mana);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        natural = tag.getBoolean("BlackCloverNaturalNpc");
        mana = tag.contains("BlackCloverNpcMana") ? Math.max(0, tag.getFloat("BlackCloverNpcMana")) : Float.NaN;
    }
}
