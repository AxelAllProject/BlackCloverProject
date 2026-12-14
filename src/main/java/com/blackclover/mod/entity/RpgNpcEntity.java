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
import com.blackclover.mod.rpg.RpgRank;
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
    /** Ultime deja lance dans ce combat : chaque PNJ ne joue sa carte maitresse qu'une fois par combat. */
    private boolean ultimateSpent;
    /** Menace recente par adversaire : degats subis de lui, qui s'estompent a chaque nouveau choix de cible. */
    private final Map<LivingEntity, Float> threat = new java.util.WeakHashMap<>();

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
                    + BCConfig.MANA_REGEN_PER_LEVEL.get().floatValue() * (definition.level() - 1)) * manaScale()) : maxMana();
            RpgStats.applyAttributes(this);
            NpcEndurance.tick(this);
            grudges.values().removeIf(until -> until <= level().getGameTime());
            cooldowns.values().removeIf(until -> until <= level().getGameTime());
        }
        if (getTarget() != null && !mayFight(getTarget())) setTarget(null);
        if (getTarget() != null && tickCount % 40 == 7) refocus();
        if (ultimateSpent && getTarget() == null && tickCount - getLastHurtByMobTimestamp() > 600) ultimateSpent = false;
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

    /** Ecart de score qu'un autre adversaire doit creuser pour detourner le PNJ de sa cible : pas de va-et-vient. */
    private static final double FOCUS_MARGIN = .2;

    /**
     * Choix de cible commun a tous les PNJ, en plein combat : parmi ceux qui le visent ou l'ont frappe recemment,
     * il se tourne vers l'adversaire nettement plus interessant : plus entame, plus proche, ou qui lui fait le plus
     * de mal ces dernieres secondes. Sans cela, le premier attaquant restait la cible tout le combat, et un
     * adversaire presque mort se reposait a cote.
     */
    private void refocus() {
        LivingEntity current = getTarget();
        float total = 0;
        for (float value : threat.values()) total += value;
        LivingEntity best = current;
        double bestScore = focusScore(current, total) - FOCUS_MARGIN;
        LivingEntity attacker = getLastHurtByMob();
        for (LivingEntity foe : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(24),
                e -> e != this && e != current && e.isAlive() && (e == attacker || threat.containsKey(e)
                        || e instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == this))) {
            if (!mayFight(foe) || !hasLineOfSight(foe)) continue;
            double score = focusScore(foe, total);
            if (score < bestScore) {
                best = foe;
                bestScore = score;
            }
        }
        threat.replaceAll((foe, value) -> value * .6f);
        threat.values().removeIf(value -> value < .5f);
        if (best != current) setTarget(best);
    }

    /** Plus bas, plus interessant : part de PV restante, un peu de distance, moins la part de la menace recente. */
    private double focusScore(LivingEntity foe, float totalThreat) {
        double share = totalThreat <= 0 ? 0 : threat.getOrDefault(foe, 0f) / totalThreat;
        return foe.getHealth() / Math.max(1, foe.getMaxHealth()) + .15 * Math.min(1, distanceTo(foe) / 24) - .5 * share;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        float before = getHealth();
        super.actuallyHurt(source, amount);
        if (source.getEntity() instanceof LivingEntity attacker && attacker != this && before > getHealth()) {
            threat.merge(attacker, before - getHealth(), Float::sum);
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

    public float mana() { return Float.isFinite(mana) ? mana : (mana = maxMana()); }
    public void spendMana(float amount) { mana = Math.max(0, mana() - amount); }

    public int maxMana() {
        return (int) Math.round((BCConfig.BASE_MAX_MANA.get() + BCConfig.MANA_PER_LEVEL.get() * (definition.level() - 1)
                + definition.bonus(RpgStat.MANA)) * manaScale());
    }

    /**
     * Reserve et regeneration de mana selon le rang, la meme regle pour tous : l'echelle humaine s'arrete a
     * l'Empereur-Mage (puissance 8) ; chaque palier au-dessus (demons supremes) ajoute une reserve entiere.
     */
    public float manaScale() {
        return (float) (1 + Math.max(0, definition.rank().power() - RpgRank.WIZARD_KING.power()));
    }

    /** Part des PV sous laquelle tout PNJ peut ouvrir son ultime. */
    public static final float ULTIMATE_HEALTH = .75f;

    /**
     * Regle commune des ultimes de PNJ, la meme pour tous (Lucifero, Yami, Licht...) : une fois par combat, quand le
     * PNJ est entame (sous {@link #ULTIMATE_HEALTH} de ses PV) ou quand au moins deux adversaires le prennent pour
     * cible. La puissance de l'ultime vient du sort, jamais d'une exception par perso.
     */
    public boolean mayUseUltimate(LivingEntity target) {
        return !ultimateSpent && (getHealth() < getMaxHealth() * ULTIMATE_HEALTH || outnumbered());
    }

    /** Deux adversaires ou plus, a 32 blocs, qui le visent (PNJ ou monstre) ou peuvent le combattre (joueur). */
    public boolean outnumbered() {
        int foes = 0;
        for (LivingEntity living : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(32))) {
            if (living == this || !living.isAlive() || !mayFight(living)) continue;
            boolean foe = living instanceof net.minecraft.world.entity.Mob mob ? mob.getTarget() == this
                    : living instanceof Player player && !player.isCreative() && !player.isSpectator();
            if (foe && ++foes >= 2) return true;
        }
        return false;
    }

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
        cooldowns.put(spell.id(), level().getGameTime() + spell.npcCooldownTicks());
        if (spell.isUltimate()) ultimateSpent = true;
    }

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
        if (ultimateSpent) tag.putBoolean("BlackCloverUltimateSpent", true);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        natural = tag.getBoolean("BlackCloverNaturalNpc");
        manualSpawn = tag.getBoolean("BlackCloverManualNpc");
        ultimateSpent = tag.getBoolean("BlackCloverUltimateSpent") || tag.getBoolean("LuciferoUnleashed");
        mana = tag.contains("BlackCloverNpcMana") ? Math.max(0, tag.getFloat("BlackCloverNpcMana")) : Float.NaN;
        if (!level().isClientSide) RpgStats.applyAttributesOnLoad(this);
    }
}
