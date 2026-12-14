package com.blackclover.mod.network;

import com.blackclover.mod.client.CharacterClips;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : clip de sort d'un joueur dessine par {@code CharacterPlayerRenderer}.
 *
 * @param clip   nom sans {@code animation.} ; vide : le clip en cours s'arrete
 * @param ticks  duree affichee
 * @param speed  vitesse du clip ; un clip deja en cours avec {@code resume} garde sa position et change de vitesse
 */
public record CharacterClipPacket(int entityId, String clip, int ticks, float speed, boolean resume) {
    public CharacterClipPacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), buffer.readUtf(64), buffer.readVarInt(), buffer.readFloat(), buffer.readBoolean());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeUtf(clip, 64);
        buffer.writeVarInt(ticks);
        buffer.writeFloat(speed);
        buffer.writeBoolean(resume);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (clip.isEmpty()) CharacterClips.clear(entityId);
            else CharacterClips.play(entityId, clip, ticks, speed, resume);
        });
        context.get().setPacketHandled(true);
    }
}
