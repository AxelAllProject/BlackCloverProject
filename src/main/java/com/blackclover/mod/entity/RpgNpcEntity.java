package com.blackclover.mod.entity;

import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.ai.NpcCombatGoal;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.entity.ai.NpcSquadGoal;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.element.Element;
import com.blackclover.mod.magic.element.ElementMagic;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgKingdom.Relation;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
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

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class RpgNpcEntity extends PathfinderMob {
    private final RpgNpcDefinition definition;
    private final Map<UUID, Long> grudges = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private boolean softLanding;
    private int leapedAt;
    private static final EntityDataAccessor<Byte> ELEMENT = SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> OUTFIT = SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.BYTE);
    /** Variantes de visage et de cheveux par tenue ({@code tools/make_mage_outfits.py}). */
    public static final int OUTFITS = 3;
    private float mana = Float.NaN;
    /** Groupe de ce mage sans nom, ou null s'il est seul. Le plus grade le mene ({@link #squadLeader}). */
    private UUID squad;
    private boolean natural;
    private boolean manualSpawn;
    private long nextTargetSearch;
    /** Ultime deja lance dans ce combat : chaque PNJ ne joue sa carte maitresse qu'une fois par combat. */
    private boolean ultimateSpent;
    /** Forme deja prise dans ce combat ({@link #combatForm}). */
    private boolean formSpent;
    /** Joueur que l'evenement d'histoire qui a amene ce PNJ vise ({@code rpg.CapitalAttack}) ; null hors evenement. */
    @Nullable private UUID eventOwner;
    /** Menace recente par adversaire : degats subis de lui, qui s'estompent a chaque nouveau choix de cible. */
    private final Map<LivingEntity, Float> threat = new java.util.WeakHashMap<>();

    public RpgNpcEntity(EntityType<? extends RpgNpcEntity> type, Level level, RpgNpcDefinition definition) {
        super(type, level);
        this.definition = definition;
        // Tire des la creation : oeuf, commande, apparition naturelle et PNJ d'une ancienne sauvegarde en ont tous un.
        // Une sauvegarde qui connait deja l'element le remplace aussitot.
        if (!level.isClientSide) {
            List<Element> known = definition.elements();
            if (!known.isEmpty()) setElement(known.get(random.nextInt(known.size())));
            entityData.set(OUTFIT, (byte) random.nextInt(OUTFITS));
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ELEMENT, (byte) -1);
        entityData.define(OUTFIT, (byte) 0);
    }

    /** Element de ce mage sans nom, connu du client ; null pour un personnage qui a sa propre magie. */
    @Nullable
    public Element element() {
        int index = entityData.get(ELEMENT);
        return index < 0 || index >= Element.values().length ? null : Element.values()[index];
    }

    public void setElement(@Nullable Element element) {
        entityData.set(ELEMENT, (byte) (element == null ? -1 : element.ordinal()));
    }

    /** Variante de visage et de cheveux, de 0 a {@link #OUTFITS} exclu. */
    public int outfit() { return Math.floorMod(entityData.get(OUTFIT), OUTFITS); }

    /** Magie de ce PNJ : celle de sa fiche, sinon celle de son element, sinon aucune. */
    @Nullable
    public MagicAttribute magic() {
        MagicAttribute own = MagicAttributes.get(definition.magic());
        return own != null || element() == null ? own : MagicAttributes.of(element());
    }

    public boolean knowsSpell(String id) {
        return definition.knowsSpell(id) || magic() instanceof ElementMagic magic && magic.knows(this, id);
    }

    /** A-t-il au moins un sort a lancer ? */
    public boolean knowsMagic() {
        MagicAttribute magic = magic();
        return magic != null && magic.spells().stream().anyMatch(spell -> knowsSpell(spell.id()));
    }

    public void joinSquad(@Nullable UUID id) { squad = id; }

    /** Rattache ce PNJ a l'evenement d'histoire d'un joueur : il part avec lui (deconnexion, mort, autre dimension). */
    public void joinEvent(@Nullable UUID owner) {
        eventOwner = owner;
        if (owner != null) setPersistenceRequired();
    }
    @Nullable public UUID eventOwner() { return eventOwner; }
    @Nullable public UUID squad() { return squad; }

    /** Le plus grade du groupe a portee, lui-meme compris ; a grade egal, toujours le meme. Null sans groupe. */
    @Nullable
    public RpgNpcEntity squadLeader() {
        if (squad == null) return null;
        return level().getEntitiesOfClass(RpgNpcEntity.class, getBoundingBox().inflate(40, 16, 40),
                        npc -> npc.isAlive() && squad.equals(npc.squad)).stream()
                .max(Comparator.<RpgNpcEntity>comparingDouble(npc -> npc.definition.rank().power()).thenComparing(Entity::getUUID))
                .orElse(this);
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
        goalSelector.addGoal(5, new NpcSquadGoal(this));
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
        if (eventOwner != null && tickCount % 20 == 3 && !com.blackclover.mod.rpg.CapitalAttack.keeps(this)) {
            discard();
            return;
        }
        if (getTarget() != null && !mayFight(getTarget())) setTarget(null);
        if (getTarget() != null && tickCount % 40 == 7) refocus();
        if ((ultimateSpent || formSpent) && getTarget() == null && tickCount - getLastHurtByMobTimestamp() > 600) {
            ultimateSpent = formSpent = false;
        }
        transform();
        long now = level().getGameTime();
        if (nextTargetSearch == 0) nextTargetSearch = now + Math.floorMod(getId(), 12);
        if (getTarget() == null && now >= nextTargetSearch) {
            nextTargetSearch = now + 16 + getRandom().nextInt(12);
            findCombatTarget();
        }
        if (softLanding) {
            resetFallDistance();
            if (grounded() && tickCount > leapedAt + 2) softLanding = false;
        }
        CombatEngine.tickNpc(this);
        surfacing();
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
            // Un groupe se bat ensemble : il prend pour cible celle d'un camarade.
            if (squad != null && candidate instanceof RpgNpcEntity mate && mate != this && squad.equals(mate.squad)
                    && mate.getTarget() != null && mate.getTarget().isAlive()
                    && distanceToSqr(mate.getTarget()) < range * range && mayFight(mate.getTarget())) {
                setTarget(mate.getTarget());
                return;
            }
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

    /** Part des PV sous laquelle un PNJ qui a une forme de combat la prend. */
    public static final float FORM_HEALTH = .5f;

    /**
     * Forme que ce PNJ prend quand le combat tourne mal, ou null s'il n'en a pas. Relue a chaque tentative : un
     * personnage peut choisir selon ses allies.
     */
    @Nullable
    protected Form combatForm() { return null; }

    /**
     * Regle commune des formes de PNJ, a cote de celle des ultimes : une fois par combat, sous {@link #FORM_HEALTH} de
     * ses PV. Un PNJ ne paie pas de mana ; la forme tient toute sa duree et garde sa recharge.
     */
    private void transform() {
        if (formSpent || getTarget() == null || getHealth() >= getMaxHealth() * FORM_HEALTH || isCommittedToSpell()) return;
        Form form = combatForm();
        if (form != null && Forms.enter(this, form)) formSpent = true;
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

    /** Appuis au sol, ou corps qui plane juste au-dessus ({@link #hovers}) : il peut bondir, dasher et lancer un coup. */
    public boolean grounded() {
        if (onGround()) return true;
        if (!hovers()) return false;
        var below = getBoundingBox().expandTowards(0, -3.6, 0);
        return level().getBlockCollisions(this, below).iterator().hasNext() || level().containsAnyLiquid(below);
    }

    /**
     * Ce corps, dans cette boite, serait-il dans un liquide ? L'eau qui le porte n'en est pas un tant qu'il se tient a
     * sa surface ; la lave en est toujours un.
     */
    public static boolean wet(LivingEntity entity, net.minecraft.world.phys.AABB box) {
        if (!entity.level().containsAnyLiquid(box)) return false;
        if (!entity.canStandOnFluid(net.minecraft.world.level.material.Fluids.WATER.defaultFluidState())) return true;
        return entity.level().containsAnyLiquid(new net.minecraft.world.phys.AABB(box.minX, Math.min(box.maxY, box.minY + SURFACE_DEPTH), box.minZ, box.maxX, box.maxY, box.maxZ))
                || lava(entity.level(), box);
    }

    private static boolean lava(net.minecraft.world.level.Level level, net.minecraft.world.phys.AABB box) {
        return level.getBlockStates(box).anyMatch(state -> state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA));
    }

    /** Ce sol est-il un liquide qui ne le porte pas ? */
    public boolean shunsFloor(net.minecraft.world.phys.AABB floor) {
        return walksOnWater() ? lava(level(), floor) : level().containsAnyLiquid(floor);
    }

    /** Profondeur, en blocs, jusqu'ou un corps pose sur l'eau y trempe encore. */
    private static final double SURFACE_DEPTH = .6;

    /**
     * Course sur l'eau : en combat, le mana porte tout mage a la surface. Sans cela un PNJ qui nage ne peut ni bondir, ni
     * dasher, ni frapper, et un duel au bord de la mer s'arretait des que l'un des deux y tombait.
     */
    private boolean walksOnWater() { return getTarget() != null && knowsMagic(); }

    @Override
    public boolean canStandOnFluid(net.minecraft.world.level.material.FluidState fluid) {
        return fluid.is(net.minecraft.tags.FluidTags.WATER) && walksOnWater() || super.canStandOnFluid(fluid);
    }

    /** Pose sur l'eau, il n'est pas « dans » l'eau : toutes les regles du sol s'appliquent. */
    @Override
    public boolean isInWater() {
        return super.isInWater() && (!walksOnWater() || submerged());
    }

    /** Sous la surface d'une vraie etendue d'eau : une cascade ou un filet d'eau ne portent ni ne retiennent personne. */
    private boolean submerged() {
        return getFluidHeight(net.minecraft.tags.FluidTags.WATER) > SURFACE_DEPTH && level().getFluidState(blockPosition()).isSource();
    }

    /** Sous l'eau en plein combat : il remonte vite a la surface au lieu de nager. */
    protected boolean surfacing() {
        if (!walksOnWater() || !submerged()) return false;
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(motion.x, Math.min(.55, Math.max(0, motion.y) + .16), motion.z);
        return true;
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(target);
        // Un combattant porte par son mana traverse l'eau ; au calme, il la contourne comme avant.
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.WATER,
                walksOnWater() ? 0 : net.minecraft.world.level.pathfinder.BlockPathTypes.WATER.getMalus());
    }

    /** Vrai pour un personnage qui plane en combat et ne pose jamais le pied. */
    public boolean hovers() { return false; }

    /** Bond volontaire : la reception ne blesse pas, jusqu'au retour au sol. */
    public void softLanding() {
        softLanding = true;
        leapedAt = tickCount;
    }

    public void onCombatSwing() { swing(InteractionHand.MAIN_HAND); }
    public void onSpellCast(Spell spell) {
        com.blackclover.mod.combat.CombatEngine.gesture(this, com.blackclover.mod.combat.CastGesture.of(spell));
    }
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
        if (formSpent) tag.putBoolean("BlackCloverFormSpent", true);
        if (element() != null) tag.putString("BlackCloverElement", element().id());
        if (definition.nameless()) tag.putByte("BlackCloverOutfit", (byte) outfit());
        if (squad != null) tag.putUUID("BlackCloverSquad", squad);
        if (eventOwner != null) tag.putUUID("BlackCloverEventOwner", eventOwner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        natural = tag.getBoolean("BlackCloverNaturalNpc");
        manualSpawn = tag.getBoolean("BlackCloverManualNpc");
        ultimateSpent = tag.getBoolean("BlackCloverUltimateSpent") || tag.getBoolean("LuciferoUnleashed");
        formSpent = tag.getBoolean("BlackCloverFormSpent");
        mana = tag.contains("BlackCloverNpcMana") ? Math.max(0, tag.getFloat("BlackCloverNpcMana")) : Float.NaN;
        Element saved = Element.fromId(tag.getString("BlackCloverElement"));
        if (saved != null && !definition.elements().isEmpty()) setElement(saved);
        if (tag.contains("BlackCloverOutfit")) entityData.set(OUTFIT, tag.getByte("BlackCloverOutfit"));
        squad = tag.hasUUID("BlackCloverSquad") ? tag.getUUID("BlackCloverSquad") : null;
        eventOwner = tag.hasUUID("BlackCloverEventOwner") ? tag.getUUID("BlackCloverEventOwner") : null;
        if (!level().isClientSide) RpgStats.applyAttributesOnLoad(this);
    }
}
