package com.blackclover.mod.data;

import com.blackclover.mod.BlackClover;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

import java.util.Optional;

public final class ManaCapability {
    public static final Capability<ManaData> MANA = CapabilityManager.get(new CapabilityToken<>() {});
    public static final ResourceLocation KEY = new ResourceLocation(BlackClover.MODID, "mana");

    private ManaCapability() {}

    public static Optional<ManaData> get(Player player) {
        return player.getCapability(MANA).resolve();
    }

    public static class Provider implements ICapabilitySerializable<CompoundTag> {
        private final ManaData data = new ManaData();
        private final LazyOptional<ManaData> optional = LazyOptional.of(() -> data);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return MANA.orEmpty(cap, optional);
        }

        @Override
        public CompoundTag serializeNBT() { return data.save(); }

        @Override
        public void deserializeNBT(CompoundTag nbt) { data.load(nbt); }
    }
}
