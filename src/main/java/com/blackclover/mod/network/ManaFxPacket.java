package com.blackclover.mod.network;

import com.blackclover.mod.client.ManaFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : effets communs de la Peau et de la Zone de mana, teintes par la magie. {@code size} est le rayon
 * de la zone ; {@code at} et {@code direction} situent le depart d'un sort dans la zone.
 */
public record ManaFxPacket(Kind kind, int entity, int color, float size, Vec3 at, Vec3 direction) {
    /** ZONE ouvre ou entretient une zone, ZONE_END la ferme, SKIN et SKIN_BREAK sont un impact, EMERGE un depart de sort. */
    public enum Kind { ZONE, ZONE_END, SKIN, SKIN_BREAK, EMERGE }

    public static ManaFxPacket zone(LivingEntity caster, int color, float radius) {
        return new ManaFxPacket(Kind.ZONE, caster.getId(), color, radius, Vec3.ZERO, Vec3.ZERO);
    }

    public static ManaFxPacket zoneEnd(LivingEntity caster) {
        return new ManaFxPacket(Kind.ZONE_END, caster.getId(), 0, 0, Vec3.ZERO, Vec3.ZERO);
    }

    public static ManaFxPacket skin(LivingEntity target, int color, boolean broken) {
        return new ManaFxPacket(broken ? Kind.SKIN_BREAK : Kind.SKIN, target.getId(), color, 0, Vec3.ZERO, Vec3.ZERO);
    }

    public static ManaFxPacket emerge(LivingEntity caster, int color, Vec3 at, Vec3 direction) {
        return new ManaFxPacket(Kind.EMERGE, caster.getId(), color, 0, at, direction);
    }

    public ManaFxPacket(FriendlyByteBuf buffer) {
        this(buffer.readEnum(Kind.class), buffer.readVarInt(), buffer.readInt(), buffer.readFloat(), read(buffer), read(buffer));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeEnum(kind);
        buffer.writeVarInt(entity);
        buffer.writeInt(color);
        buffer.writeFloat(size);
        write(buffer, at);
        write(buffer, direction);
    }

    private static Vec3 read(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    private static void write(FriendlyByteBuf buffer, Vec3 value) {
        buffer.writeDouble(value.x);
        buffer.writeDouble(value.y);
        buffer.writeDouble(value.z);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ManaFx.play(this));
        context.get().setPacketHandled(true);
    }
}
