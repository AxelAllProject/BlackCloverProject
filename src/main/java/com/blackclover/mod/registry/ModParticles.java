package com.blackclover.mod.registry;

import com.blackclover.mod.BlackClover;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, BlackClover.MODID);

    /** Eclat dore immobile : les particules « arretees dans le temps ». */
    public static final RegistryObject<SimpleParticleType> TIME_SPARK = PARTICLES.register("time_spark", () -> new SimpleParticleType(true));
    /** Eclat dore qui file (acceleration, renvoi). */
    public static final RegistryObject<SimpleParticleType> TIME_STREAK = PARTICLES.register("time_streak", () -> new SimpleParticleType(true));
    /** Poussiere grise (vieillissement accelere). */
    public static final RegistryObject<SimpleParticleType> AGE_DUST = PARTICLES.register("age_dust", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> CHRONO_STREAK = PARTICLES.register("chrono_streak", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> CHRONO_FRAGMENT = PARTICLES.register("chrono_fragment", () -> new SimpleParticleType(false));

    /** Eclat d'espace noir borde de violet. */
    public static final RegistryObject<SimpleParticleType> DARK_SHARD = PARTICLES.register("dark_shard", () -> new SimpleParticleType(false));
    /** Voile de fumee noire. */
    public static final RegistryObject<SimpleParticleType> DARK_WISP = PARTICLES.register("dark_wisp", () -> new SimpleParticleType(false));
    /** Filament violet qui file ou se fait aspirer. */
    public static final RegistryObject<SimpleParticleType> DARK_STREAK = PARTICLES.register("dark_streak", () -> new SimpleParticleType(false));

    private ModParticles() {}

    public static void register(IEventBus bus) { PARTICLES.register(bus); }
}
