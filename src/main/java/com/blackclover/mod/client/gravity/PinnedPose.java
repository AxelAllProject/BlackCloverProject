package com.blackclover.mod.client.gravity;

import com.blackclover.mod.BlackClover;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Etres plaques au sol par le champ de Lucifero (forme {@code PIN} du {@code GravityFxPacket}) : leur rendu est
 * couche face contre terre, dans le sens ou ils regardaient, quel que soit leur modele (vanilla ou GeckoLib). Le
 * serveur renouvelle la pose a chaque impulsion du champ ; sans renouvellement, l'etre se releve en quelques ticks.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class PinnedPose {
    /** Ticks pour passer debout -> couche, et l'inverse. */
    private static final float FALL = 4, RISE = 8;
    private static final Map<Integer, Pinned> PINNED = new HashMap<>();
    private static long clock;

    private PinnedPose() {}

    private static final class Pinned {
        final long since;
        long until;

        Pinned(long since, long until) {
            this.since = since;
            this.until = until;
        }
    }

    public static void pin(int entityId, int ticks) {
        Pinned pinned = PINNED.get(entityId);
        long until = clock + Math.max(1, ticks);
        if (pinned == null || clock > pinned.until + RISE) PINNED.put(entityId, new Pinned(clock, until));
        else pinned.until = Math.max(pinned.until, until);
    }

    /** Part de la bascule au sol, de 0 (debout) a 1 (couche). */
    public static float amount(int entityId, float partialTick) {
        Pinned pinned = PINNED.get(entityId);
        if (pinned == null) return 0;
        float now = clock + partialTick;
        float down = Mth.clamp((now - pinned.since) / FALL, 0, 1);
        float up = Mth.clamp((now - pinned.until) / RISE, 0, 1);
        float t = down * (1 - up);
        return t * t * (3 - 2 * t);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        float amount = amount(entity.getId(), event.getPartialTick());
        if (amount <= 0 || event.isCanceled()) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        float yaw = Mth.rotLerp(event.getPartialTick(), entity.yBodyRotO, entity.yBodyRot);
        // Bascule autour de l'axe horizontal perpendiculaire au regard : la tete part en avant, le visage vers le sol.
        // Le corps est releve de la moitie de son epaisseur pour rester pose sur le sol, pas enfonce dedans.
        pose.translate(0, entity.getBbWidth() * .45f * amount, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(90 * amount));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        MARKED.put(entity.getId(), Boolean.TRUE);
    }

    /** Etres dont {@link #pre} a pousse une matrice : {@link #post} la retire, meme si le rendu a ete annule apres. */
    private static final Map<Integer, Boolean> MARKED = new HashMap<>();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void post(RenderLivingEvent.Post<?, ?> event) {
        if (MARKED.remove(event.getEntity().getId()) != null) event.getPoseStack().popPose();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PINNED.clear();
            return;
        }
        if (mc.isPaused()) return;
        clock++;
        PINNED.values().removeIf(pinned -> clock > pinned.until + RISE);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        PINNED.clear();
        MARKED.clear();
    }
}
