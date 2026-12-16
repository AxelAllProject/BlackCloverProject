package com.blackclover.mod.entity;

import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.named.CorpseSpells;
import com.blackclover.mod.magic.named.NamedSpell;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Mort-vivant de Rades (docs/gameplay/ATTAQUE_CAPITALE.md). La masse n'a ni magie ni grimoire : elle marche, frappe, et
 * tombe vite. Les morts numerotes, eux, gardent chacun le sort de leur corps ({@link CorpseSpells}) ; leve par Rades,
 * un mort numerote s'effondre quand son maitre tombe. Meme IA que les autres PNJ, rendu leger (rig du joueur).
 */
public final class UndeadEntity extends RpgNpcEntity {
    private static final EntityDataAccessor<Byte> NUMBER = SynchedEntityData.defineId(UndeadEntity.class, EntityDataSerializers.BYTE);
    /** Numeros des morts de Rades, dans l'ordre ou il les leve. */
    public static final int[] NUMBERS = {1, 2, 4, 3};

    @Nullable private UUID summoner;
    private long castingUntil;

    public UndeadEntity(EntityType<? extends UndeadEntity> type, Level level, RpgNpcDefinition definition) {
        super(type, level, definition);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(NUMBER, (byte) 0);
    }

    /** Numero du corps, de 1 a 4 ; 0 pour un mort de la masse. */
    public int number() { return entityData.get(NUMBER); }
    public void setNumber(int number) { entityData.set(NUMBER, (byte) number); }

    /** Un mort numerote ne connait que le sort de son corps ; la masse n'en a aucun. */
    @Override
    public boolean knowsSpell(String id) {
        String own = CorpseSpells.spellOf(number());
        return own != null && own.equals(id) && definition().knowsSpell(id);
    }

    /** Celui qui l'a leve, s'il est charge ; null sinon. */
    @Nullable
    public LivingEntity summoner() {
        return summoner != null && level() instanceof ServerLevel level && level.getEntity(summoner) instanceof LivingEntity living ? living : null;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (isRemoved()) return;
        // La magie qui le tenait debout s'arrete avec son maitre.
        if (summoner != null && tickCount % 20 == 5 && !(summoner() != null && summoner().isAlive())) {
            crumble();
            return;
        }
        // Amene par l'attaque de la capitale : il ne lache pas le joueur vise et marche sur lui, meme au-dela de sa vue.
        var owner = eventOwner() != null && tickCount % 10 == 9 ? com.blackclover.mod.rpg.CapitalAttack.owner(this) : null;
        if (owner != null && owner.level() == level() && mayFight(owner)) {
            if (getTarget() != owner) setTarget(owner);
            if (distanceToSqr(owner) > 18 * 18) getNavigation().moveTo(owner, 1);
        }
    }

    /** Il retombe en poussiere, sans butin ni victoire. */
    public void crumble() {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1, getZ(), 14, .3, .5, .3, .03);
            level.playSound(null, blockPosition(), SoundEvents.SKELETON_DEATH, SoundSource.HOSTILE, .8f, .6f);
        }
        discard();
    }

    @Override
    public void onSpellCast(Spell spell) {
        super.onSpellCast(spell);
        if (spell instanceof NamedSpell named) castingUntil = level().getGameTime() + named.commitTicks();
    }

    @Override
    public boolean isCommittedToSpell() { return super.isCommittedToSpell() || level().getGameTime() < castingUntil; }

    // ---------------------------------------------------------------- Rades leve ses morts

    /** Morts numerotes debout leves par ce lanceur. */
    public static List<UndeadEntity> raised(LivingEntity master) {
        return master.level().getEntitiesOfClass(UndeadEntity.class, master.getBoundingBox().inflate(48, 16, 48),
                corpse -> corpse.isAlive() && master.getUUID().equals(corpse.summoner));
    }

    /**
     * Rades leve le prochain mort numerote, a cote de lui : Carl, puis Alfred, Jimmy, David. Deux au plus a la fois.
     * Null s'il n'y a pas de place ou s'il en a deja assez.
     */
    @Nullable
    public static UndeadEntity raise(RpgNpcEntity master, LivingEntity target) {
        List<UndeadEntity> standing = raised(master);
        if (standing.size() >= com.blackclover.mod.magic.named.WraithSpells.RAISED || !(master.level() instanceof ServerLevel level)) return null;
        int number = 0;
        for (int candidate : NUMBERS) {
            if (standing.stream().noneMatch(corpse -> corpse.number() == candidate)) {
                number = candidate;
                break;
            }
        }
        Vec3 ahead = target.position().subtract(master.position()).multiply(1, 0, 1);
        ahead = ahead.lengthSqr() < 1e-4 ? master.getLookAngle().multiply(1, 0, 1) : ahead.normalize();
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x).scale(standing.isEmpty() ? 2.2 : -2.2);
        for (Vec3 offset : new Vec3[]{side.add(ahead.scale(.8)), side.scale(-1).add(ahead.scale(.8)), ahead.scale(2), side}) {
            BlockPos base = BlockPos.containing(master.position().add(offset));
            for (int dy : new int[]{0, 1, -1}) {
                BlockPos feet = base.above(dy);
                if (!level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) continue;
                UndeadEntity corpse = ModEntities.RADES_CORPSE.get().create(level);
                if (corpse == null) return null;
                corpse.moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, master.getYRot(), 0);
                if (!level.noCollision(corpse)) continue;
                corpse.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.MOB_SUMMONED, null, null);
                corpse.setNumber(number);
                corpse.summoner = master.getUUID();
                if (master.eventOwner() != null) corpse.joinEvent(master.eventOwner());
                level.addFreshEntity(corpse);
                corpse.setTarget(target);
                level.sendParticles(ParticleTypes.SOUL, corpse.getX(), corpse.getY() + .2, corpse.getZ(), 30, .4, .1, .4, .06);
                level.sendParticles(ParticleTypes.SCULK_SOUL, corpse.getX(), corpse.getY() + 1, corpse.getZ(), 12, .3, .6, .3, .02);
                level.playSound(null, feet, SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.HOSTILE, .9f, .5f);
                return corpse;
            }
        }
        return null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (number() > 0) tag.putByte("BlackCloverCorpseNumber", (byte) number());
        if (summoner != null) tag.putUUID("BlackCloverSummoner", summoner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setNumber(tag.getByte("BlackCloverCorpseNumber"));
        summoner = tag.hasUUID("BlackCloverSummoner") ? tag.getUUID("BlackCloverSummoner") : null;
    }
}
