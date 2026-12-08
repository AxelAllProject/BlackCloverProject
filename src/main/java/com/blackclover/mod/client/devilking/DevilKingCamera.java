package com.blackclover.mod.client.devilking;

import com.blackclover.mod.BlackClover;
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

import java.lang.reflect.Method;

import static com.blackclover.mod.magic.gravity.DevilKingTimeline.*;

/**
 * Camera de la Gravite du Roi demon, pour le joueur qui incarne Lucifero : huit plans scriptes enchaines en coupes
 * franches du relachement jusqu'a {@code RELEASE}, puis retour en fondu a sa vue (docs/gameplay/LUCIFERO.md,
 * section 4) :
 * <ol>
 *     <li>montee : plan bas, de face, en contre-plongee, ailes ouvertes sur le ciel du crepuscule ;</li>
 *     <li>index leve : plan serre sur la main levee, de trois quarts bas (1:05) ;</li>
 *     <li>singularite : plan large presque horizontal, la sphere nait tres haut au-dessus de la zone ;</li>
 *     <li>arrachement : plan lateral qui tourne lentement, les pans montent en spirale ;</li>
 *     <li>tension : par-dessus l'epaule de Lucifero, la sphere au fond ;</li>
 *     <li>chute : coupe franche au ras du sol pres du point d'impact ;</li>
 *     <li>impact : plan large qui recule ;</li>
 *     <li>bilan : plan aerien qui s'eleve au-dessus du cratere (1:07), puis Lucifero qui redescend, de dos.</li>
 * </ol>
 *
 * <p>Purement visuel : la position du joueur, ses collisions et le serveur ne voient rien de ces plans. Accroupi
 * rend la camera ; {@code cinematicCamera = false} coupe les plans. Mecanique (position et orientation par
 * reflexion, troisieme personne) : celle de {@link JudgmentCamera}, voir GUIDE_01, section 4.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DevilKingCamera {
    private static final Method SET_POSITION = findSetPosition();
    private static final Method SET_ROTATION = findSetRotation();
    private static float weight, weightO;
    private static CameraType saved;
    private static long skippedSeed = Long.MIN_VALUE;

    private DevilKingCamera() {}

    private record Shot(Vec3 position, Vec3 target, float fov, float roll) {}

    /** Poids du plan scripte, 0 (vue du joueur) a 1 (plan scripte). */
    public static float weight(float partial) { return Mth.lerp(partial, weightO, weight); }

    /** Une autre camera d'ultime a deja la main : la premiere arrivee la garde. */
    private static boolean other(float partial) {
        return JudgmentCamera.weight(partial) > 0 || DimensionCamera.weight(partial) > 0;
    }

    static void reset() {
        weight = weightO = 0;
        restore();
        skippedSeed = Long.MIN_VALUE;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        DevilKingClient.Active active = DevilKingClient.mine();
        weightO = weight;
        boolean enabled = active != null && BCConfig.CINEMATIC_CAMERA.get() && active.packet.seed() != skippedSeed && !other(0);
        if (enabled && mc.options.keyShift.isDown() && active.age > 4 && active.age < RELEASE) {
            skippedSeed = active.packet.seed();
            enabled = false;
        }
        if (!enabled || active.age >= RELEASE) {
            weight = Math.max(0, weight - .12f);
            if (weight == 0) restore();
            return;
        }
        if (saved == null) {
            saved = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        weight = 1;
        face(mc, active);
    }

    /** Le joueur regarde la zone pendant les plans : la vue reprise ensuite est deja cadree sur le cratere. */
    private static void face(Minecraft mc, DevilKingClient.Active active) {
        var player = mc.player;
        if (player == null) return;
        Vec3 look = active.target().subtract(player.getEyePosition());
        float yaw = yaw(look);
        float pitch = Mth.clamp(pitch(look), -30, 70);
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
    }

    private static void restore() {
        if (saved != null) Minecraft.getInstance().options.setCameraType(saved);
        saved = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick();
        float w = weight(partial);
        DevilKingClient.Active active = DevilKingClient.mine();
        if (w <= 0 || active == null || SET_POSITION == null || other(partial)) return;
        Shot shot = shot(active, active.time(partial), partial);
        Camera camera = event.getCamera();
        Vec3 position = camera.getPosition().lerp(shot.position, w);
        Vec3 look = shot.target.subtract(shot.position);
        event.setYaw(event.getYaw() + Mth.wrapDegrees(yaw(look) - event.getYaw()) * w);
        event.setPitch(Mth.lerp(w, event.getPitch(), pitch(look)));
        event.setRoll(Mth.lerp(w, event.getRoll(), shot.roll));
        try {
            SET_POSITION.invoke(camera, position);
            if (SET_ROTATION != null) SET_ROTATION.invoke(camera, event.getYaw(), event.getPitch());
        } catch (ReflectiveOperationException failure) {
            BlackClover.LOGGER.warn("Camera de la Gravite du Roi demon indisponible", failure);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        float partial = (float) event.getPartialTick();
        float w = weight(partial);
        DevilKingClient.Active active = DevilKingClient.mine();
        if (w <= 0 || active == null || other(partial)) return;
        event.setFOV(Mth.lerp(w, event.getFOV(), shot(active, active.time(partial), partial).fov));
    }

    private static Shot shot(DevilKingClient.Active active, float t, float partial) {
        Vec3 p = active.casterPosition(partial);
        Vec3 ground = active.origin();
        Vec3 a = active.target();
        Vec3 d = active.heading;
        Vec3 right = new Vec3(-d.z, 0, d.x);
        double c = Math.max(.3, active.scale());
        double reach = CRATER_RADIUS * c;
        Vec3 sphere = active.sphere(t);
        double radius = Math.max(2, singularityRadius(Math.max(t, TENSION - 10), active.scale()));
        Shot shot;
        boolean close = false;
        if (t < FINGER) {
            // Montee : de face, en legere contre-plongee, plan rapproche qui le suit (1:21 et 2:07 de la reference) ;
            // l'horizon reste dans le bas du cadre, les ailes s'ouvrent sur les nuages du crepuscule.
            float k = (float) smooth(ramp(t, RISE, FINGER));
            Vec3 at = p.add(d.scale(Mth.lerp(k, 6.5, 7.5))).add(right.scale(Mth.lerp(k, -1.8, -1.2)));
            at = new Vec3(at.x, Math.max(ground.y + .8, p.y - Mth.lerp(k, 1.2, 2.2)), at.z);
            shot = new Shot(at, p.add(0, Mth.lerp(k, 1.5, 1.7), 0), Mth.lerp(k, 62, 54), Mth.lerp(k, 2, 0));
            close = true;
        } else if (t < SINGULARITY) {
            // Index leve : plan serre sur la main droite, de trois quarts bas ; le visage reste a distance.
            float k = (float) smooth(ramp(t, FINGER, SINGULARITY));
            Vec3 hand = p.add(0, 2.35, 0).add(right.scale(.45)).add(d.scale(.25));
            Vec3 at = p.add(d.scale(Mth.lerp(k, 4.6, 4.1))).add(right.scale(Mth.lerp(k, 2.6, 2.2))).add(0, Mth.lerp(k, .9, 1.2), 0);
            shot = new Shot(at, hand, Mth.lerp(k, 46, 40), Mth.lerp(k, -3, -1));
            close = true;
        } else if (t < TEAR) {
            // Singularite : plan large presque horizontal, la sphere tres haut au-dessus de la zone.
            float k = (float) smooth(ramp(t, SINGULARITY, TEAR));
            Vec3 at = a.subtract(d.scale(reach * Mth.lerp(k, .95, .85))).add(right.scale(reach * .55)).add(0, 10 * c, 0);
            shot = new Shot(at, a.add(0, SINGULARITY_HEIGHT * c * Mth.lerp(k, .5, .55), 0), Mth.lerp(k, 72, 68), 0);
        } else if (t < TENSION) {
            // Arrachement : plan lateral qui tourne lentement autour de la zone ; les pans montent en spirale.
            float k = (float) smooth(ramp(t, TEAR, TENSION));
            Vec3 around = rotate(right, Mth.lerp(k, -15, 40)).scale(reach * 1.15);
            Vec3 at = a.add(around).add(0, Mth.lerp(k, 12, 20) * c, 0);
            shot = new Shot(at, a.add(0, SINGULARITY_HEIGHT * c * .55, 0), 72, 0);
        } else if (t < FALL) {
            // Tension : par-dessus l'epaule de Lucifero, la sphere au fond du cadre.
            float k = (float) smooth(ramp(t, TENSION, FALL));
            Vec3 toward = sphere.subtract(p).normalize();
            Vec3 side = new Vec3(-toward.z, 0, toward.x).normalize();
            Vec3 at = p.subtract(toward.scale(Mth.lerp(k, 5.2, 4.4))).add(side.scale(1.6)).add(0, Mth.lerp(k, 2.4, 2.2), 0);
            shot = new Shot(at, sphere, Mth.lerp(k, 62, 56), 0);
            close = true;
        } else if (t < IMPACT + 3) {
            // Chute : coupe franche au ras du sol, la sphere s'ecrase devant nous.
            Vec3 at = a.subtract(d.scale(radius * 3.2 + 10 * c)).add(right.scale(radius * 1.5)).add(0, 2.5 * c + 1, 0);
            shot = new Shot(at, a.add(0, radius * 1.2, 0), 78, 0);
        } else if (t < REVIEW) {
            // Impact : plan large qui recule et monte, l'onde de choc file vers nous.
            float k = (float) smooth(ramp(t, IMPACT + 3, REVIEW));
            Vec3 at = a.subtract(d.scale(reach * Mth.lerp(k, .9, 1.5))).add(right.scale(reach * Mth.lerp(k, .5, .7)))
                    .add(0, Mth.lerp(k, 8, 40) * c, 0);
            shot = new Shot(at, a.add(0, Mth.lerp(k, 4, 0) * c, 0), Mth.lerp(k, 76, 70), 0);
        } else if (t < DESCEND) {
            // Bilan : plan aerien qui s'eleve au-dessus du cratere en terrasses, en tournant lentement.
            float k = (float) smooth(ramp(t, REVIEW, DESCEND));
            Vec3 around = rotate(d.scale(-1), Mth.lerp(k, -10, 35)).scale(reach * Mth.lerp(k, .7, .45));
            Vec3 at = a.add(around).add(0, reach * Mth.lerp(k, 1.1, 1.6), 0);
            shot = new Shot(at, a, Mth.lerp(k, 70, 74), 0);
        } else {
            // Lucifero redescend : de dos, le cratere au loin.
            float k = (float) smooth(ramp(t, DESCEND, RELEASE));
            Vec3 at = p.subtract(d.scale(Mth.lerp(k, 6, 4.4))).add(right.scale(1.8)).add(0, Mth.lerp(k, 3.2, 2.3), 0);
            shot = new Shot(at, a.add(0, -4 * c, 0), Mth.lerp(k, 66, 62), 0);
            close = true;
        }
        return new Shot(aboveGround(shot.position, !close), shot.target, shot.fov, shot.roll);
    }

    /** Une camera dans une colline ou sous une canopee ne montre rien : on la remonte au-dessus du relief voisin. */
    private static Vec3 aboveGround(Vec3 position, boolean canopy) {
        var level = Minecraft.getInstance().level;
        if (level == null) return position;
        int ground = Integer.MIN_VALUE;
        for (int dx = -3; dx <= 3; dx += 3) {
            for (int dz = -3; dz <= 3; dz += 3) {
                int x = Mth.floor(position.x) + dx, z = Mth.floor(position.z) + dz;
                int y = canopy ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) : DevilKingClient.surface(level, x, z) + 1;
                ground = Math.max(ground, y);
            }
        }
        return position.y < ground + 1.2 ? new Vec3(position.x, ground + 1.2, position.z) : position;
    }

    private static Vec3 rotate(Vec3 v, float degrees) {
        double r = Math.toRadians(degrees);
        double cos = Math.cos(r), sin = Math.sin(r);
        return new Vec3(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos);
    }

    static float yaw(Vec3 look) {
        return (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90;
    }

    static float pitch(Vec3 look) {
        return (float) -(Mth.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)) * Mth.RAD_TO_DEG);
    }

    /** Camera.setRotation(float, float) (m_90572_), cherchee par son nom : voir JudgmentCamera. */
    private static Method findSetRotation() {
        try {
            return net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(Camera.class, "m_90572_", float.class, float.class);
        } catch (RuntimeException failure) {
            BlackClover.LOGGER.warn("Camera.setRotation introuvable : effets de la Gravite du Roi demon orientes sur le joueur", failure);
            return null;
        }
    }

    /** Camera.setPosition(Vec3) est protegee ; elle est la seule methode a prendre un unique Vec3. */
    private static Method findSetPosition() {
        for (Method method : Camera.class.getDeclaredMethods()) {
            var types = method.getParameterTypes();
            if (types.length == 1 && types[0] == Vec3.class && method.getReturnType() == void.class) {
                method.setAccessible(true);
                return method;
            }
        }
        BlackClover.LOGGER.warn("Camera.setPosition introuvable : plans de la Gravite du Roi demon desactives");
        return null;
    }
}
