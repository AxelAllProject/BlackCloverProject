package com.blackclover.mod.event;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.AppearancePacket;
import com.blackclover.mod.network.AppearancePacket.Look;
import com.blackclover.mod.network.BCNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Apparence decidee par le serveur : elle suit la magie active. Comparer chaque tick couvre toutes les
 * voies de changement (creation, grimoire, commandes), y compris celles qui n'appellent pas onUnequipped.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class AppearanceEvents {
    private static final Map<ServerPlayer, Look> SENT = new WeakHashMap<>();

    private AppearanceEvents() {}

    public static boolean isYami(ServerPlayer player) { return look(player) == Look.YAMI; }

    /** Apparence donnee par la magie active : tenebres pour Yami, gravite pour Lucifero, lumiere pour Patry, ombre pour Nacht. */
    public static Look look(ServerPlayer player) {
        var attribute = SpellUtil.attributeOf(player);
        if (attribute == MagicAttributes.DARK) return Look.YAMI;
        if (attribute == MagicAttributes.GRAVITY) return Look.LUCIFERO;
        if (attribute == MagicAttributes.LIGHT) return Look.PATRY;
        if (attribute == MagicAttributes.SHADOW) return Look.NACHT;
        return Look.NONE;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            // Absent de la table (connexion, reapparition, dimension) : il est republie.
            Look look = look(player);
            Look previous = SENT.put(player, look);
            if (previous != look) BCNetwork.sendNear(player, new AppearancePacket(player.getId(), look));
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target) {
            BCNetwork.sendTo(viewer, new AppearancePacket(target.getId(), look(target)));
        }
    }

    /** Le joueur reapparu garde son identifiant, donc sa cle : l'oublier force la republication. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.remove(player);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.remove(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.remove(player);
    }
}
