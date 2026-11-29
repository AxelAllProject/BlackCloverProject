package com.blackclover.mod.magic.demo;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.demo.spells.DemoPulseSpell;
import com.blackclover.mod.magic.demo.spells.DemoFocusedStrikeSpell;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public final class DemoMagic extends MagicAttribute {
    public DemoMagic() {
        super(new ResourceLocation(BlackClover.MODID, "demo"), 0x52D6BE, 3);
        setSpells(List.of(new DemoPulseSpell(), new DemoFocusedStrikeSpell()));
    }

    @Override
    public String grimoireModel() {
        return "julius_grimoire";
    }
}
