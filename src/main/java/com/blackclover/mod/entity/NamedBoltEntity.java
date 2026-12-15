package com.blackclover.mod.entity;

import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.named.ChainSpells;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.magic.named.IceSpells;
import com.blackclover.mod.magic.named.SmokeSpells;
import com.blackclover.mod.magic.named.AshSpells;
import com.blackclover.mod.magic.named.CorpseSpells;
import com.blackclover.mod.magic.named.GelSpells;
import com.blackclover.mod.magic.named.WraithSpells;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * Projectile des PNJ nommes. Il reste d'abord dans la main du lanceur, le temps d'etre vu, puis vise la cible la ou elle
 * se trouve a cet instant : bouger au bon moment suffit. Comme tout projectile, il se fige, se renvoie et s'arrete au mur.
 */
public final class NamedBoltEntity extends Projectile {
    /** Forme du projectile : annonce et duree de vol en ticks, vitesse en blocs par tick. */
    public enum Kind {
        /** Chaine de Revchi : elle reste accrochee un instant a ce qu'elle touche. */
        CHAIN(11, 11, 1.2, 9),
        /** Croc de glace de Heath, suspendu au-dessus de lui. */
        ICE_FANG(13, 24, 1.15, 0),
        /** Volutes de Lotus : lentes, elles suivent leur cible et s'enroulent autour d'elle. */
        SMOKE(10, 44, .5, SmokeSpells.BIND_TICKS, .11),
        /** Spectre de Rades : lent, il suit sa cible un temps puis file tout droit. */
        WRAITH(12, 40, .62, 0, .16),
        /** Eclat de Valtos : il attend dans une porte ouverte a cote de la cible, puis en sort. */
        SPACE_SHARD(16, 16, 1.3, 0, 0),
        /** Salamandre gluante de Sally : elle rampe au ras du sol vers sa cible. */
        GEL(9, 40, .55, 0, .12),
        /** Cendre maudite de Catherine. */
        ASH(11, 26, .8, 0, 0),
        /** Foudre d'Alfred, mort numero 2 : la plus rapide. */
        SPARK(8, 14, 1.8, 0, 0),
        /** Balle maudite de Jimmy, mort numero 4. */
        CURSE_BULLET(10, 24, 1.4, 0, 0);

        private final int windup, flight, hold;
        private final double speed, steer;

        /**
         * {@code hold} : ticks pendant lesquels il reste visible sur ce qu'il a touche ; {@code steer} : part de la
         * direction de la cible reprise a chaque tick, 0 pour un tir droit. Un pas de cote brusque deborde ceux qui suivent.
         */
        Kind(int windup, int flight, double speed, int hold, double steer) {
            this.hold = hold;
            this.windup = windup;
            this.flight = flight;
            this.speed = speed;
            this.steer = steer;
        }

        Kind(int windup, int flight, double speed, int hold) { this(windup, flight, speed, hold, 0); }

        public int windup() { return windup; }
    }

    /** Ticks entre deux projectiles d'une meme salve. */
    private static final int SALVO = 5;
    /** Distance de la porte de Valtos a sa cible, en blocs. */
    public static final double GATE_SIDE = 3.6;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SLOT = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LOOSE = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.BOOLEAN);

    private LivingEntity target;
    private float damage;
    private int flown, held;

    public NamedBoltEntity(EntityType<? extends NamedBoltEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static boolean launch(RpgNpcEntity caster, LivingEntity target, Kind kind, float damage) {
        return launch(caster, target, kind, damage, 0);
    }

    /** {@code slot} : place dans une salve ; chacun part a son tour. */
    public static boolean launch(RpgNpcEntity caster, LivingEntity target, Kind kind, float damage, int slot) {
        NamedBoltEntity bolt = new NamedBoltEntity(ModEntities.NAMED_BOLT.get(), caster.level());
        bolt.setOwner(caster);
        bolt.target = target;
        bolt.damage = damage;
        bolt.entityData.set(KIND, (byte) kind.ordinal());
        bolt.entityData.set(SLOT, (byte) slot);
        bolt.entityData.set(CASTER, caster.getId());
        bolt.toHand(caster);
        caster.level().addFreshEntity(bolt);
        switch (kind) {
            case CHAIN -> bolt.sound(SoundEvents.CHAIN_STEP, 1, .7f);
            case ICE_FANG -> bolt.sound(SoundEvents.GLASS_PLACE, .8f, 1.3f + slot * .15f);
            case SMOKE -> bolt.sound(SoundEvents.FIRE_EXTINGUISH, .5f, .6f);
            case WRAITH -> bolt.sound(SoundEvents.SOUL_ESCAPE, 1.2f, .7f);
            case SPACE_SHARD -> bolt.sound(SoundEvents.ENDERMAN_TELEPORT, .7f, 1.4f);
            case GEL -> bolt.sound(SoundEvents.SLIME_SQUISH, 1, .8f);
            case ASH -> bolt.sound(SoundEvents.SOUL_SAND_BREAK, 1, .6f);
            case SPARK -> bolt.sound(SoundEvents.BEACON_POWER_SELECT, .6f, 1.8f);
            case CURSE_BULLET -> bolt.sound(SoundEvents.WITHER_SHOOT, .45f, 1.6f);
        }
        return true;
    }

    /**
     * Tir de Valtos : une porte s'ouvre a cote de la cible, a hauteur de poitrine, et l'eclat en sort. Elle prend le cote
     * libre, sinon le dessus. Faux s'il n'y a de place nulle part.
     */
    public static boolean throughGate(RpgNpcEntity caster, LivingEntity target, float damage) {
        Vec3 chest = target.position().add(0, target.getBbHeight() * .6, 0);
        Vec3 to = target.position().subtract(caster.position()).multiply(1, 0, 1);
        Vec3 side = to.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-to.z, 0, to.x).normalize();
        // Plus pres si un mur gene : dans un couloir, la porte s'ouvre quand meme a cote.
        double near = GATE_SIDE * 2 / 3;
        for (Vec3 offset : new Vec3[]{side.scale(GATE_SIDE), side.scale(-GATE_SIDE), side.scale(near), side.scale(-near), new Vec3(0, GATE_SIDE, 0), new Vec3(0, near, 0)}) {
            Vec3 gate = chest.add(offset);
            var line = caster.level().clip(new net.minecraft.world.level.ClipContext(chest, gate, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, target));
            if (line.getType() != HitResult.Type.MISS) continue;
            NamedBoltEntity bolt = new NamedBoltEntity(ModEntities.NAMED_BOLT.get(), caster.level());
            bolt.setOwner(caster);
            bolt.target = target;
            bolt.damage = damage;
            bolt.entityData.set(KIND, (byte) Kind.SPACE_SHARD.ordinal());
            bolt.entityData.set(CASTER, caster.getId());
            bolt.setPos(gate.x, gate.y - bolt.getBbHeight() / 2, gate.z);
            caster.level().addFreshEntity(bolt);
            bolt.sound(SoundEvents.ENDERMAN_TELEPORT, .7f, 1.4f);
            return true;
        }
        return false;
    }

    public Kind kind() { return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)]; }
    public int slot() { return entityData.get(SLOT); }
    /** Ticks passes dans la main, son tour dans la salve compris. */
    public int windup() { return kind().windup + slot() * SALVO; }
    private void sound(SoundEvent sound, float volume, float pitch) { SpellUtil.sound((ServerLevel) level(), position(), sound, volume, pitch); }
    /** Lanceur, cote client compris ; null s'il n'est plus la. */
    public LivingEntity caster() { return level().getEntity(entityData.get(CASTER)) instanceof LivingEntity living ? living : null; }
    /** Encore dans la main du lanceur. */
    public boolean winding() { return !entityData.get(LOOSE); }
    /** Cible accrochee, ou null. */
    public Entity held() { return entityData.get(HELD) < 0 ? null : level().getEntity(entityData.get(HELD)); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, (byte) 0);
        entityData.define(SLOT, (byte) 0);
        entityData.define(CASTER, -1);
        entityData.define(HELD, -1);
        entityData.define(LOOSE, false);
    }

    private void toHand(LivingEntity caster) {
        Vec3 hand = rest(caster, 1);
        setPos(hand.x, hand.y - getBbHeight() / 2, hand.z);
    }

    /** Ou il attend avant de partir : la main, ou en eventail au-dessus des epaules pour un croc. */
    private Vec3 rest(LivingEntity caster, float partialTick) {
        if (kind() != Kind.ICE_FANG) return NamedMageEntity.hand(caster, partialTick);
        float yaw = Mth.lerp(partialTick, caster.yBodyRotO, caster.yBodyRot) * Mth.DEG_TO_RAD;
        double side = slot() == 0 ? 0 : slot() == 1 ? 1.15 : -1.15;
        return caster.getPosition(partialTick).add(-Mth.cos(yaw) * side, slot() == 0 ? 2.95 : 2.4, -Mth.sin(yaw) * side);
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity caster = caster();
        if (winding()) {
            // L'eclat de Valtos attend dans sa porte, pas dans sa main.
            if (caster != null && kind() != Kind.SPACE_SHARD) toHand(caster);
            if (!(level() instanceof ServerLevel level)) return;
            if (caster == null || !caster.isAlive() || target == null || !target.isAlive()) discard();
            else if (tickCount >= windup()) loose(level);
            return;
        }
        if (held > 0) {
            Entity caught = held();
            if (caught != null) setPos(caught.getX(), caught.getY(.55), caught.getZ());
            if (++held > kind().hold || caster == null || !caster.isAlive()) discard();
            return;
        }
        Vec3 motion = getDeltaMovement();
        if (!level().isClientSide && kind().steer > 0 && target != null && target.isAlive() && motion.lengthSqr() > 1e-4
                && (kind() != Kind.WRAITH || flown < kind().flight / 2)) {
            Vec3 aim = kind() == Kind.GEL ? target.position().add(0, .3, 0) : target.getBoundingBox().getCenter();
            Vec3 wanted = aim.subtract(position().add(0, getBbHeight() / 2, 0)).normalize();
            motion = motion.normalize().lerp(wanted, kind().steer).normalize().scale(kind().speed);
            setDeltaMovement(motion);
            hasImpulse = true;
        }
        if (!level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this, hit)) {
                setPos(hit.getLocation());
                onHit(hit);
                return;
            }
            if (motion.lengthSqr() > 1e-4 && ++flown > kind().flight) {
                discard();
                return;
            }
        }
        setPos(position().add(motion));
    }

    private void loose(ServerLevel level) {
        Vec3 from = position().add(0, getBbHeight() / 2, 0);
        Vec3 aim = kind() == Kind.GEL ? target.position().add(0, .3, 0) : target.getBoundingBox().getCenter();
        Vec3 heading = aim.subtract(from).normalize();
        setDeltaMovement(heading.scale(kind().speed));
        entityData.set(LOOSE, true);
        hasImpulse = true;
        switch (kind()) {
            case SMOKE -> sound(SoundEvents.PHANTOM_FLAP, .8f, .6f);
            case WRAITH -> sound(SoundEvents.SOUL_ESCAPE, 1.4f, .5f);
            case GEL -> sound(SoundEvents.SLIME_JUMP, 1, .7f);
            case SPARK -> sound(SoundEvents.LIGHTNING_BOLT_IMPACT, .5f, 2f);
            case CURSE_BULLET -> sound(SoundEvents.FIREWORK_ROCKET_BLAST, .9f, .5f);
            case SPACE_SHARD -> sound(SoundEvents.SHULKER_SHOOT, 1, .8f);
            case ASH -> sound(SoundEvents.BLAZE_SHOOT, .6f, .6f);
            default -> sound(SoundEvents.TRIDENT_THROW, .8f, kind() == Kind.CHAIN ? .8f : 1.35f);
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity living && living != getOwner()
                && (!(getOwner() instanceof RpgNpcEntity npc) || npc.mayFight(living));
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!(hit.getEntity() instanceof LivingEntity living)
                || !living.hurt(damageSources().indirectMagic(this, getOwner()), damage)) return;
        switch (kind()) {
            case CHAIN -> {
                entityData.set(HELD, living.getId());
                if (getOwner() instanceof RpgNpcEntity npc) ChainSpells.grab(npc, living);
            }
            case ICE_FANG -> IceSpells.chill(living);
            case SMOKE -> {
                entityData.set(HELD, living.getId());
                if (getOwner() instanceof RpgNpcEntity npc) SmokeSpells.bind(npc, living);
            }
            case WRAITH -> { if (getOwner() instanceof RpgNpcEntity npc) WraithSpells.chill(npc, living); }
            case GEL -> { if (getOwner() instanceof RpgNpcEntity npc) GelSpells.stick(npc, living); }
            case ASH -> { if (getOwner() instanceof RpgNpcEntity npc) AshSpells.curse(npc, living); }
            case SPARK -> { if (getOwner() instanceof RpgNpcEntity npc) CorpseSpells.shock(npc, living); }
            case CURSE_BULLET -> { if (getOwner() instanceof RpgNpcEntity npc) CorpseSpells.curse(npc, living); }
            case SPACE_SHARD -> {}
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 at = hit.getLocation();
        switch (kind()) {
            case CHAIN -> {
                level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, .15, .15, .15, .3);
                sound(SoundEvents.CHAIN_HIT, 1.2f, .75f);
                setDeltaMovement(Vec3.ZERO);
                held = 1;
            }
            case ICE_FANG -> {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), at.x, at.y, at.z, 16, .15, .15, .15, .12);
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 8, .2, .2, .2, .05);
                sound(SoundEvents.GLASS_BREAK, .8f, 1.2f);
                discard();
            }
            case SMOKE -> {
                level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 14, .25, .35, .25, .03);
                sound(SoundEvents.FIRE_EXTINGUISH, .7f, .5f);
                setDeltaMovement(Vec3.ZERO);
                if (held() == null) discard();
                held = 1;
            }
            case WRAITH -> {
                level.sendParticles(ParticleTypes.SOUL, at.x, at.y, at.z, 12, .25, .3, .25, .04);
                sound(SoundEvents.SOUL_ESCAPE, 1.2f, .5f);
                discard();
            }
            case SPACE_SHARD -> {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 18, .2, .2, .2, .08);
                sound(SoundEvents.AMETHYST_BLOCK_HIT, 1, 1.4f);
                discard();
            }
            case GEL -> {
                level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 16, .3, .2, .3, .05);
                sound(SoundEvents.SLIME_SQUISH, 1.2f, .6f);
                discard();
            }
            case ASH -> {
                level.sendParticles(ParticleTypes.ASH, at.x, at.y, at.z, 40, .35, .35, .35, .02);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 6, .2, .2, .2, .02);
                sound(SoundEvents.SOUL_SAND_BREAK, 1.2f, .5f);
                discard();
            }
            case SPARK -> {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 16, .2, .2, .2, .2);
                sound(SoundEvents.LIGHTNING_BOLT_IMPACT, .5f, 1.9f);
                discard();
            }
            case CURSE_BULLET -> {
                level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 10, .15, .15, .15, .05);
                sound(SoundEvents.WITHER_HURT, .4f, 1.6f);
                discard();
            }
        }
    }
}
