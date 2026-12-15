package com.blackclover.mod.entity;

import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.named.ChainSpells;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.magic.named.CrystalSpells;
import com.blackclover.mod.magic.named.IceSpells;
import com.blackclover.mod.magic.named.SmokeSpells;
import com.blackclover.mod.magic.named.AshSpells;
import com.blackclover.mod.magic.named.GelSpells;
import com.blackclover.mod.magic.named.WraithSpells;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Sort pose des PNJ nommes : une forme s'annonce au sol, puis agit. Le serveur decide qui est touche ; le client dessine
 * l'annonce et l'effet a partir de l'age de l'entite ({@code NamedFx}, {@code NamedSpellRenderer}). Aucun bloc n'est casse.
 */
public final class NamedFieldEntity extends Entity {
    /** Annonce avant l'effet, duree visible ensuite (ticks), rayon et hauteur atteinte (blocs). */
    public enum Kind {
        /** Chaines qui jaillissent du sol sous la cible. */
        CHAIN_SNARE(20, 28, 2.4f, 2.6f),
        /** Chaine qui rase le sol devant Revchi : un saut passe au-dessus. */
        CHAIN_SWEEP(10, 8, 4.3f, .9f),
        /** Grande zone de Heath, longuement annoncee, d'ou la glace jaillit. */
        ICE_BURIAL(28, 36, 3.7f, 2.8f),
        /** Rempart qui suit Heath sans tourner avec lui ; il tombe avec sa protection. */
        ICE_SHIELD(4, 70, 1.5f, 0),
        /** Nuage de Lotus : il s'amasse, puis cache la vue a qui reste dedans. */
        SMOKE_CLOUD(22, 130, 4.4f, 3.4f),
        /** Bouffee ou Lotus disparait et reparait. */
        SMOKE_PUFF(1, 26, 1.6f, 0),
        /** Pics de Mars, en ligne devant lui : un pas de cote suffit. */
        CRYSTAL_SPIKES(16, 26, 9.5f, 2.2f, 1.1f),
        /** Lame geante de Mars, abattue droit devant. */
        CRYSTAL_HARPE(21, 12, 5.2f, 3.2f, 1.5f),
        /** Mars se soigne : tout coup recu entre-temps l'interrompt. */
        PHOENIX_FLAME(30, 14, 1.3f, 0),
        /** Mains de cadavres de Rades, qui sortent du sol sous la cible. */
        DEAD_HANDS(22, 26, 2.3f, 2.4f),
        /** Cinq portes de Valtos en cercle autour de la cible : elles tirent toutes vers le centre. */
        SPACE_BARRAGE(20, 10, 2.4f, 2.6f),
        /** Porte que Valtos passe pour reparaitre plus loin. */
        SPACE_GATE(1, 18, 1.2f, 0),
        /** Flaque de gelee de Sally : elle prend les pieds, puis reste gluante. */
        GEL_POOL(18, 50, 2.6f, 1.2f),
        /** Coque de gelee qui suit Sally tant qu'elle tient. */
        GEL_SHELL(4, 100, 1.1f, 0),
        /** Pluie de cendres de Catherine. */
        ASH_FALL(24, 20, 3.2f, 3f),
        /** Vol de jeunesse : un lien de cendre entre Catherine et sa proie ; un coup recu le rompt. */
        YOUTH_DRAIN(32, 10, AshSpells.REACH, 0),
        /** Bouclier de Carl autour de Rades. */
        CORPSE_BARRIER(4, 90, 1.3f, 0);

        private final int delay, after;
        private final float radius, height, half;

        Kind(int delay, int after, float radius, float height) { this(delay, after, radius, height, 0); }

        /** {@code half} : demi-largeur d'une zone droite, longue de {@code radius} ; 0 pour un cercle. */
        Kind(int delay, int after, float radius, float height, float half) {
            this.half = half;
            this.delay = delay;
            this.after = after;
            this.radius = radius;
            this.height = height;
        }

        public int delay() { return delay; }
        /** Protection qui suit le lanceur et tombe avec elle ; null pour un sort pose. */
        public NamedMageEntity.Ward shell() {
            return switch (this) {
                case ICE_SHIELD -> NamedMageEntity.Ward.ICE;
                case GEL_SHELL -> NamedMageEntity.Ward.GEL;
                case CORPSE_BARRIER -> NamedMageEntity.Ward.BARRIER;
                default -> null;
            };
        }
        /** Un coup recu par le lanceur pendant l'annonce l'interrompt. */
        public boolean fragile() { return this == PHOENIX_FLAME || this == YOUTH_DRAIN; }
        public int after() { return after; }
        public float radius() { return radius; }
        public float half() { return half; }
    }

    /** Demi-angle du balayage, en degres : il laisse le dos de Revchi decouvert. */
    public static final float SWEEP_ANGLE = 105;

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(NamedFieldEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(NamedFieldEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(NamedFieldEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> FACING = SynchedEntityData.defineId(NamedFieldEntity.class, EntityDataSerializers.FLOAT);

    private float damage, startHealth;

    public NamedFieldEntity(EntityType<? extends NamedFieldEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    private static NamedFieldEntity create(RpgNpcEntity caster, Kind kind, Vec3 at, float damage) {
        NamedFieldEntity field = new NamedFieldEntity(ModEntities.NAMED_FIELD.get(), caster.level());
        field.damage = damage;
        field.startHealth = caster.getHealth();
        field.entityData.set(KIND, (byte) kind.ordinal());
        field.entityData.set(CASTER, caster.getId());
        field.entityData.set(FACING, caster.getYRot());
        field.setPos(at);
        caster.level().addFreshEntity(field);
        return field;
    }

    /** Sous la cible. Faux si elle est trop haut au-dessus du sol. */
    public static boolean under(RpgNpcEntity caster, LivingEntity target, Kind kind, float damage) {
        Vec3 ground = ground(target);
        if (ground == null) return false;
        create(caster, kind, ground, damage);
        SpellUtil.sound((ServerLevel) caster.level(), ground, switch (kind) {
            case CHAIN_SNARE -> SoundEvents.CHAIN_STEP;
            case SMOKE_CLOUD -> SoundEvents.FIRE_EXTINGUISH;
            case DEAD_HANDS -> SoundEvents.SCULK_SHRIEKER_SHRIEK;
            case SPACE_BARRAGE -> SoundEvents.PORTAL_TRIGGER;
            case GEL_POOL -> SoundEvents.SLIME_BLOCK_PLACE;
            case ASH_FALL -> SoundEvents.SOUL_SAND_PLACE;
            default -> SoundEvents.POWDER_SNOW_STEP;
        }, kind == Kind.SPACE_BARRAGE ? .35f : 1.2f, .55f);
        return true;
    }

    /** Vol de jeunesse : le lien part de Catherine vers sa proie, qui reste accrochee jusqu'au bout ou jusqu'a la rupture. */
    public static boolean drain(RpgNpcEntity caster, LivingEntity target) {
        NamedFieldEntity field = create(caster, Kind.YOUTH_DRAIN, caster.position(), 0);
        field.entityData.set(HELD, target.getId());
        SpellUtil.sound((ServerLevel) caster.level(), caster.position(), SoundEvents.SOUL_ESCAPE, 1.4f, .4f);
        return true;
    }

    /** Droit devant le lanceur, dans la direction ou se trouve la cible a cet instant. */
    public static boolean toward(RpgNpcEntity caster, LivingEntity target, Kind kind, float damage) {
        Vec3 to = target.position().subtract(caster.position());
        if (to.horizontalDistanceSqr() > 1e-4) {
            caster.setYRot((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90);
            caster.yBodyRot = caster.yHeadRot = caster.getYRot();
        }
        create(caster, kind, caster.position(), damage);
        SpellUtil.sound((ServerLevel) caster.level(), caster.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, kind == Kind.CRYSTAL_HARPE ? .55f : .8f);
        return true;
    }

    /** Autour du lanceur, tourne vers son adversaire. */
    public static boolean around(RpgNpcEntity caster, Kind kind, float damage) {
        create(caster, kind, caster.position(), damage);
        SpellUtil.sound((ServerLevel) caster.level(), caster.position(), switch (kind) {
            case ICE_SHIELD -> SoundEvents.GLASS_PLACE;
            case SMOKE_PUFF -> SoundEvents.FIRE_EXTINGUISH;
            case PHOENIX_FLAME -> SoundEvents.BLAZE_BURN;
            case SPACE_GATE -> SoundEvents.ENDERMAN_TELEPORT;
            case GEL_SHELL -> SoundEvents.SLIME_BLOCK_PLACE;
            case CORPSE_BARRIER -> SoundEvents.SOUL_ESCAPE;
            default -> SoundEvents.CHAIN_STEP;
        }, 1.1f, .9f);
        return true;
    }

    private static Vec3 ground(LivingEntity target) {
        Vec3 from = target.position().add(0, .4, 0);
        BlockHitResult hit = target.level().clip(new ClipContext(from, from.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    public Kind kind() { return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)]; }
    public LivingEntity caster() { return level().getEntity(entityData.get(CASTER)) instanceof LivingEntity living ? living : null; }
    public float facing() { return entityData.get(FACING); }
    /** Cible prise dans les chaines, ou null. */
    public Entity held() { return entityData.get(HELD) < 0 ? null : level().getEntity(entityData.get(HELD)); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, (byte) 0);
        entityData.define(CASTER, -1);
        entityData.define(HELD, -1);
        entityData.define(FACING, 0f);
    }

    @Override
    public void tick() {
        super.tick();
        Kind kind = kind();
        if ((kind.shell() != null || kind == Kind.YOUTH_DRAIN) && caster() != null) setPos(caster().position());
        if (!(level() instanceof ServerLevel level)) return;
        if (kind.shell() != null && !(caster() instanceof NamedMageEntity mage && mage.isAlive() && mage.ward() == kind.shell())) {
            shatter(level);
            return;
        }
        if (kind.fragile() && tickCount <= kind.delay && caster() != null) {
            if (caster().getHealth() < startHealth - .01f) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.2, getZ(), 16, .35, .5, .35, .02);
                SpellUtil.sound(level, position(), SoundEvents.FIRE_EXTINGUISH, 1, 1.1f);
                discard();
                return;
            }
            startHealth = caster().getHealth();
        }
        // Un lanceur tombe pendant l'annonce laisse le sort s'eteindre sans frapper.
        if (tickCount <= kind.delay && !(caster() instanceof RpgNpcEntity caster && caster.isAlive())) discard();
        else if (tickCount == kind.delay) strike(level, (RpgNpcEntity) caster());
        else if (tickCount > kind.delay + kind.after) discard();
        // Le nuage ne frappe qu'en se refermant ; ensuite il gene la vue, jusqu'a ce qu'il se disperse.
        else if (kind == Kind.SMOKE_CLOUD && tickCount > kind.delay && tickCount % 10 == 0 && tickCount < kind.delay + kind.after - 15 && caster() instanceof RpgNpcEntity caster) {
            for (LivingEntity target : reached(caster)) SmokeSpells.blur(target);
        }
        // La flaque reste gluante : on ralentit tant qu'on la traverse.
        else if (kind == Kind.GEL_POOL && tickCount > kind.delay && tickCount % 5 == 0 && caster() instanceof RpgNpcEntity caster) {
            for (LivingEntity target : reached(caster)) GelSpells.wade(target);
        }
    }

    private void strike(ServerLevel level, RpgNpcEntity caster) {
        switch (kind()) {
            case CHAIN_SNARE -> {
                for (LivingEntity target : reached(caster)) {
                    if (!hurt(caster, target)) continue;
                    ChainSpells.snare(caster, target);
                    entityData.set(HELD, target.getId());
                }
                effects(level, SoundEvents.CHAIN_BREAK, .6f);
            }
            case CHAIN_SWEEP -> {
                for (LivingEntity target : reached(caster)) if (hurt(caster, target)) ChainSpells.sweep(caster, target);
                effects(level, SoundEvents.PLAYER_ATTACK_SWEEP, .6f);
            }
            case ICE_BURIAL -> {
                for (LivingEntity target : reached(caster)) {
                    if (!hurt(caster, target)) continue;
                    IceSpells.bury(caster, target);
                    entityData.set(HELD, target.getId());
                }
                effects(level, SoundEvents.GLASS_BREAK, .55f);
                level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + .8, getZ(), 70, kind().radius * .5, .7, kind().radius * .5, .06);
            }
            case SMOKE_CLOUD -> {
                for (LivingEntity target : reached(caster)) if (hurt(caster, target)) SmokeSpells.blur(target);
                SpellUtil.sound(level, position(), SoundEvents.FIRE_EXTINGUISH, 1.2f, .45f);
            }
            case CRYSTAL_SPIKES, CRYSTAL_HARPE -> {
                for (LivingEntity target : reached(caster)) if (hurt(caster, target)) target.push(0, .22, 0);
                effects(level, SoundEvents.AMETHYST_BLOCK_BREAK, kind() == Kind.CRYSTAL_HARPE ? .5f : .75f);
            }
            case PHOENIX_FLAME -> CrystalSpells.heal(caster);
            case DEAD_HANDS -> {
                for (LivingEntity target : reached(caster)) {
                    if (!hurt(caster, target)) continue;
                    WraithSpells.grip(caster, target);
                    entityData.set(HELD, target.getId());
                }
                effects(level, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, .6f);
                level.sendParticles(ParticleTypes.SOUL, getX(), getY() + .4, getZ(), 30, kind().radius * .4, .3, kind().radius * .4, .03);
            }
            case SPACE_BARRAGE -> {
                for (LivingEntity target : reached(caster)) if (hurt(caster, target)) target.push(0, .18, 0);
                effects(level, SoundEvents.SHULKER_SHOOT, .6f);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.2, getZ(), 50, kind().radius * .5, .6, kind().radius * .5, .1);
            }
            case GEL_POOL -> {
                for (LivingEntity target : reached(caster)) if (hurt(caster, target)) GelSpells.trap(caster, target);
                effects(level, SoundEvents.SLIME_BLOCK_BREAK, .5f);
                level.sendParticles(ParticleTypes.ITEM_SLIME, getX(), getY() + .3, getZ(), 40, kind().radius * .45, .15, kind().radius * .45, .05);
            }
            case ASH_FALL -> {
                for (LivingEntity target : reached(caster)) if (hurt(caster, target)) AshSpells.blind(target);
                effects(level, SoundEvents.SOUL_SAND_BREAK, .45f);
                level.sendParticles(ParticleTypes.ASH, getX(), getY() + 2.5, getZ(), 220, kind().radius * .5, 1.2, kind().radius * .5, .02);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + .5, getZ(), 24, kind().radius * .4, .3, kind().radius * .4, .02);
            }
            case YOUTH_DRAIN -> {
                // La proie doit encore etre au bout du lien, et en vue.
                if (held() instanceof LivingEntity prey && prey.isAlive() && prey.distanceTo(caster) <= kind().radius + 1 && caster.hasLineOfSight(prey)) {
                    AshSpells.drain(caster, prey);
                    SpellUtil.sound(level, prey.position(), SoundEvents.SOUL_ESCAPE, 1.4f, 1.4f);
                    level.sendParticles(ParticleTypes.SOUL, caster.getX(), caster.getY() + 1, caster.getZ(), 20, .4, .6, .4, .04);
                } else entityData.set(HELD, -1);
            }
            case ICE_SHIELD, SMOKE_PUFF, SPACE_GATE, GEL_SHELL, CORPSE_BARRIER -> {}
        }
    }

    /** Le rempart cede : ses eclats tombent du cote ou il etait leve. La coque et le bouclier, eux, crevent sur place. */
    private void shatter(ServerLevel level) {
        switch (kind()) {
            case ICE_SHIELD -> {
                float yaw = facing() * Mth.DEG_TO_RAD;
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                        getX() - Mth.sin(yaw) * 1.4, getY() + 1.1, getZ() + Mth.cos(yaw) * 1.4, 60, .7, .7, .7, .1);
                SpellUtil.sound(level, position(), SoundEvents.GLASS_BREAK, 1.2f, .7f);
            }
            case CORPSE_BARRIER -> {
                level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1.1, getZ(), 30, .6, .7, .6, .05);
                SpellUtil.sound(level, position(), SoundEvents.SOUL_ESCAPE, 1.2f, 1.2f);
            }
            default -> {}
        }
        discard();
    }

    private boolean hurt(RpgNpcEntity caster, LivingEntity target) {
        return target.hurt(damageSources().indirectMagic(this, caster), damage);
    }

    /** Adversaires du lanceur dans la forme, pieds compris entre le sol et sa hauteur. */
    private List<LivingEntity> reached(RpgNpcEntity caster) {
        Kind kind = kind();
        float radius = kind.radius;
        AABB area = new AABB(getX() - radius, getY() - 1, getZ() - radius, getX() + radius, getY() + kind.height, getZ() + radius);
        return level().getEntitiesOfClass(LivingEntity.class, area, target -> {
            if (!caster.mayFight(target)) return false;
            Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
            double reach = radius + target.getBbWidth() / 2;
            if (kind.half > 0) {
                float yaw = facing() * Mth.DEG_TO_RAD;
                double along = -Mth.sin(yaw) * to.x + Mth.cos(yaw) * to.z, aside = Math.abs(Mth.cos(yaw) * to.x + Mth.sin(yaw) * to.z);
                return along > -.2 && along <= reach && aside <= kind.half + target.getBbWidth() / 2;
            }
            if (to.lengthSqr() > reach * reach || kind != Kind.CHAIN_SWEEP) return to.lengthSqr() <= reach * reach;
            float bearing = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            return to.lengthSqr() < 1 || Math.abs(Mth.wrapDegrees(bearing - facing())) <= SWEEP_ANGLE;
        });
    }

    private void effects(ServerLevel level, SoundEvent sound, float pitch) {
        SpellUtil.sound(level, position(), sound, 1.1f, pitch);
        float yaw = facing() * Mth.DEG_TO_RAD, ahead = kind().half > 0 ? kind().radius / 2 : 0;
        level.sendParticles(ParticleTypes.CRIT, getX() - Mth.sin(yaw) * ahead, getY() + .4, getZ() + Mth.cos(yaw) * ahead, 14, kind().radius * .3, .2, kind().radius * .3, .25);
        SpellUtil.screenFx(level, position(), 8, .4f, 4, 0, 0, switch (kind()) {
            case ICE_BURIAL -> 0xA8DCFF;
            case DEAD_HANDS -> 0x8FE0B4;
            case SPACE_BARRAGE -> 0x9C7CE8;
            case GEL_POOL -> 0x7FD86A;
            case ASH_FALL -> 0xA89A92;
            default -> 0x8FA3B8;
        });
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
