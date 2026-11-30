package com.blackclover.mod.magic.light;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/** Fired on the server when Divine Punishment releases, before block or entity collision. */
@Cancelable
public final class LightBeamEvent extends Event {
    private final LivingEntity caster;
    private LivingEntity source;
    private Vec3 origin;
    private Vec3 direction;

    LightBeamEvent(LivingEntity caster, Vec3 origin, Vec3 direction) {
        this.caster = caster;
        this.source = caster;
        this.origin = origin;
        this.direction = direction;
    }

    public LivingEntity caster() { return caster; }
    public LivingEntity source() { return source; }
    public Vec3 origin() { return origin; }
    public Vec3 direction() { return direction; }

    /** Redirect the upcoming beam and attribute its damage to the new source. */
    public void reflect(LivingEntity reflector, Vec3 position, Vec3 heading) {
        double length = heading.lengthSqr();
        if (!reflector.isAlive() || reflector.level() != caster.level() || length < 1e-6
                || !Double.isFinite(length) || !Double.isFinite(position.lengthSqr())) return;
        source = reflector;
        origin = position;
        direction = heading.scale(1 / Math.sqrt(length));
    }
}
