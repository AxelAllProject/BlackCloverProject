package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.particle.DarkParticle;
import com.blackclover.mod.registry.ModParticles;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Enregistrements client de la magie des tenebres. Nom unique : voir l'avertissement de {@link TimeClientEvents}. */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DarkClientEvents {
    private DarkClientEvents() {}

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.DARK_SHARD.get(), s -> new DarkParticle.Provider(s, DarkParticle.Style.SHARD));
        event.registerSpriteSet(ModParticles.DARK_WISP.get(), s -> new DarkParticle.Provider(s, DarkParticle.Style.WISP));
        event.registerSpriteSet(ModParticles.DARK_STREAK.get(), s -> new DarkParticle.Provider(s, DarkParticle.Style.STREAK));
    }
}
