package com.blackclover.mod.network;

import com.blackclover.mod.client.shadow.ShadowFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * Serveur -> clients : une ombre de Nacht (docs/gameplay/NACHT.md). Les clients composent eux-memes la geometrie.
 *
 * @param target etre vise, indice de bouclier ou clip selon la forme ; -1 sinon
 */
public record ShadowFxPacket(Shape shape, int owner, Vec3 start, Vec3 end, float size, int ticks, int target) {
    /** L'ordinal est transmis : ajouter en fin de liste. */
    public enum Shape {
        /** Clip du lanceur : {@code target} = {@link Clip}, {@code ticks} = duree. */
        CLIP,
        /** Flaque au sol en {@code start}, de rayon {@code size}. */
        POOL,
        /** Ombre qui court au sol de {@code start} a {@code end} en {@code ticks}. */
        CREEP,
        /** Main qui serre {@code target} pendant {@code ticks}, haute de {@code size}. */
        HAND,
        /** Deux portes, en {@code start} et {@code end}. */
        DOORS,
        /** Obscurite de rayon {@code size} ; elle suit l'etre {@code target} s'il n'est pas -1. */
        DARKNESS,
        /** Tombeau en {@code start}, tourne vers {@code end}. */
        TOMB,
        /** Carapace de coq sur le lanceur, puis onde de rayon {@code size}. */
        ROOSTER,
        /** Coup de griffes de {@code start} vers {@code end}. */
        CLAW,
        /** Trainee d'ombre de {@code start} a {@code end}. */
        TRAIL,
        /** Bouclier {@code target} du lanceur brise, reforme dans {@code ticks}. */
        SHIELD,
        /** Eclat d'ombre en {@code start}. */
        BURST,
        /** Coupe les ombres de ce lanceur : toutes si {@code target} vaut -1, sinon celles du sort en cours (mains, tombeau). */
        CLEAR
    }

    /** Clips de Nacht, communs a ses six corps ; l'ordinal est transmis. */
    public enum Clip {
        SHADOW_DIVE, SHADOW_BIND, SHADOW_CORRIDOR, DARK_GARDEN_INVITATION, DARK_PRISON_HUNTING_GROUND,
        UNITE_CANIS, UNITE_EQUUS, UNITE_FELIS, UNITE_GALLUS, MONUMENT_OF_ATONEMENT,
        UNITE_FOUR_DEVILS_CHARGE, UNITE_FOUR_DEVILS,
        /** Ruee de melee d'un PNJ ; celle d'un joueur se lit dans son deplacement. */
        DASH;

        public String clip() { return name().toLowerCase(Locale.ROOT); }
    }

    public static ShadowFxPacket clip(int owner, Clip clip, int ticks) {
        return new ShadowFxPacket(Shape.CLIP, owner, Vec3.ZERO, Vec3.ZERO, 0, ticks, clip.ordinal());
    }

    public ShadowFxPacket(FriendlyByteBuf buffer) {
        this(Shape.values()[Math.min(buffer.readUnsignedByte(), Shape.values().length - 1)], buffer.readVarInt(),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readFloat(), buffer.readVarInt(), buffer.readVarInt());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(shape.ordinal());
        buffer.writeVarInt(owner);
        buffer.writeDouble(start.x);
        buffer.writeDouble(start.y);
        buffer.writeDouble(start.z);
        buffer.writeDouble(end.x);
        buffer.writeDouble(end.y);
        buffer.writeDouble(end.z);
        buffer.writeFloat(size);
        buffer.writeVarInt(ticks);
        buffer.writeVarInt(target);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShadowFx.play(this));
        context.get().setPacketHandled(true);
    }
}
