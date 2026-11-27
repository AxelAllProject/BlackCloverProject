package com.blackclover.mod.registry;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.time.AgingEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, BlackClover.MODID);

    /** Vieillissement accelere : le temps de la cible defile, elle s'affaiblit et se desseche. */
    public static final RegistryObject<MobEffect> AGING = EFFECTS.register("aging",
            () -> new AgingEffect(MobEffectCategory.HARMFUL, 0x8A7F6A));

    private ModEffects() {}

    public static void register(IEventBus bus) { EFFECTS.register(bus); }
}
