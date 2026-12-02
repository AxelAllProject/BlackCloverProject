package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Katana hors combat (GUIDE_04, « Katana ») : degainage quand le joueur prend le katana en main, lame posee
 * sur l'epaule apres {@link #REST_TICKS} ticks sans combattre, retour en garde si on le bouscule.
 *
 * Purement visuel et cote client : chaque client deduit l'etat des joueurs qu'il voit (objet tenu, coups,
 * degats), sans paquet. Les poses passent par {@link DarkPoses}, que lisent les deux apparences de Yami.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class KatanaStance {
    static final String DRAW = "katana_draw", SHOULDER = "katana_shoulder", SHOULDER_IDLE = "katana_shoulder_idle",
            READY = "katana_ready";
    /** Cinq secondes sans attaquer, sans sort et sans etre touche avant de poser la lame sur l'epaule. */
    static final int REST_TICKS = 100;
    private static final Map<Integer, State> STATES = new HashMap<>();

    private KatanaStance() {}

    /** {@code held} : katana en main au dernier tick ; {@code busy} : dernier tick ou le joueur etait occupe. */
    private static final class State {
        boolean held;
        long busy;

        State(boolean held, long now) {
            this.held = held;
            this.busy = now;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        STATES.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof Player));
        for (Player player : mc.level.players()) {
            boolean katana = player.getMainHandItem().is(ModItems.YAMI_KATANA.get());
            // Un joueur qui entre dans le champ avec le katana deja en main ne degaine pas.
            State state = STATES.computeIfAbsent(player.getId(), id -> new State(katana, now));
            if (!katana) {
                if (state.held) DarkPoses.clearIdle(player);
                state.held = false;
                state.busy = now;
                continue;
            }
            String current = DarkPoses.idleClip(player);
            if (!state.held) {
                state.held = true;
                state.busy = now;
                if (!busy(player)) DarkPoses.idle(player, DRAW, 14, 5);
                continue;
            }
            boolean resting = SHOULDER.equals(current) || SHOULDER_IDLE.equals(current);
            if (resting && (player.hurtTime > 0 || !calm(player))) {
                DarkPoses.idle(player, READY, 8, 4);
                state.busy = now;
                continue;
            }
            if (busy(player) || player.hurtTime > 0 || !calm(player)) {
                state.busy = now;
                continue;
            }
            if (current == null && now - state.busy >= REST_TICKS) {
                DarkPoses.idle(player, SHOULDER, 12, 8);
            }
        }
    }

    /** Coup de melee, sort, objet utilise ou bras qui frappe. */
    private static boolean busy(Player player) {
        return CombatClient.frame(player, 0) != null || DarkPoses.engaged(player) || player.swinging
                || player.isUsingItem();
    }

    /** Au sol, sans courir, et sans rien qui demande une autre posture du corps. */
    private static boolean calm(Player player) {
        return player.onGround() && !player.isSprinting() && !player.isSwimming() && !player.isFallFlying() && !player.isPassenger()
                && !player.isSleeping() && !player.isSpectator();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STATES.clear();
    }
}
