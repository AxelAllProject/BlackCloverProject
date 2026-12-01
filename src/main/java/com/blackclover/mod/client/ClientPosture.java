package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.EvasionPacket;
import com.blackclover.mod.network.PosturePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Postures connues du client et leurs barres au HUD : la sienne en bas, au-dessus de l'armure, et celle de
 * l'adversaire vise (ou du dernier dont la posture a bouge) au-dessus du viseur. Les barres se remplissent des
 * bords vers le centre, rougissent pres du maximum et clignotent pendant un brise-garde.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ClientPosture implements IGuiOverlay {
    private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
    private static final double FOCUS_RANGE = 24;
    private static final int FOCUS_TICKS = 100;
    private static int focus = -1;

    public static void receive(PosturePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        Entry entry = ENTRIES.computeIfAbsent(packet.entityId(), id -> new Entry());
        entry.ratio = packet.ratio();
        entry.broken = packet.broken();
        entry.streak = packet.streak();
        entry.updated = now;
        Entity entity = mc.level.getEntity(packet.entityId());
        if (entity != null && entity != mc.player && mc.player != null
                && entity.distanceToSqr(mc.player) < FOCUS_RANGE * FOCUS_RANGE) {
            focus = packet.entityId();
        }
    }

    /** Esquive confirmee : la reserve descend, puis remonte seule jusqu'a la prochaine. */
    public static void receive(EvasionPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        Entry entry = ENTRIES.computeIfAbsent(packet.entityId(), id -> new Entry());
        entry.reserve = packet.ratio();
        entry.reserveAt = now;
        entry.recharge = Math.max(1, packet.recharge());
        entry.dodgedAt = packet.ratio() < 1 ? now : -100;
        entry.updated = now;
        Entity entity = mc.level.getEntity(packet.entityId());
        if (entity != null && entity != mc.player && mc.player != null
                && entity.distanceToSqr(mc.player) < FOCUS_RANGE * FOCUS_RANGE) focus = packet.entityId();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ENTRIES.clear();
        focus = -1;
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.level == null || mc.player.isSpectator()) return;
        long now = mc.level.getGameTime();
        float time = now + partialTick;
        Entry own = ENTRIES.get(mc.player.getId());
        if (own != null && own.visible(time)) {
            if (own.postured()) bar(g, width / 2, height - 66, 120, own, time);
            evasion(g, width / 2, height - 61, 120, own, time);
            pips(g, width / 2, height - 57, own.streak);
        }
        Entry target = target(mc, now);
        if (target != null) {
            if (target.postured()) bar(g, width / 2, height / 2 - 26, 90, target, time);
            evasion(g, width / 2, height / 2 - 21, 90, target, time);
            if (time - target.dodgedAt < 12 && !target.broken) {
                Component label = Component.translatable("combat.blackclover.dodged");
                var font = mc.font;
                g.drawString(font, label, width / 2 - font.width(label) / 2, height / 2 - 36, 0xFFBFE8FF, true);
            }
        }
    }

    /** L'adversaire vise s'il a une posture, sinon le dernier dont la posture a bouge pres du joueur. */
    private static Entry target(Minecraft mc, long now) {
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living) {
            Entry aimed = ENTRIES.get(living.getId());
            if (aimed != null && aimed.visible(now)) return aimed;
        }
        Entry last = ENTRIES.get(focus);
        Entity entity = mc.level.getEntity(focus);
        if (last == null || entity == null || !entity.isAlive() || now - last.updated > FOCUS_TICKS
                || entity.distanceToSqr(mc.player) > FOCUS_RANGE * FOCUS_RANGE) return null;
        return last.visible(now) ? last : null;
    }

    /** Reserve d'esquive : un fil bleu sous la posture, cache quand il est plein. */
    private static void evasion(GuiGraphics g, int center, int y, int width, Entry entry, float time) {
        float ratio = entry.reserve(time);
        if (ratio >= 1) return;
        int left = center - width / 2;
        g.fill(left - 1, y - 1, left + width + 1, y + 2, 0xAA000000);
        g.fill(left, y, left + Math.round(width * ratio), y + 1, ratio < .2f ? 0xFF5A6B80 : 0xFF6CC8FF);
    }

    private static void bar(GuiGraphics g, int center, int y, int width, Entry entry, float time) {
        int half = width / 2;
        g.fill(center - half - 1, y - 1, center + half + 1, y + 4, 0xAA000000);
        g.fill(center - half, y, center + half, y + 3, 0xFF1C1A20);
        if (entry.broken) {
            // Brise-garde : la barre eclatee clignote, blanc et or.
            int color = (int) (time * 2) % 2 == 0 ? 0xFFFFF3D6 : 0xFFE8A93A;
            g.fill(center - half, y, center + half, y + 3, color);
            Component label = Component.translatable("combat.blackclover.posture_broken");
            var font = Minecraft.getInstance().font;
            g.drawString(font, label, center - font.width(label) / 2, y - 10, color, true);
            return;
        }
        int fill = Math.round(half * entry.ratio);
        if (fill <= 0) return;
        float danger = Mth.clamp((entry.ratio - .5f) / .5f, 0, 1);
        int r = 240;
        int gr = (int) Mth.lerp(danger, 170, 50);
        int b = (int) Mth.lerp(danger, 60, 30);
        if (entry.ratio > .8f) {
            float pulse = .75f + .25f * Mth.sin(time * 1.2f);
            gr = (int) (gr * pulse);
            r = (int) (r * pulse + 15);
        }
        int color = 0xFF000000 | Math.min(255, r) << 16 | gr << 8 | b;
        g.fill(center - half, y, center - half + fill, y + 3, color);
        g.fill(center + half - fill, y, center + half, y + 3, color);
        g.fill(center - 1, y - 1, center + 1, y + 4, 0xFFFFFFFF);
    }

    /** Parades parfaites enchainees : un losange par parade de la serie. */
    private static void pips(GuiGraphics g, int center, int y, int streak) {
        if (streak <= 0) return;
        int spacing = 7;
        int start = center - (streak - 1) * spacing / 2;
        for (int i = 0; i < streak; i++) {
            int x = start + i * spacing;
            g.fill(x - 1, y, x + 2, y + 3, 0xFF8FE3FF);
            g.fill(x, y - 1, x + 1, y + 4, 0xFF8FE3FF);
        }
    }

    private static final class Entry {
        private float ratio;
        private boolean broken;
        private int streak;
        private long updated;

        private float reserve = 1;
        private long reserveAt;
        private int recharge = 1;
        private long dodgedAt = -100;

        private float reserve(float time) { return Mth.clamp(reserve + (time - reserveAt) / recharge, 0, 1); }

        private boolean postured() { return ratio > .005f || broken; }

        private boolean visible(float time) { return postured() || streak > 0 || reserve(time) < 1; }
    }
}
