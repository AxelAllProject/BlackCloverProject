package com.blackclover.mod.network;

import com.blackclover.mod.client.gravity.GravityFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> clients : une forme de gravite de Lucifero (docs/gameplay/LUCIFERO.md). Les clients composent
 * eux-memes la geometrie et les particules. {@code extra} porte les donnees propres a une forme : blocs arraches
 * du Renversement (position compactee puis etat de bloc), entite suivie du Poing.
 */
public record GravityFxPacket(Shape shape, int owner, Vec3 start, Vec3 end, float size, int ticks, int[] extra) {
    /** L'ordinal est transmis : ajouter en fin de liste. */
    public enum Shape {
        /** Pose de Lucifero : {@code ticks} = duree, {@code size} = indice du clip ({@link Pose}). */
        POSE, FINGER, CRUSH, SINGULARITY, IMPLODE, REVERSAL, SLAM, RING, PULL, FIST, IMPACT, CHARGE, ENTRANCE, PRESSURE,
        /** Etre plaque au sol par le champ : {@code owner} = l'etre, couche face contre terre pendant {@code ticks}. */
        PIN
    }

    /** Clips de sort de Lucifero ; l'ordinal est transmis dans {@code size}. */
    public enum Pose {
        KINGS_FINGER, GRAVITY_CRUSH, SINGULARITY, GRAVITY_REVERSAL, GRAVITY_RING, KINGS_FIST,
        DEVIL_KING_GRAVITY_CHARGE, DEVIL_KING_GRAVITY, ENTRANCE, HAND_CATCH, FINGER_RAISE;

        public String clip() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public GravityFxPacket(Shape shape, int owner, Vec3 start, Vec3 end, float size, int ticks) {
        this(shape, owner, start, end, size, ticks, new int[0]);
    }

    public static GravityFxPacket pose(int owner, Pose pose, int ticks) {
        return new GravityFxPacket(Shape.POSE, owner, Vec3.ZERO, Vec3.ZERO, pose.ordinal(), ticks);
    }

    public GravityFxPacket(FriendlyByteBuf buffer) {
        this(Shape.values()[Math.min(buffer.readUnsignedByte(), Shape.values().length - 1)], buffer.readVarInt(),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readFloat(), buffer.readVarInt(), buffer.readVarIntArray(4096));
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
        buffer.writeVarIntArray(extra);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GravityFx.play(this));
        context.get().setPacketHandled(true);
    }
}
