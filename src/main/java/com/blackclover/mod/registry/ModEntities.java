package com.blackclover.mod.registry;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.FloatingGrimoireEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.TimeEffectEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, BlackClover.MODID);

    /** Effet visuel d'un sort de temps (cadran, sphere de Chrono Stasis, dome...). */
    public static final RegistryObject<EntityType<TimeEffectEntity>> TIME_EFFECT = ENTITIES.register("time_effect",
            () -> EntityType.Builder.<TimeEffectEntity>of(TimeEffectEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(16).updateInterval(1).noSave().fireImmune()
                    .build(BlackClover.MODID + ":time_effect"));

    /** Grimoire qui flotte a cote de son porteur (modele Blockbench). */
    public static final RegistryObject<EntityType<FloatingGrimoireEntity>> FLOATING_GRIMOIRE = ENTITIES.register("floating_grimoire",
            () -> EntityType.Builder.<FloatingGrimoireEntity>of(FloatingGrimoireEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f).clientTrackingRange(8).updateInterval(1).noSave().fireImmune()
                    .build(BlackClover.MODID + ":floating_grimoire"));

    /** Boss Julius Novachrono (modele et animations Blockbench). */
    public static final RegistryObject<EntityType<JuliusBossEntity>> JULIUS = ENTITIES.register("julius_novachrono",
            () -> EntityType.Builder.<JuliusBossEntity>of(JuliusBossEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 2.0f).clientTrackingRange(10).fireImmune()
                    .build(BlackClover.MODID + ":julius_novachrono"));

    private ModEntities() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener(ModEntities::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(JULIUS.get(), JuliusBossEntity.createAttributes().build());
    }
}
