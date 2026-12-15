package com.blackclover.mod.registry;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.DarkEffectEntity;
import com.blackclover.mod.entity.ElementBoltEntity;
import com.blackclover.mod.entity.ElementFieldEntity;
import com.blackclover.mod.entity.FloatingGrimoireEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.LuciferoEntity;
import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.UndeadEntity;
import com.blackclover.mod.entity.ShadowCloneEntity;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.NachtEntity;
import com.blackclover.mod.entity.PatryEntity;
import com.blackclover.mod.entity.YamiEntity;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

    /** Effet visuel d'un sort de lumiere (epee, fouet, rai, fleche...). */
    public static final RegistryObject<EntityType<LightEffectEntity>> LIGHT_EFFECT = ENTITIES.register("light_effect",
            () -> EntityType.Builder.<LightEffectEntity>of(LightEffectEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(16).updateInterval(1).noSave().fireImmune()
                    .build(BlackClover.MODID + ":light_effect"));

    /** Effet visuel d'un sort de tenebres (onde, fente, sphere, Lune, impact). */
    public static final RegistryObject<EntityType<DarkEffectEntity>> DARK_EFFECT = ENTITIES.register("dark_effect",
            () -> EntityType.Builder.<DarkEffectEntity>of(DarkEffectEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(16).updateInterval(1).noSave().fireImmune()
                    .build(BlackClover.MODID + ":dark_effect"));

    /** Projectile elementaire des mages sans nom. */
    public static final RegistryObject<EntityType<ElementBoltEntity>> ELEMENT_BOLT = ENTITIES.register("element_bolt",
            () -> EntityType.Builder.<ElementBoltEntity>of(ElementBoltEntity::new, MobCategory.MISC)
                    .sized(.45f, .45f).clientTrackingRange(6).updateInterval(5).noSave().fireImmune()
                    .build(BlackClover.MODID + ":element_bolt"));

    /** Zone elementaire annoncee au sol des mages sans nom. */
    public static final RegistryObject<EntityType<ElementFieldEntity>> ELEMENT_FIELD = ENTITIES.register("element_field",
            () -> EntityType.Builder.<ElementFieldEntity>of(ElementFieldEntity::new, MobCategory.MISC)
                    .sized(.5f, .5f).clientTrackingRange(6).updateInterval(20).noSave().fireImmune()
                    .build(BlackClover.MODID + ":element_field"));

    /** Projectile des PNJ nommes non jouables. */
    public static final RegistryObject<EntityType<NamedBoltEntity>> NAMED_BOLT = ENTITIES.register("named_bolt",
            () -> EntityType.Builder.<NamedBoltEntity>of(NamedBoltEntity::new, MobCategory.MISC)
                    .sized(.45f, .45f).clientTrackingRange(6).updateInterval(1).noSave().fireImmune()
                    .build(BlackClover.MODID + ":named_bolt"));

    /** Sort pose des PNJ nommes non jouables. */
    public static final RegistryObject<EntityType<NamedFieldEntity>> NAMED_FIELD = ENTITIES.register("named_field",
            () -> EntityType.Builder.<NamedFieldEntity>of(NamedFieldEntity::new, MobCategory.MISC)
                    .sized(.5f, .5f).clientTrackingRange(6).updateInterval(20).noSave().fireImmune()
                    .build(BlackClover.MODID + ":named_field"));

    /** Grimoire qui flotte a cote de son porteur (modele Blockbench). */
    public static final RegistryObject<EntityType<FloatingGrimoireEntity>> FLOATING_GRIMOIRE = ENTITIES.register("floating_grimoire",
            () -> EntityType.Builder.<FloatingGrimoireEntity>of(FloatingGrimoireEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f).clientTrackingRange(8).updateInterval(1).noSave().fireImmune()
                    .build(BlackClover.MODID + ":floating_grimoire"));

    /** PNJ Julius Novachrono (modele et animations Blockbench). */
    public static final RegistryObject<EntityType<JuliusBossEntity>> JULIUS = ENTITIES.register("julius_novachrono",
            () -> EntityType.Builder.<JuliusBossEntity>of(JuliusBossEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 2.0f).clientTrackingRange(10).fireImmune()
                    .build(BlackClover.MODID + ":julius_novachrono"));

    public static final RegistryObject<EntityType<RpgNpcEntity>> GUARD = npc(RpgNpcDefinition.GUARD);
    public static final RegistryObject<EntityType<RpgNpcEntity>> SCOUT = npc(RpgNpcDefinition.SCOUT);

    public static final RegistryObject<EntityType<RpgNpcEntity>> CAPTAIN = npc(RpgNpcDefinition.CAPTAIN);
    public static final RegistryObject<EntityType<RpgNpcEntity>> CLOVER_KNIGHT = npc(RpgNpcDefinition.CLOVER_KNIGHT);
    public static final RegistryObject<EntityType<RpgNpcEntity>> BANDIT = npc(RpgNpcDefinition.BANDIT);
    public static final RegistryObject<EntityType<RpgNpcEntity>> CLOVER_INTERMEDIATE = npc(RpgNpcDefinition.CLOVER_INTERMEDIATE);
    public static final RegistryObject<EntityType<RpgNpcEntity>> CLOVER_SENIOR = npc(RpgNpcDefinition.CLOVER_SENIOR);
    public static final RegistryObject<EntityType<RpgNpcEntity>> ICE_DISCIPLE = npc(RpgNpcDefinition.ICE_DISCIPLE);
    public static final RegistryObject<EntityType<RpgNpcEntity>> HOODED_MAGE = npc(RpgNpcDefinition.HOODED_MAGE);
    /** Licht est retire du jeu ({@link RpgNpcDefinition#retired}) : type garde pour les sauvegardes et les GameTests. */
    public static final RegistryObject<EntityType<RpgNpcEntity>> LICHT = npc(RpgNpcDefinition.LICHT);
    public static final RegistryObject<EntityType<PatryEntity>> PATRY = ENTITIES.register("patry",
            () -> EntityType.Builder.of(PatryEntity::new, MobCategory.CREATURE)
                    .sized(.6f, 1.95f).clientTrackingRange(10).build(BlackClover.MODID + ":patry"));
    /** Lucifero, Roi demon : rendu a 1,3 fois la taille humaine, hitbox de 2,6 blocs, suivi de loin. */
    public static final RegistryObject<EntityType<LuciferoEntity>> LUCIFERO = ENTITIES.register("lucifero",
            () -> EntityType.Builder.of(LuciferoEntity::new, MobCategory.MONSTER)
                    .sized(.8f, 2.6f).clientTrackingRange(16).fireImmune().build(BlackClover.MODID + ":lucifero"));

    /** Yami Sukehiro, capitaine du Taureau noir : modele GeckoLib de l'apparence de joueur. */
    public static final RegistryObject<EntityType<YamiEntity>> YAMI = ENTITIES.register("yami_sukehiro",
            () -> EntityType.Builder.of(YamiEntity::new, MobCategory.CREATURE)
                    .sized(.6f, 1.95f).clientTrackingRange(10).build(BlackClover.MODID + ":yami_sukehiro"));

    /** Premiers boss de l'histoire, jamais jouables (docs/gameplay/PREMIERS_BOSS.md). */
    public static final RegistryObject<EntityType<NamedMageEntity>> REVCHI = named(RpgNpcDefinition.REVCHI);
    public static final RegistryObject<EntityType<NamedMageEntity>> HEATH = named(RpgNpcDefinition.HEATH);
    public static final RegistryObject<EntityType<NamedMageEntity>> LOTUS = named(RpgNpcDefinition.LOTUS);
    public static final RegistryObject<EntityType<NamedMageEntity>> MARS = named(RpgNpcDefinition.MARS);
    /** Attaque de la capitale (docs/gameplay/ATTAQUE_CAPITALE.md) : trois mages de l'Oeil, puis Rades et ses morts. */
    public static final RegistryObject<EntityType<NamedMageEntity>> CATHERINE = named(RpgNpcDefinition.CATHERINE);
    public static final RegistryObject<EntityType<NamedMageEntity>> VALTOS = named(RpgNpcDefinition.VALTOS);
    public static final RegistryObject<EntityType<NamedMageEntity>> SALLY = named(RpgNpcDefinition.SALLY);
    public static final RegistryObject<EntityType<NamedMageEntity>> RADES = named(RpgNpcDefinition.RADES);
    public static final RegistryObject<EntityType<UndeadEntity>> UNDEAD = undead(RpgNpcDefinition.UNDEAD);
    public static final RegistryObject<EntityType<UndeadEntity>> RADES_CORPSE = undead(RpgNpcDefinition.RADES_CORPSE);

    private static RegistryObject<EntityType<UndeadEntity>> undead(RpgNpcDefinition definition) {
        return ENTITIES.register(definition.id(), () -> EntityType.Builder.<UndeadEntity>of(
                        (type, level) -> new UndeadEntity(type, level, definition), MobCategory.MONSTER)
                .sized(.6f, 1.8f).clientTrackingRange(8).build(BlackClover.MODID + ":" + definition.id()));
    }

    private static RegistryObject<EntityType<NamedMageEntity>> named(RpgNpcDefinition definition) {
        return ENTITIES.register(definition.id(), () -> EntityType.Builder.<NamedMageEntity>of(
                        (type, level) -> new NamedMageEntity(type, level, definition), MobCategory.CREATURE)
                .sized(.6f, 1.95f).clientTrackingRange(10).build(BlackClover.MODID + ":" + definition.id()));
    }

    /** Nacht Faust, vice-capitaine du Taureau noir : modele GeckoLib de l'apparence de joueur et de ses formes. */
    public static final RegistryObject<EntityType<NachtEntity>> NACHT = ENTITIES.register("nacht_faust",
            () -> EntityType.Builder.of(NachtEntity::new, MobCategory.CREATURE)
                    .sized(.6f, 1.9f).clientTrackingRange(10).build(BlackClover.MODID + ":nacht_faust"));
    /** Clone a tete de chien de son Union avec Canis : jamais sauvegarde. */
    public static final RegistryObject<EntityType<ShadowCloneEntity>> SHADOW_CLONE = ENTITIES.register("shadow_clone",
            () -> EntityType.Builder.<ShadowCloneEntity>of(ShadowCloneEntity::new, MobCategory.MISC)
                    .sized(.6f, 1.9f).clientTrackingRange(8).noSave().noSummon().fireImmune().build(BlackClover.MODID + ":shadow_clone"));

    private static RegistryObject<EntityType<RpgNpcEntity>> npc(RpgNpcDefinition definition) {
        return ENTITIES.register(definition.id(), () -> {
            var builder = EntityType.Builder.<RpgNpcEntity>of(
                    (type, level) -> new RpgNpcEntity(type, level, definition), MobCategory.CREATURE)
                    .sized(.6f, 1.8f).clientTrackingRange(10);
            if (definition.retired()) builder.noSummon();
            return builder.build(BlackClover.MODID + ":" + definition.id());
        });
    }

    private ModEntities() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener(ModEntities::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(JULIUS.get(), JuliusBossEntity.createAttributes().build());
        event.put(GUARD.get(), RpgNpcEntity.createAttributes().build());
        event.put(SCOUT.get(), RpgNpcEntity.createAttributes().build());
        event.put(CAPTAIN.get(), RpgNpcEntity.createAttributes().build());
        event.put(CLOVER_KNIGHT.get(), RpgNpcEntity.createAttributes().build());
        event.put(CLOVER_INTERMEDIATE.get(), RpgNpcEntity.createAttributes().build());
        event.put(CLOVER_SENIOR.get(), RpgNpcEntity.createAttributes().build());
        event.put(ICE_DISCIPLE.get(), RpgNpcEntity.createAttributes().add(Attributes.ARMOR, 2).build());
        event.put(HOODED_MAGE.get(), RpgNpcEntity.createAttributes().add(Attributes.ARMOR, 2).build());
        event.put(BANDIT.get(), RpgNpcEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 9).add(Attributes.ARMOR, 1).add(Attributes.ATTACK_DAMAGE, 2.6).build());
        event.put(REVCHI.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 44).add(Attributes.ARMOR, 2).build());
        event.put(HEATH.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 60).add(Attributes.ARMOR, 4).build());
        event.put(LOTUS.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 78).add(Attributes.ARMOR, 6).build());
        event.put(MARS.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 84).add(Attributes.ARMOR, 8).build());
        event.put(CATHERINE.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 80).add(Attributes.ARMOR, 5).build());
        event.put(VALTOS.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 84).add(Attributes.ARMOR, 6).build());
        event.put(SALLY.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 84).add(Attributes.ARMOR, 6).build());
        event.put(RADES.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 80).add(Attributes.ARMOR, 7)
                .add(Attributes.FOLLOW_RANGE, 40).build());
        event.put(UNDEAD.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 14).add(Attributes.ARMOR, 2)
                .add(Attributes.MOVEMENT_SPEED, .23).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 48).build());
        event.put(RADES_CORPSE.get(), RpgNpcEntity.createAttributes().add(Attributes.MAX_HEALTH, 22).add(Attributes.ARMOR, 3)
                .add(Attributes.MOVEMENT_SPEED, .25).add(Attributes.FOLLOW_RANGE, 40).build());
        event.put(LICHT.get(), RpgNpcEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 260).add(Attributes.ARMOR, 9).add(Attributes.ATTACK_DAMAGE, 7.5)
                .add(Attributes.MOVEMENT_SPEED, .33).add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.KNOCKBACK_RESISTANCE, .55).build());
        event.put(PATRY.get(), RpgNpcEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 271).add(Attributes.ARMOR, 8).add(Attributes.ATTACK_DAMAGE, 7.5)
                .add(Attributes.MOVEMENT_SPEED, .39).add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.KNOCKBACK_RESISTANCE, .47).build());
        event.put(LUCIFERO.get(), LuciferoEntity.createAttributes().build());
        event.put(YAMI.get(), YamiEntity.createAttributes().build());
        event.put(NACHT.get(), NachtEntity.createAttributes().build());
        event.put(SHADOW_CLONE.get(), ShadowCloneEntity.createAttributes().build());
    }
}
