package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.network.FormPacket;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Formes prises par les etres en vue, joueurs et PNJ (remplie par {@link FormPacket}). */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ClientForms {
    /** Sans nouvelles du serveur passe ce delai apres son terme, une forme s'efface seule. */
    private static final int GRACE = 40;
    private static final Int2ObjectOpenHashMap<Taken> TAKEN = new Int2ObjectOpenHashMap<>();
    private static long clock;

    private record Taken(Form form, long until) {}

    private ClientForms() {}

    public static void set(FormPacket packet) {
        Form form = packet.form() == null ? null : Forms.get(packet.form());
        if (form == null) TAKEN.remove(packet.entityId());
        else TAKEN.put(packet.entityId(), new Taken(form, packet.remaining() < 0 ? -1 : clock + packet.remaining()));
    }

    /** Forme en cours de cet etre, ou null. */
    public static Form active(int entityId) {
        Taken taken = TAKEN.get(entityId);
        return taken == null ? null : taken.form;
    }

    /** Modele Blockbench de la forme en cours, sinon celui du corps de base. */
    public static String model(int entityId, String base) {
        Form form = active(entityId);
        return form == null || form.model() == null ? base : form.model();
    }

    /** Part de la duree qui reste, de 0 a 1 ; 1 pour une forme sans limite. */
    public static float left(int entityId, float partialTick) {
        Taken taken = TAKEN.get(entityId);
        if (taken == null) return 0;
        return taken.until < 0 ? 1 : Math.max(0, Math.min(1, (taken.until - clock - partialTick) / taken.form.duration()));
    }

    /** Ticks restants ; -1 sans limite. */
    public static int remaining(int entityId) {
        Taken taken = TAKEN.get(entityId);
        return taken == null ? 0 : taken.until < 0 ? -1 : (int) Math.max(0, taken.until - clock);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TAKEN.clear();
            return;
        }
        if (!mc.isPaused()) clock++;
        TAKEN.values().removeIf(taken -> taken.until >= 0 && clock > taken.until + GRACE);
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) { TAKEN.clear(); }
}
