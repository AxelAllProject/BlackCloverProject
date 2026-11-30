package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Suivi client des deplacements rapides : il alimente les images remanentes des dashs et le flou radial.
 *
 * <p>Purement client et sans etat serveur : le dash est deduit de la distance parcourue sur les trois
 * derniers ticks, ce qui absorbe le lissage d'interpolation des entites distantes. Les positions et les
 * rotations de chaque tick sont conservees pour pouvoir rejouer les poses de t-3 et t-6 ticks.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DashFx {
    /** Retards des deux images remanentes, en ticks. */
    public static final int FIRST_LAG = 3;
    public static final int SECOND_LAG = 6;
    private static final int HISTORY = SECOND_LAG + 2;
    private static final int FADE_TICKS = 3;
    private static final int TRACKED_LIMIT = 48;
    private static final double TRACK_RANGE = 42;
    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    private static float blur;
    private static float blurBefore;

    private DashFx() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        Entity camera = mc.getCameraEntity();
        boolean wanted = BCConfig.DASH_AFTERIMAGES.get() || BCConfig.DASH_BLUR.get() > 0;
        if (camera == null || !wanted) {
            clear();
            return;
        }
        long now = mc.level.getGameTime();
        double threshold = BCConfig.DASH_FX_SPEED.get();
        double rangeSqr = TRACK_RANGE * TRACK_RANGE;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living.isSpectator()) continue;
            if (living != camera && living.distanceToSqr(camera) > rangeSqr) continue;
            Trail trail = TRAILS.get(living.getId());
            if (trail == null) {
                if (TRAILS.size() >= TRACKED_LIMIT) continue;
                trail = new Trail();
                TRAILS.put(living.getId(), trail);
            }
            trail.push(now, living, threshold);
        }
        TRAILS.values().removeIf(trail -> trail.last < now);
        blurBefore = blur;
        float target = dashing(camera) ? 1 : 0;
        blur = Mth.lerp(target > blur ? .6f : .25f, blur, target);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void clear() {
        TRAILS.clear();
        blur = 0;
        blurBefore = 0;
    }

    private static boolean dashing(Entity entity) {
        Trail trail = TRAILS.get(entity.getId());
        return trail != null && trail.fade > 0;
    }

    /** Opacite de la premiere image remanente, 0 quand l'entite ne laisse pas de trainee. */
    public static float afterimageAlpha(LivingEntity entity) {
        if (!BCConfig.DASH_AFTERIMAGES.get()) return 0;
        Trail trail = TRAILS.get(entity.getId());
        if (trail == null || trail.fade <= 0) return 0;
        return (float) (BCConfig.DASH_AFTERIMAGE_ALPHA.get() * trail.fade / FADE_TICKS);
    }

    /** Pose enregistree {@code lag} ticks plus tot, ou {@code null} si l'historique est trop court. */
    public static Snapshot ghost(LivingEntity entity, int lag) {
        Trail trail = TRAILS.get(entity.getId());
        return trail == null ? null : trail.at(lag);
    }

    /**
     * Flou radial pendant le dash de la camera : un degrade de bordure qui se resserre vers le centre.
     * Approximation d'un flou de zoom, sans passe de post-traitement ni nouveau shader.
     */
    public static void renderBlur(GuiGraphics graphics, float partialTick, int width, int height) {
        double intensity = BCConfig.DASH_BLUR.get();
        if (intensity <= 0) return;
        float ramp = Mth.lerp(Mth.clamp(partialTick, 0, 1), blurBefore, blur);
        if (ramp <= .02f) return;
        int bands = 12;
        float depth = Math.min(width, height) * .34f;
        for (int i = 0; i < bands; i++) {
            float outer = 1 - (float) i / bands;
            int alpha = (int) (ramp * intensity * 95 * outer * outer);
            if (alpha <= 0) continue;
            int color = (Math.min(255, alpha) << 24) | 0xE8F2FF;
            int band = Math.max(1, (int) (depth / bands));
            int top = (int) (depth * i / bands);
            graphics.fill(0, top, width, top + band, color);
            graphics.fill(0, height - top - band, width, height - top, color);
            int side = (int) (depth * i / bands);
            graphics.fill(side, 0, side + band, height, color);
            graphics.fill(width - side - band, 0, width - side, height, color);
        }
    }

    /**
     * Position, orientation et pose d'une entite a un tick donne. {@code pose} est celle du modele de combat
     * (six os, rotation puis position), absente pour les entites qui n'en ont pas.
     */
    public record Snapshot(double x, double y, double z, float bodyYaw, float headYaw, float pitch, float[] pose) {}

    private static final class Trail {
        private final Snapshot[] frames = new Snapshot[HISTORY];
        private long last = Long.MIN_VALUE;
        private int head = -1;
        private int filled;
        private int fade;

        private void push(long tick, LivingEntity entity, double threshold) {
            last = tick;
            head = (head + 1) % HISTORY;
            float[] pose = CombatClient.lastPose(entity);
            frames[head] = new Snapshot(entity.getX(), entity.getY(), entity.getZ(),
                    entity.yBodyRot, entity.yHeadRot, entity.getXRot(), pose == null ? null : pose.clone());
            if (filled < HISTORY) filled++;
            Snapshot past = at(FIRST_LAG);
            Snapshot current = frames[head];
            boolean fast = past != null
                    && Math.hypot(current.x - past.x, current.z - past.z) >= threshold * FIRST_LAG;
            fade = fast ? FADE_TICKS : Math.max(0, fade - 1);
        }

        private Snapshot at(int lag) {
            if (head < 0 || lag >= filled) return null;
            return frames[(head - lag + HISTORY) % HISTORY];
        }
    }
}
