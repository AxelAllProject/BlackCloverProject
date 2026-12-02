package com.blackclover.mod;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.network.BCNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(BlackClover.MODID)
public class BlackClover {
    public static final String MODID = "blackclover";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BlackClover() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        MagicAttributes.init();
        BCGameRules.init();
        ModItems.register(modBus);
        com.blackclover.mod.registry.ModEntities.register(modBus);
        com.blackclover.mod.registry.ModParticles.register(modBus);
        com.blackclover.mod.registry.ModEffects.register(modBus);
        com.blackclover.mod.registry.ModSounds.register(modBus);
        modBus.addListener(this::commonSetup);
        modBus.addListener(this::registerCaps);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BCConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, com.blackclover.mod.config.BCClientConfig.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(BCNetwork::register);
        LOGGER.info("Black Clover : {} attribut(s) magique(s) charge(s)", MagicAttributes.all().size());
    }

    private void registerCaps(RegisterCapabilitiesEvent event) {
        event.register(ManaData.class);
    }
}
