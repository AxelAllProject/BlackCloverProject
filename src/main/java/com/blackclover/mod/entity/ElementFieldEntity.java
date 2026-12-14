package com.blackclover.mod.entity;

import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.element.Element;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Zone des mages sans nom : un anneau au sol l'annonce, puis l'element frappe une fois tout ce qui s'y trouve encore.
 * Le serveur decide de la frappe ; le client dessine l'annonce et l'eruption a partir de l'age de l'entite.
 */
public class ElementFieldEntity extends Entity {
    private static final EntityDataAccessor<Byte> ELEMENT = SynchedEntityData.defineId(ElementFieldEntity.class, EntityDataSerializers.BYTE);
    public static final float RADIUS = 2.3f;
    /** Hauteur atteinte au-dessus du sol : un saut ne suffit pas a l'eviter. */
    private static final double HEIGHT = 3;
    /** Ticks pendant lesquels l'eruption reste visible apres la frappe. */
    public static final int AFTERGLOW = 18;

    private UUID owner;
    private float damage;

    public ElementFieldEntity(EntityType<? extends ElementFieldEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Ouvre la zone sous la cible. Faux si elle est trop haut au-dessus du sol. */
    public static boolean open(RpgNpcEntity caster, LivingEntity target, Element element, float damage) {
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 from = target.position().add(0, .4, 0);
        BlockHitResult ground = level.clip(new ClipContext(from, from.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        if (ground.getType() == HitResult.Type.MISS) return false;
        ElementFieldEntity field = new ElementFieldEntity(ModEntities.ELEMENT_FIELD.get(), level);
        field.owner = caster.getUUID();
        field.damage = damage;
        field.entityData.set(ELEMENT, (byte) element.ordinal());
        field.setPos(ground.getLocation());
        level.addFreshEntity(field);
        SpellUtil.sound(level, field.position(), element.castSound(), .6f, .7f);
        return true;
    }

    public Element element() { return Element.values()[Math.floorMod(entityData.get(ELEMENT), Element.values().length)]; }

    @Override
    protected void defineSynchedData() { entityData.define(ELEMENT, (byte) 0); }

    @Override
    public void tick() {
        super.tick();
        int delay = element().fieldDelay();
        if (level() instanceof ServerLevel level) {
            if (tickCount == delay) strike(level);
            if (tickCount > delay + AFTERGLOW) discard();
        } else if (tickCount == delay) erupt();
        else if (tickCount < delay && tickCount % 2 == 0) {
            double angle = random.nextDouble() * Math.PI * 2, radius = RADIUS * Math.sqrt(random.nextDouble());
            level().addParticle(element().trail(), getX() + Math.cos(angle) * radius, getY() + .08, getZ() + Math.sin(angle) * radius, 0, .03, 0);
        }
    }

    private void strike(ServerLevel level) {
        // Un lanceur tombe ou parti pendant l'annonce laisse la zone s'eteindre sans frapper.
        if (!(level.getEntity(owner) instanceof RpgNpcEntity caster) || !caster.isAlive()) {
            discard();
            return;
        }
        AABB area = new AABB(getX() - RADIUS, getY() - 1, getZ() - RADIUS, getX() + RADIUS, getY() + HEIGHT, getZ() + RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, caster::mayFight)) {
            double reach = RADIUS + target.getBbWidth() / 2;
            if (target.position().subtract(position()).horizontalDistanceSqr() > reach * reach) continue;
            if (target.hurt(damageSources().indirectMagic(this, caster), damage)) element().mark(caster, target, position(), true);
        }
        SpellUtil.sound(level, position(), element().hitSound(), element() == Element.LIGHTNING ? .45f : .9f, .85f);
        SpellUtil.screenFx(level, position(), 9, .5f, 5, 0, 0, element().color());
    }

    /** Gerbe de l'eruption, cote client : les volumes sont dans {@code ElementFx} et {@code ElementRenderer}. */
    private void erupt() {
        Element element = element();
        boolean heavy = element == Element.EARTH || element == Element.WATER;
        for (int i = 0; i < 46; i++) {
            double angle = random.nextDouble() * Math.PI * 2, radius = RADIUS * Math.sqrt(random.nextDouble());
            double rise = (heavy ? .25 : .12) + random.nextDouble() * (heavy ? .35 : .3);
            level().addParticle(element.trail(), getX() + Math.cos(angle) * radius, getY() + .15 + random.nextDouble() * .5,
                    getZ() + Math.sin(angle) * radius, Math.cos(angle) * .06, rise, Math.sin(angle) * .06);
        }
        var state = level().getBlockState(BlockPos.containing(getX(), getY() - .2, getZ()));
        if (state.isAir()) return;
        var dust = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state);
        for (int i = 0; i < 18; i++) {
            double angle = i * Math.PI / 9;
            level().addParticle(dust, getX() + Math.cos(angle) * RADIUS * .8, getY() + .1, getZ() + Math.sin(angle) * RADIUS * .8,
                    Math.cos(angle) * .15, .2, Math.sin(angle) * .15);
        }
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
