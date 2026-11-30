package com.blackclover.mod.anim;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.mobility.EpicFightMobilityAnimations;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.animation.AnimationManager.AnimationRegistryEvent;

/**
 * Point d'entrée unique de l'enregistrement des animations Epic Fight du mod.
 *
 * <p>Epic Fight n'accepte qu'un seul {@code AnimationBuilder} par espace de noms : un second appel à
 * {@code newBuilder("blackclover", ...)} lève {@code IllegalArgumentException} et fait échouer la
 * phase {@code common_setup}. Les bibliothèques d'animations ne s'abonnent donc pas à l'événement ;
 * elles reçoivent ici le builder commun, dans un ordre fixe pour que les identifiants attribués par
 * {@code nextAccessor} restent les mêmes sur le serveur et sur le client.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EpicFightAnimationRegistry {
    private EpicFightAnimationRegistry() {}

    @SubscribeEvent
    public static void register(AnimationRegistryEvent event) {
        event.newBuilder(BlackClover.MODID, builder -> {
            PhysicalAnimationLibrary.register(builder);
            EpicFightMobilityAnimations.register(builder);
        });
    }
}
