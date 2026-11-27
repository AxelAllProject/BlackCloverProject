package com.blackclover.mod.item;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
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

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.blackclover"))
            .icon(() -> GrimoireItem.create(MagicAttributes.TIME))
            .displayItems((params, output) -> {
                for (MagicAttribute attr : MagicAttributes.all()) output.accept(GrimoireItem.create(attr));
                output.accept(JULIUS_SPAWN_EGG.get());
            })
            .build());

    private ModItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
