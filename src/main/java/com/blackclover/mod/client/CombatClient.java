package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CombatInputPacket;
import com.blackclover.mod.network.CombatInputPacket.Intent;
import com.blackclover.mod.network.CombatPosePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class CombatClient {
    private static CombatStyle style = CombatStyle.FISTS;
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();

    private CombatClient() {}

    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isAttack() || mc.screen != null || mc.player == null || mc.player.isSpectator()
                || mc.player.isUsingItem() || !style.matches(mc.player.getMainHandItem())
                || (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        // La direction tenue au clic ouvre une variante : le serveur n'a pas les axes d'un joueur.
        int forward = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        int left = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
        BCNetwork.sendToServer(new CombatInputPacket(Intent.ATTACK, forward, left));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        while (BCKeys.COMBAT_STYLE.consumeClick()) BCNetwork.sendToServer(new CombatInputPacket(Intent.STYLE));
        while (BCKeys.TECHNIQUE.consumeClick()) {
            if (mc.screen == null) BCNetwork.sendToServer(new CombatInputPacket(Intent.TECHNIQUE));
        }
        while (BCKeys.GUARD.consumeClick()) {
            if (mc.screen == null) BCNetwork.sendToServer(new CombatInputPacket(Intent.GUARD));
        }
        long now = mc.level.getGameTime();
        PLAYING.values().removeIf(p -> mc.level.getEntity(p.entity.getId()) != p.entity || now > p.start + p.tail());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        PLAYING.clear();
        style = CombatStyle.FISTS;
    }

    public static void receive(CombatPosePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (packet.step() == -2) {
            style = packet.style();
            return;
        }
        if (packet.step() == -1) {
            PLAYING.remove(packet.entityId());
            return;
        }
        Entity entity = mc.level.getEntity(packet.entityId());
        if (entity == null || packet.step() < 0 || packet.step() >= CombatAction.animationSlots()
                || packet.impactTick() <= 0 || packet.impactTick() >= packet.ticks()) return;
        long now = mc.level.getGameTime();
        if (!packet.hit()) {
            Playing previous = PLAYING.get(packet.entityId());
            boolean linked = previous != null && previous.entity == entity && previous.style == packet.style()
                    && previous.step < CombatStyle.COMBO_LENGTH && packet.step() < CombatStyle.COMBO_LENGTH
                    && (previous.step + 1) % CombatStyle.COMBO_LENGTH == packet.step()
                    && now <= previous.start + previous.ticks + 1;
            PLAYING.put(packet.entityId(), new Playing(entity, packet.style(), packet.step(), now,
                    packet.ticks(), packet.impactTick(), linked));
        } else {
            Playing playing = PLAYING.get(packet.entityId());
            if (playing != null && playing.entity == entity && playing.step == packet.step() && playing.style == packet.style()) {
                if (playing.hitAt < 0) {
                    float elapsed = now - playing.start + mc.getFrameTime();
                    float holdStart = Math.max(playing.impact, elapsed);
                    playing.heldProgress = playing.progress(holdStart);
                    playing.hitAt = holdStart;
                    playing.hitstop = hitstop(playing.style, playing.step);
                }
            }
        }
    }

    /**
     * Pause visuelle du coup, proportionnelle a ses degats : la valeur de la config du coup le plus leger
     * du style jusqu'a celle du plus lourd. La pause reste declenchee par la confirmation serveur.
     */
    private static float hitstop(CombatStyle style, int step) {
        int light = BCConfig.COMBAT_HITSTOP.get();
        int heavy = BCConfig.COMBAT_HITSTOP_HEAVY.get();
        return Math.max(0, Math.round(Mth.lerp(CombatAction.impactWeight(style, step), light, heavy)));
    }

    public static Frame frame(Entity entity, float partialTick) {
        Playing playing = PLAYING.get(entity.getId());
        if (playing == null || playing.entity != entity) return null;
        float elapsed = entity.level().getGameTime() - playing.start + partialTick;
        float tail = playing.tail();
        if (elapsed >= tail) return null;
        float progress = playing.progress(elapsed);
        float enter = playing.linked ? 1 : Mth.clamp(elapsed * 1.65f, 0, 1);
        float exit = Mth.clamp((tail - elapsed) * 0.5f, 0, 1);
        float blend = Math.min(enter, exit);
        blend = blend * blend * (3 - 2 * blend);
        return new Frame(playing.style, playing.step, progress, blend);
    }

    public record Frame(CombatStyle style, int step, float progress, float blend) {}

    private static final class Playing {
        final Entity entity;
        final CombatStyle style;
        final int step;
        final long start;
        final int ticks;
        final int impact;
        final boolean linked;
        float hitstop;
        float hitAt = -1;
        float heldProgress;

        /** Duree visible du clip : la pause retarde sa fin sans toucher aux timings serveur. */
        float tail() { return ticks + hitstop + 2; }

        float progress(float elapsed) {
            if (elapsed <= impact) return .5f * Mth.clamp(elapsed / impact, 0, 1);
            if (hitAt < 0 || elapsed < hitAt) {
                return .5f + .5f * Mth.clamp((elapsed - impact) / (ticks - impact), 0, 1);
            }
            // Rattrapage : la pause part de la progression deja affichee, puis la sortie reprend son allure.
            float remaining = Math.max(.001f, ticks - hitAt);
            return heldProgress + (1 - heldProgress) * Mth.clamp((elapsed - hitAt - hitstop) / remaining, 0, 1);
        }

        private Playing(Entity entity, CombatStyle style, int step, long start, int ticks, int impact, boolean linked) {
            this.entity = entity;
            this.style = style;
            this.step = step;
            this.start = start;
            this.ticks = ticks;
            this.impact = impact;
            this.linked = linked;
        }
    }
}
