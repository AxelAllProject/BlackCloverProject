package com.blackclover.mod.client.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.devilking.DevilKingCamera;
import com.blackclover.mod.client.dimension.DimensionCamera;
import com.blackclover.mod.client.judgment.JudgmentCamera;
import com.blackclover.mod.config.BCConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;

import static com.blackclover.mod.magic.shadow.FourDevilsTimeline.*;

/**
 * Plans de l'Union des quatre demons, pour le joueur qui incarne Nacht : l'ombre qui s'etale, vue de haut ; les quatre
 * betes dressees, au large ; leur plongee ; la forme nee de l'ombre ; la taille, vue de dos ; la tranchee vue du ciel.
 * Purement visuel ; accroupi rend la vue, {@code cinematicCamera = false} coupe les plans (GUIDE_01, section 4).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class FourDevilsCamera {
    private static final Method SET_POSITION = positionSetter();
    private static final Method SET_ROTATION = rotationSetter();
    private static final int REVEAL_END = SWORD + 6;
    private static float weight, weightO;
    private static CameraType saved;
    private static FourDevilsClient.Active skipped;

    private FourDevilsCamera() {}

    private record Shot(Vec3 position, Vec3 target, float fov) {}

    public static float weight(float partial) { return Mth.lerp(partial, weightO, weight); }

    private static boolean other(float partial) {
        return JudgmentCamera.weight(partial) > 0 || DimensionCamera.weight(partial) > 0 || DevilKingCamera.weight(partial) > 0;
    }

    static void reset() {
        weight = weightO = 0;
        skipped = null;
        restore();
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        var active = FourDevilsClient.mine();
        weightO = weight;
        boolean enabled = active != null && BCConfig.CINEMATIC_CAMERA.get() && active != skipped && active.age < RELEASE && !other(0);
        if (enabled && mc.options.keyShift.isDown() && active.age > 4) {
            skipped = active;
            enabled = false;
        }
        if (!enabled) {
            weight = Math.max(0, weight - .12f);
            if (weight == 0) restore();
            return;
        }
        if (saved == null) {
            saved = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        weight = 1;
        if (mc.player == null) return;
        // Il regarde l'axe du coup : sa vue est deja cadree sur la tranchee quand il la reprend.
        mc.player.setYRot(active.packet.yaw());
        mc.player.setXRot(0);
        mc.player.yRotO = active.packet.yaw();
        mc.player.xRotO = 0;
        mc.player.yBodyRot = mc.player.yBodyRotO = active.packet.yaw();
    }

    private static void restore() {
        if (saved != null) Minecraft.getInstance().options.setCameraType(saved);
        saved = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick(), w = weight(partial);
        var active = FourDevilsClient.mine();
        if (w <= 0 || active == null || SET_POSITION == null || other(partial)) return;
        Shot shot = shot(active, active.time(partial));
        Camera camera = event.getCamera();
        Vec3 look = shot.target.subtract(shot.position);
        float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90;
        float pitch = (float) -(Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG);
        Vec3 position = camera.getPosition().lerp(shot.position, w);
        event.setYaw(event.getYaw() + Mth.wrapDegrees(yaw - event.getYaw()) * w);
        event.setPitch(Mth.lerp(w, event.getPitch(), pitch));
        try {
            SET_POSITION.invoke(camera, position);
            if (SET_ROTATION != null) SET_ROTATION.invoke(camera, event.getYaw(), event.getPitch());
        } catch (ReflectiveOperationException failure) {
            BlackClover.LOGGER.warn("Camera de l'Union des quatre demons indisponible", failure);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        float partial = (float) event.getPartialTick(), w = weight(partial);
        var active = FourDevilsClient.mine();
        if (w > 0 && active != null && !other(partial)) event.setFOV(Mth.lerp(w, event.getFOV(), shot(active, active.time(partial)).fov));
    }

    private static Shot shot(FourDevilsClient.Active active, float t) {
        Vec3 o = active.origin, d = active.heading, right = active.side;
        Vec3 at, target;
        float fov;
        boolean close = false;
        if (t < RISE) {
            // L'ombre s'etale : vue plongeante qui s'eleve derriere lui.
            float k = smooth(t, 0, RISE);
            at = o.subtract(d.scale(Mth.lerp(k, 7, 16))).add(0, Mth.lerp(k, 4, 15), 0);
            target = o.add(d.scale(Mth.lerp(k, 3, 8)));
            fov = Mth.lerp(k, 62, 72);
        } else if (t < PLUNGE) {
            // Les quatre betes se dressent autour de lui : plan large et bas, qui avance lentement.
            float k = smooth(t, RISE, PLUNGE);
            at = o.subtract(d.scale(Mth.lerp(k, 46, 38))).add(right.scale(Mth.lerp(k, 4, -4))).add(0, Mth.lerp(k, 5, 9), 0);
            target = o.add(0, Mth.lerp(k, 8, 12), 0);
            fov = 74;
        } else if (t < MERGE) {
            // Elles plongent sur lui : de trois quarts face, en hauteur.
            float k = smooth(t, PLUNGE, MERGE);
            // Hors du cercle des betes (une vingtaine de blocs) : elles passent devant la camera sans la traverser.
            at = o.add(d.scale(Mth.lerp(k, 40, 30))).add(right.scale(16)).add(0, Mth.lerp(k, 24, 15), 0);
            target = o.add(0, Mth.lerp(k, 9, 3), 0);
            fov = Mth.lerp(k, 74, 60);
        } else if (t < REVEAL_END) {
            // La forme sort de l'ombre : de trois quarts, en legere contre-plongee.
            float k = smooth(t, MERGE, REVEAL_END);
            at = o.add(d.scale(Mth.lerp(k, 7.5, 5.6))).add(right.scale(-2.6)).add(0, Mth.lerp(k, .7, 1.1), 0);
            target = o.add(0, 1.5, 0);
            fov = Mth.lerp(k, 60, 54);
            close = true;
        } else if (t < SLASH + FLIGHT) {
            // L'epee armee puis la taille : de dos, la camera recule avec le coup et regarde la lame filer.
            float k = smooth(t, REVEAL_END, SLASH), away = smooth(t, SLASH, SLASH + FLIGHT);
            at = o.subtract(d.scale(Mth.lerp(k, 6, 4.8) + 5 * away)).add(right.scale(1.6)).add(0, Mth.lerp(k, 2.2, 2.6) + 4 * away, 0);
            target = o.add(d.scale(12 + 20 * away)).add(0, 1.2, 0);
            fov = Mth.lerp(away, Mth.lerp(k, 62, 58), 80);
            close = true;
        } else {
            // Bilan : vue du ciel, la tranchee et tout ce que la lame a rase.
            float k = smooth(t, SLASH + FLIGHT, RELEASE);
            at = o.subtract(d.scale(Mth.lerp(k, 16, 22))).add(right.scale(Mth.lerp(k, 10, 22))).add(0, Mth.lerp(k, 26, 46), 0);
            target = o.add(d.scale(42));
            fov = 72;
        }
        return new Shot(aboveGround(at, close), target, fov);
    }

    private static float smooth(float t, float from, float to) {
        float k = Mth.clamp((t - from) / (to - from), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Remonte au-dessus du relief voisin ; un plan serre reste pres du sol, meme sous les arbres. */
    private static Vec3 aboveGround(Vec3 position, boolean close) {
        var level = Minecraft.getInstance().level;
        if (level == null) return position;
        if (close) {
            var cursor = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int step = 0; step < 6; step++) {
                cursor.set(Mth.floor(position.x), Mth.floor(position.y - .3), Mth.floor(position.z));
                if (level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return position;
                position = new Vec3(position.x, cursor.getY() + 1.4, position.z);
            }
            return position;
        }
        int ground = Integer.MIN_VALUE;
        for (int dx = -3; dx <= 3; dx += 3) {
            for (int dz = -3; dz <= 3; dz += 3) {
                ground = Math.max(ground, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(position.x) + dx, Mth.floor(position.z) + dz));
            }
        }
        return position.y < ground + 1.2 ? new Vec3(position.x, ground + 1.2, position.z) : position;
    }

    /** Camera.setRotation(float, float), cherchee par son nom : voir JudgmentCamera. */
    private static Method rotationSetter() {
        try {
            return ObfuscationReflectionHelper.findMethod(Camera.class, "m_90572_", float.class, float.class);
        } catch (RuntimeException failure) {
            BlackClover.LOGGER.warn("Camera.setRotation introuvable : effets orientes sur le joueur", failure);
            return null;
        }
    }

    /** Camera.setPosition(Vec3) est protegee ; elle est la seule methode a prendre un unique Vec3. */
    private static Method positionSetter() {
        for (Method method : Camera.class.getDeclaredMethods()) {
            var types = method.getParameterTypes();
            if (types.length == 1 && types[0] == Vec3.class && method.getReturnType() == void.class) {
                method.setAccessible(true);
                return method;
            }
        }
        BlackClover.LOGGER.warn("Camera.setPosition introuvable : plans de l'Union des quatre demons desactives");
        return null;
    }
}
