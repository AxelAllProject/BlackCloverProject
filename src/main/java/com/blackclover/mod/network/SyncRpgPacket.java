package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientRpgData;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.rpg.RpgAchievement;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

public record SyncRpgPacket(boolean created, String character, String magic, String race, String kingdom,
                            CombatStyle style, int level, int xp, int xpNext, int availablePoints,
                            Component rank, int nextLevel, Component nextRank, List<String> missing,
                            List<Stat> stats, List<Achievement> achievements, int[] reputation) {

    public record Stat(RpgStat type, int invested, int trained, int marks, int trainingGoal, double bonus, boolean canInvest) {}
    public record Achievement(RpgAchievement type, boolean earned, int progress) {}

    public static SyncRpgPacket of(ServerPlayer player, ManaData data) {
        var profile = data.rpg();
        var rank = profile.rank();
        var next = com.blackclover.mod.rpg.RpgProgression.nextRank(profile);
        var label = rank.label().copy();
        String sub = rank.subdivision(data.level());
        if (!sub.isEmpty()) label.append(" · " + sub);
        return new SyncRpgPacket(profile.created(), id(profile.character()), id(data.attributeId()),
                profile.race() == null ? "" : profile.race().id(), profile.kingdom() == null ? "" : profile.kingdom().id(),
                CombatEngine.selectedStyle(player), data.level(), data.xp(), data.xpForNextLevel(), profile.points(),
                label, next == null ? 0 : next.level(), next == null ? Component.empty() : next.label(),
                next == null ? List.of() : com.blackclover.mod.rpg.RpgProgression.requirements(profile, next).stream()
                        .filter(req -> !profile.rewarded(req)).map(String::valueOf).toList(),
                Arrays.stream(RpgStat.values()).map(stat -> new Stat(stat, profile.invested(stat), profile.trained(stat),
                        profile.marks(stat), profile.nextTraining(stat), profile.bonus(stat), profile.canInvest(stat))).toList(),
                Arrays.stream(RpgAchievement.values()).map(achievement -> new Achievement(achievement, profile.rewarded(achievement.id()),
                        Math.min(achievement.goal(), achievement.progress(profile, data.level())))).toList(),
                Arrays.stream(RpgKingdom.values()).mapToInt(profile::reputation).toArray());
    }

    private static String id(ResourceLocation id) { return id == null ? "" : id.toString(); }

    public SyncRpgPacket(FriendlyByteBuf buf) {
        this(buf.readBoolean(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readEnum(CombatStyle.class),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readComponent(), buf.readVarInt(),
                buf.readComponent(), buf.readList(FriendlyByteBuf::readUtf), buf.readList(b -> new Stat(b.readEnum(RpgStat.class),
                        b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readDouble(), b.readBoolean())),
                buf.readList(b -> new Achievement(b.readEnum(RpgAchievement.class), b.readBoolean(), b.readVarInt())),
                buf.readVarIntArray(RpgKingdom.values().length));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(created);
        buf.writeUtf(character);
        buf.writeUtf(magic);
        buf.writeUtf(race);
        buf.writeUtf(kingdom);
        buf.writeEnum(style);
        buf.writeVarInt(level);
        buf.writeVarInt(xp);
        buf.writeVarInt(xpNext);
        buf.writeVarInt(availablePoints);
        buf.writeComponent(rank);
        buf.writeVarInt(nextLevel);
        buf.writeComponent(nextRank);
        buf.writeCollection(missing, (b, id) -> b.writeUtf(id));
        buf.writeCollection(stats, (b, stat) -> {
            b.writeEnum(stat.type);
            b.writeVarInt(stat.invested);
            b.writeVarInt(stat.trained);
            b.writeVarInt(stat.marks);
            b.writeVarInt(stat.trainingGoal);
            b.writeDouble(stat.bonus);
            b.writeBoolean(stat.canInvest);
        });
        buf.writeCollection(achievements, (b, achievement) -> {
            b.writeEnum(achievement.type);
            b.writeBoolean(achievement.earned);
            b.writeVarInt(achievement.progress);
        });
        buf.writeVarIntArray(reputation);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ClientRpgData.apply(this);
        ctx.get().setPacketHandled(true);
    }
}
