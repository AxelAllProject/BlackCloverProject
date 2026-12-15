package com.blackclover.mod.item;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.item.YamiBullCape;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BlackClover.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BlackClover.MODID);

    public static final RegistryObject<GrimoireItem> GRIMOIRE = ITEMS.register("grimoire", () -> new GrimoireItem(new Item.Properties()));

    public static final RegistryObject<Item> JULIUS_SPAWN_EGG = ITEMS.register("julius_novachrono_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(com.blackclover.mod.registry.ModEntities.JULIUS, 0xB3202A, 0xE8C35A, new Item.Properties()));
    public static final RegistryObject<Item> CLOVER_KNIGHT_EGG = ITEMS.register("clover_knight_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.CLOVER_KNIGHT, 0x345F4E, 0xF4D277, new Item.Properties()));
    public static final RegistryObject<Item> SPADE_SCOUT_EGG = ITEMS.register("spade_scout_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.SCOUT, 0x322744, 0xBAC9E4, new Item.Properties()));
    public static final RegistryObject<Item> CLOVER_INTERMEDIATE_EGG = ITEMS.register("clover_knight_intermediate_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.CLOVER_INTERMEDIATE, 0x1F6F78, 0xD9E2E6, new Item.Properties()));
    public static final RegistryObject<Item> CLOVER_SENIOR_EGG = ITEMS.register("clover_knight_senior_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.CLOVER_SENIOR, 0x23305E, 0xE3B94E, new Item.Properties()));
    public static final RegistryObject<Item> SPADE_CAPTAIN_EGG = ITEMS.register("spade_captain_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.CAPTAIN, 0x17131F, 0x8E2E46, new Item.Properties()));
    public static final RegistryObject<Item> DIAMOND_GUARD_EGG = ITEMS.register("diamond_guard_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.GUARD, 0x8E98A8, 0x67D3E0, new Item.Properties()));
    public static final RegistryObject<Item> ROAD_BANDIT_EGG = ITEMS.register("road_bandit_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.BANDIT, 0x6B5136, 0xA33A2B, new Item.Properties()));
    public static final RegistryObject<Item> ICE_DISCIPLE_EGG = ITEMS.register("ice_disciple_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.ICE_DISCIPLE, 0x4E6E8E, 0xE6F5FF, new Item.Properties()));
    public static final RegistryObject<Item> HOODED_MAGE_EGG = ITEMS.register("eye_hooded_mage_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.HOODED_MAGE, 0xE8E2D2, 0xB8862F, new Item.Properties()));
    public static final RegistryObject<Item> REVCHI_EGG = ITEMS.register("revchi_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.REVCHI, 0x2E4A46, 0x969AA4, new Item.Properties()));
    public static final RegistryObject<Item> HEATH_EGG = ITEMS.register("heath_grice_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.HEATH, 0xE6E2D4, 0x6090C0, new Item.Properties()));
    public static final RegistryObject<Item> LOTUS_EGG = ITEMS.register("lotus_whomalt_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.LOTUS, 0x3A3E4A, 0xB0ACA8, new Item.Properties()));
    public static final RegistryObject<Item> MARS_EGG = ITEMS.register("mars_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.MARS, 0xDEDEE4, 0x6FD8D4, new Item.Properties()));
    public static final RegistryObject<Item> CATHERINE_EGG = ITEMS.register("catherine_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.CATHERINE, 0x2B2430, 0xA89A92, new Item.Properties()));
    public static final RegistryObject<Item> VALTOS_EGG = ITEMS.register("valtos_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.VALTOS, 0x23203A, 0x9C7CE8, new Item.Properties()));
    public static final RegistryObject<Item> SALLY_EGG = ITEMS.register("sally_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.SALLY, 0xE8E4DA, 0x7FD86A, new Item.Properties()));
    public static final RegistryObject<Item> RADES_EGG = ITEMS.register("rades_spirito_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.RADES, 0x1E2224, 0x8FE0B4, new Item.Properties()));
    public static final RegistryObject<Item> UNDEAD_EGG = ITEMS.register("rades_undead_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.UNDEAD, 0x5E6B58, 0x3A2E2A, new Item.Properties()));
    // Licht est retire du jeu (docs/gameplay/PROGRESSION.md) : objets gardes pour les sauvegardes, hors de l'onglet.
    public static final RegistryObject<Item> LICHT_EGG = ITEMS.register("licht_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.LICHT, 0xECE6D2, 0xCB9B47, new Item.Properties()));
    public static final RegistryObject<SwordItem> LICHT_SWORD = ITEMS.register("licht_sword",
            () -> new SwordItem(Tiers.DIAMOND, 3, -2.4f, new Item.Properties()));
    public static final RegistryObject<Item> PATRY_EGG = ITEMS.register("patry_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.PATRY, 0xEEE9DF, 0xF8C945, new Item.Properties()));
    public static final RegistryObject<Item> LUCIFERO_EGG = ITEMS.register("lucifero_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.LUCIFERO, 0xE4E1E6, 0x2A1238, new Item.Properties()));
    public static final RegistryObject<Item> YAMI_EGG = ITEMS.register("yami_sukehiro_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.YAMI, 0x141018, 0x7A2FD0, new Item.Properties()));
    public static final RegistryObject<Item> NACHT_EGG = ITEMS.register("nacht_faust_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.NACHT, 0x10131A, 0x8FA6C8, new Item.Properties()));
    public static final RegistryObject<SwordItem> LIGHT_SWORD = ITEMS.register("light_sword",
            () -> new SwordItem(Tiers.DIAMOND, 3, -2.4f, new Item.Properties()));

    public static final RegistryObject<SwordItem> YAMI_KATANA = ITEMS.register("yami_katana",
            () -> new SwordItem(Tiers.DIAMOND, 3, -2.4f, new Item.Properties()));

    public static final RegistryObject<Item> YAMI_BULL_CAPE = ITEMS.register("yami_bull_cape",
            () -> YamiBullCape.create(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.blackclover"))
            .icon(() -> GrimoireItem.create(MagicAttributes.TIME))
            .displayItems((params, output) -> {
                for (MagicAttribute attr : MagicAttributes.all()) {
                    if (attr.offeredToPlayers()) output.accept(GrimoireItem.create(attr));
                }
                output.accept(JULIUS_SPAWN_EGG.get());
                output.accept(CLOVER_KNIGHT_EGG.get());
                output.accept(CLOVER_INTERMEDIATE_EGG.get());
                output.accept(CLOVER_SENIOR_EGG.get());
                output.accept(SPADE_SCOUT_EGG.get());
                output.accept(SPADE_CAPTAIN_EGG.get());
                output.accept(DIAMOND_GUARD_EGG.get());
                output.accept(ROAD_BANDIT_EGG.get());
                output.accept(ICE_DISCIPLE_EGG.get());
                output.accept(HOODED_MAGE_EGG.get());
                output.accept(REVCHI_EGG.get());
                output.accept(HEATH_EGG.get());
                output.accept(LOTUS_EGG.get());
                output.accept(MARS_EGG.get());
                output.accept(CATHERINE_EGG.get());
                output.accept(VALTOS_EGG.get());
                output.accept(SALLY_EGG.get());
                output.accept(RADES_EGG.get());
                output.accept(UNDEAD_EGG.get());
                output.accept(PATRY_EGG.get());
                output.accept(LUCIFERO_EGG.get());
                output.accept(YAMI_EGG.get());
                output.accept(NACHT_EGG.get());
                output.accept(LIGHT_SWORD.get());
                output.accept(YAMI_KATANA.get());
                output.accept(YAMI_BULL_CAPE.get());
            })
            .build());

    private ModItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
