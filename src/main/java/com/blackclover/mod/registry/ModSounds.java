package com.blackclover.mod.registry;

import com.blackclover.mod.BlackClover;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Sons du mod. Ceux des Fleches du jugement sont generes par tools/cinematic/build_judgment_assets.py, ceux des
 * cinq autres techniques de lumiere par tools/cinematic/build_light_technique_assets.py.
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, BlackClover.MODID);

    public static final RegistryObject<SoundEvent> JUDGMENT_ASCEND = judgment("ascend");
    public static final RegistryObject<SoundEvent> JUDGMENT_FIRMAMENT = judgment("firmament");
    public static final RegistryObject<SoundEvent> JUDGMENT_INHALE = judgment("inhale");
    public static final RegistryObject<SoundEvent> JUDGMENT_RELEASE = judgment("release");
    public static final RegistryObject<SoundEvent> JUDGMENT_STRIKE = judgment("strike");
    public static final RegistryObject<SoundEvent> JUDGMENT_COLOSSUS_FALL = judgment("colossus_fall");
    public static final RegistryObject<SoundEvent> JUDGMENT_COLOSSUS_IMPACT = judgment("colossus_impact");
    public static final RegistryObject<SoundEvent> JUDGMENT_CLOSURE = judgment("closure");

    // Cinq techniques de lumiere (lot lumiere-refonte), generees par tools/cinematic/build_light_technique_assets.py.
    public static final RegistryObject<SoundEvent> LIGHT_SWORDS_ARM = sound("light.swords.arm");
    public static final RegistryObject<SoundEvent> LIGHT_SWORDS_FIRE = sound("light.swords.fire");
    public static final RegistryObject<SoundEvent> LIGHT_SWORDS_IMPACT = sound("light.swords.impact");
    public static final RegistryObject<SoundEvent> LIGHT_WHIP_ARM = sound("light.whip.arm");
    public static final RegistryObject<SoundEvent> LIGHT_WHIP_CRACK = sound("light.whip.crack");
    public static final RegistryObject<SoundEvent> LIGHT_WHIP_COLLAPSE = sound("light.whip.collapse");
    public static final RegistryObject<SoundEvent> LIGHT_FLASH_CHARGE = sound("light.flash.charge");
    public static final RegistryObject<SoundEvent> LIGHT_FLASH_BEAM = sound("light.flash.beam");
    public static final RegistryObject<SoundEvent> LIGHT_SHAFT_CHARGE = sound("light.shaft.charge");
    public static final RegistryObject<SoundEvent> LIGHT_SHAFT_RELEASE = sound("light.shaft.release");
    public static final RegistryObject<SoundEvent> LIGHT_SHAFT_IMPACT = sound("light.shaft.impact");
    public static final RegistryObject<SoundEvent> LIGHT_HEAL_CHIME = sound("light.heal.chime");

    // Taillade dimensionnelle de Yami : tools/cinematic/build_dimension_assets.py.
    public static final RegistryObject<SoundEvent> DIMENSION_RUMBLE = dimension("rumble");
    public static final RegistryObject<SoundEvent> DIMENSION_TEAR = dimension("tear");
    public static final RegistryObject<SoundEvent> DIMENSION_SURGE = dimension("surge");
    public static final RegistryObject<SoundEvent> DIMENSION_HUM = dimension("hum");
    public static final RegistryObject<SoundEvent> DIMENSION_FORM = dimension("form");
    public static final RegistryObject<SoundEvent> DIMENSION_CRACK = dimension("crack");
    public static final RegistryObject<SoundEvent> DIMENSION_SPLIT = dimension("split");
    public static final RegistryObject<SoundEvent> DIMENSION_CUT = dimension("cut");
    public static final RegistryObject<SoundEvent> DIMENSION_PILLARS = dimension("pillars");

    private ModSounds() {}

    private static RegistryObject<SoundEvent> judgment(String name) {
        return sound("judgment." + name);
    }

    private static RegistryObject<SoundEvent> sound(String id) {
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, id)));
    }

    private static RegistryObject<SoundEvent> dimension(String name) {
        return sound("dimension." + name);
    }

    public static void register(IEventBus bus) { SOUNDS.register(bus); }
}
