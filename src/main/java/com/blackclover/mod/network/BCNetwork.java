package com.blackclover.mod.network;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class BCNetwork {
    // 24 : formes de Patry (FormKeyPacket, CharacterClipPacket, forme dans LightFxPacket et JudgmentPacket).
    // 25 : magie d'ombre de Nacht (ShadowFxPacket, FourDevilsPacket).
    // 22 : formes de personnage (FormPacket).
    // 21 : Peau et Zone de mana (ManaZonePacket, ManaFxPacket, etats dans SyncManaPacket).
    // 19 : GravityFxPacket gagne la forme PIN (etre plaque au sol par le champ de Lucifero).
    // 18 : magie de gravite de Lucifero (GravityFxPacket, DevilKingPacket), apparence par identifiant.
    // 17 : DimensionPacket declenche la cinematique de la Taillade dimensionnelle de Yami.
    // 16 : magie des tenebres de Yami (DarkFxPacket, KiSensePacket) et apparence du joueur (AppearancePacket).
    // 15 : FlashStepPacket ne porte plus de magie (effet de vitesse commun).
    // 14 : EvasionPacket publie la reserve d'esquive ; FlashStepPacket porte le type de deplacement et la magie.
    // 13 : PosturePacket publie la posture et la serie de parades.
    // 12 : CombatPosePacket porte la pose tenue de fin de coup, CombatImpactPacket marque les coups decisifs
    //      et FlashStepPacket dessine le pas eclair.
    // 11 : JudgmentPacket declenche la cinematique des Fleches du jugement.
    private static final String PROTOCOL = "25";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BlackClover.MODID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private BCNetwork() {}

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(CastSpellPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CastSpellPacket::encode).decoder(CastSpellPacket::new)
                .consumerMainThread(CastSpellPacket::handle).add();
        CHANNEL.messageBuilder(CycleSpellPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CycleSpellPacket::encode).decoder(CycleSpellPacket::new)
                .consumerMainThread(CycleSpellPacket::handle).add();
        CHANNEL.messageBuilder(SyncManaPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncManaPacket::encode).decoder(SyncManaPacket::new)
                .consumerMainThread(SyncManaPacket::handle).add();
        CHANNEL.messageBuilder(FrozenSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FrozenSyncPacket::encode).decoder(FrozenSyncPacket::new)
                .consumerMainThread(FrozenSyncPacket::handle).add();
        CHANNEL.messageBuilder(ScreenFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ScreenFxPacket::encode).decoder(ScreenFxPacket::new)
                .consumerMainThread(ScreenFxPacket::handle).add();
        CHANNEL.messageBuilder(CombatInputPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CombatInputPacket::encode).decoder(CombatInputPacket::new)
                .consumerMainThread(CombatInputPacket::handle).add();
        CHANNEL.messageBuilder(CombatPosePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatPosePacket::encode).decoder(CombatPosePacket::new)
                .consumerMainThread(CombatPosePacket::handle).add();
        CHANNEL.messageBuilder(SyncRpgPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncRpgPacket::encode).decoder(SyncRpgPacket::new)
                .consumerMainThread(SyncRpgPacket::handle).add();
        CHANNEL.messageBuilder(RpgActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RpgActionPacket::encode).decoder(RpgActionPacket::new)
                .consumerMainThread(RpgActionPacket::handle).add();
        CHANNEL.messageBuilder(DashPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DashPacket::encode).decoder(DashPacket::new)
                .consumerMainThread(DashPacket::handle).add();
        CHANNEL.messageBuilder(CombatImpactPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatImpactPacket::encode).decoder(CombatImpactPacket::new)
                .consumerMainThread(CombatImpactPacket::handle).add();
        CHANNEL.messageBuilder(LightFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LightFxPacket::encode).decoder(LightFxPacket::new)
                .consumerMainThread(LightFxPacket::handle).add();
        CHANNEL.messageBuilder(TempoPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TempoPacket::encode).decoder(TempoPacket::new)
                .consumerMainThread(TempoPacket::handle).add();
        CHANNEL.messageBuilder(PosturePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PosturePacket::encode).decoder(PosturePacket::new)
                .consumerMainThread(PosturePacket::handle).add();
        CHANNEL.messageBuilder(FlashStepPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FlashStepPacket::encode).decoder(FlashStepPacket::new)
                .consumerMainThread(FlashStepPacket::handle).add();
        CHANNEL.messageBuilder(JudgmentPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(JudgmentPacket::encode).decoder(JudgmentPacket::new)
                .consumerMainThread(JudgmentPacket::handle).add();
        CHANNEL.messageBuilder(EvasionPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(EvasionPacket::encode).decoder(EvasionPacket::new)
                .consumerMainThread(EvasionPacket::handle).add();
        CHANNEL.messageBuilder(DarkFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DarkFxPacket::encode).decoder(DarkFxPacket::new)
                .consumerMainThread(DarkFxPacket::handle).add();
        CHANNEL.messageBuilder(KiSensePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(KiSensePacket::encode).decoder(KiSensePacket::new)
                .consumerMainThread(KiSensePacket::handle).add();
        CHANNEL.messageBuilder(AppearancePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AppearancePacket::encode).decoder(AppearancePacket::new)
                .consumerMainThread(AppearancePacket::handle).add();
        CHANNEL.messageBuilder(DimensionPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DimensionPacket::encode).decoder(DimensionPacket::new)
                .consumerMainThread(DimensionPacket::handle).add();
        CHANNEL.messageBuilder(GravityFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GravityFxPacket::encode).decoder(GravityFxPacket::new)
                .consumerMainThread(GravityFxPacket::handle).add();
        CHANNEL.messageBuilder(DevilKingPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DevilKingPacket::encode).decoder(DevilKingPacket::new)
                .consumerMainThread(DevilKingPacket::handle).add();
        CHANNEL.messageBuilder(ManaZonePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ManaZonePacket::encode).decoder(ManaZonePacket::new)
                .consumerMainThread(ManaZonePacket::handle).add();
        CHANNEL.messageBuilder(ManaFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ManaFxPacket::encode).decoder(ManaFxPacket::new)
                .consumerMainThread(ManaFxPacket::handle).add();
        CHANNEL.messageBuilder(FormPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FormPacket::encode).decoder(FormPacket::new)
                .consumerMainThread(FormPacket::handle).add();
        CHANNEL.messageBuilder(FormKeyPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FormKeyPacket::encode).decoder(FormKeyPacket::new)
                .consumerMainThread(FormKeyPacket::handle).add();
        CHANNEL.messageBuilder(CharacterClipPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CharacterClipPacket::encode).decoder(CharacterClipPacket::new)
                .consumerMainThread(CharacterClipPacket::handle).add();
        CHANNEL.messageBuilder(ShadowFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShadowFxPacket::encode).decoder(ShadowFxPacket::new)
                .consumerMainThread(ShadowFxPacket::handle).add();
        CHANNEL.messageBuilder(FourDevilsPacket.class, id, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FourDevilsPacket::encode).decoder(FourDevilsPacket::new)
                .consumerMainThread(FourDevilsPacket::handle).add();
    }

    public static void syncRpg(ServerPlayer player, ManaData data) {
        sendTo(player, SyncRpgPacket.of(player, data));
        data.rpg().clearDirty();
    }

    public static void syncMana(ServerPlayer player, ManaData data) {
        sendTo(player, SyncManaPacket.of(player, data));
        data.clearDirty();
    }

    /** Envoie un paquet a un joueur, en ignorant les faux joueurs sans connexion reseau (tests, machines). */
    public static void sendTo(ServerPlayer player, Object packet) {
        if (player.connection == null || player.connection.connection == null || player.connection.connection.channel() == null) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** Envoie un paquet a tous les joueurs proches d'une entite (et a l'entite si c'est un joueur). */
    public static void sendNear(net.minecraft.world.entity.Entity entity, Object packet) {
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        for (ServerPlayer p : level.players()) {
            if (p == entity || p.distanceToSqr(entity) < 160 * 160) sendTo(p, packet);
        }
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }
}
