package com.blackclover.mod.client.dimension;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.judgment.JudgmentCamera;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.dark.DimensionTimeline;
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

import static com.blackclover.mod.magic.dark.DimensionTimeline.*;

/**
 * Camera de la Taillade dimensionnelle, pour Yami seul : onze plans scriptes enchaines en coupes franches, du
 * relachement jusqu'a {@code RELEASE}, puis retour en fondu a sa vue. Ils suivent l'episode de reference :
 * epaule, ciel qui se dechire, sabre leve en contre-plongee, gros plan sur la lame qui se voile, aura au plus
 * haut, coup de sabre juste derriere Yami, sphere qui se fend, coupe qui file vue du ciel, cible tranchee, bilan
 * aerien, et Yami qui se detourne.
 *
 * <p>Purement visuel : la position du joueur, ses collisions et le serveur ne voient rien de ces plans. Accroupi
 * rend la camera ; {@code cinematicCamera = false} coupe les plans. La mecanique (position et orientation par
 * reflexion, vue de troisieme personne) est celle de {@link JudgmentCamera} : voir GUIDE_01, section 4.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DimensionCamera {
    private static final Method SET_POSITION = findSetPosition();
    private static final Method SET_ROTATION = findSetRotation();
    private static float weight, weightO;
    private static CameraType saved;
    private static long skippedSeed = Long.MIN_VALUE;

    private DimensionCamera() {}

    private record Shot(Vec3 position, Vec3 target, float fov, float roll) {}

    /** Poids du plan scripte, 0 (vue du joueur) a 1 (plan scripte). */
    public static float weight(float partial) { return Mth.lerp(partial, weightO, weight); }

    static void reset() {
        weight = weightO = 0;
        restore();
        skippedSeed = Long.MIN_VALUE;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        DimensionClient.Active active = DimensionClient.mine();
        weightO = weight;
        boolean enabled = active != null && BCConfig.CINEMATIC_CAMERA.get() && active.packet.seed() != skippedSeed;
        if (enabled && mc.options.keyShift.isDown() && active.age < RELEASE) {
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

    /** Le joueur regarde la cible pendant les plans : la vue reprise ensuite est deja cadree sur la tranchee. */
    private static void face(Minecraft mc, DimensionClient.Active active) {
        var player = mc.player;
        if (player == null) return;
        Vec3 look = active.along(Math.min(active.length, active.distance + 6)).add(0, 1, 0).subtract(player.getEyePosition());
        float yaw = yaw(look);
        float pitch = Mth.clamp(pitch(look) + 4, -40, 60);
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
        DimensionClient.Active active = DimensionClient.mine();
        // Les Fleches du jugement ont leur propre camera : la premiere arrivee garde la main.
        if (w <= 0 || active == null || SET_POSITION == null || JudgmentCamera.weight(partial) > 0) return;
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
            BlackClover.LOGGER.warn("Camera de la Taillade indisponible", failure);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        float partial = (float) event.getPartialTick();
        float w = weight(partial);
        DimensionClient.Active active = DimensionClient.mine();
        if (w <= 0 || active == null || JudgmentCamera.weight(partial) > 0) return;
        event.setFOV(Mth.lerp(w, event.getFOV(), shot(active, active.time(partial), partial).fov));
    }

    private static Shot shot(DimensionClient.Active active, float t, float partial) {
        Vec3 p = active.casterPosition(partial);
        Vec3 a = active.targetPosition(partial);
        Vec3 d = active.heading;
        Vec3 s = new Vec3(-d.z, 0, d.x);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 sphere = DimensionTimeline.sphereCenter(active.origin(), active.aim());
        Shot shot;
        if (t < TEARS) {
            // Main sur la poignee : par-dessus l'epaule, la cible au loin ; lent rapprochement.
            float k = (float) smooth(ramp(t, GRIP, TEARS));
            Vec3 at = p.add(d.scale(-Mth.lerp(k, 3.6, 2.9))).add(s.scale(Mth.lerp(k, 1.5, 1.2))).add(0, Mth.lerp(k, 1.9, 1.7), 0);
            shot = new Shot(at, a.add(0, 1.4, 0), Mth.lerp(k, 62, 56), 0);
        } else if (t < RAISE) {
            // Le ciel se dechire : plan large de cote, en contre-plongee, Yami en bas du cadre.
            float k = (float) smooth(ramp(t, TEARS, RAISE));
            Vec3 mid = p.lerp(a, .35);
            Vec3 at = mid.add(s.scale(Mth.lerp(k, 15, 13))).add(d.scale(-Mth.lerp(k, 9, 7))).add(0, 1.6, 0);
            Vec3 sky = p.lerp(a, .6).add(0, Mth.lerp(k, 12, 17), 0);
            shot = new Shot(at, sky, Mth.lerp(k, 82, 78), Mth.lerp(k, -3, 0));
        } else if (t < GATHER) {
            // Le sabre se leve lentement : contre-plongee de trois quarts face, en pied, qui tourne autour de Yami.
            // Le tourbillon nait a ses pieds, les flammes montent.
            float k = (float) smooth(ramp(t, RAISE, GATHER));
            Vec3 around = rotate(d, Mth.lerp(k, -32, -8)).scale(Mth.lerp(k, 7.5, 6.2));
            Vec3 at = p.add(around).add(0, Mth.lerp(k, .45, .3), 0);
            shot = new Shot(at, p.add(0, Mth.lerp(k, 1.6, 2.3), 0), Mth.lerp(k, 66, 62), Mth.lerp(k, 2, 0));
        } else if (t < GATHER + 22) {
            // Gros plan sur la lame levee : le voile de tenebres la leche et l'allonge, les courants y entrent.
            float k = (float) smooth(ramp(t, GATHER, GATHER + 22));
            Vec3[] katana = DimensionRenderer.katana(active, partial);
            // Hors de la couronne de flammes : Yami a mi-corps, la lame levee au centre du cadre.
            Vec3 blade = katana[0].lerp(katana[1], Mth.lerp(k, .2, .7)).lerp(p.add(0, 2.4, 0), .35);
            Vec3 at = p.add(rotate(s, Mth.lerp(k, -30, 10)).scale(Mth.lerp(k, 5.2, 4.6))).add(d.scale(1.2)).add(0, Mth.lerp(k, 1, 1.4), 0);
            shot = new Shot(at, blade, Mth.lerp(k, 56, 50), Mth.lerp(k, -5, 2));
        } else if (t < SILENCE) {
            // L'aura au plus haut : plan large et bas de cote, Yami au centre des flammes, les ondes filent au sol ;
            // on recule a chaque pulsation.
            float k = (float) smooth(ramp(t, GATHER + 22, SILENCE));
            Vec3 at = p.add(s.scale(-Mth.lerp(k, 8, 13))).add(d.scale(Mth.lerp(k, 3, 2))).add(0, Mth.lerp(k, .6, 1), 0);
            shot = new Shot(at, p.add(d.scale(1.5)).add(0, Mth.lerp(k, 2, 3), 0), Mth.lerp(k, 64, 78), 0);
        } else if (t < SLASH + 8) {
            // Tout se tait : juste derriere Yami, par-dessus l'epaule. La sphere enferme la cible au loin, il l'abat d'un
            // coup de sabre : c'est son geste, vu de pres, qui tranche, et la fissure court sur la sphere.
            float k = (float) smooth(ramp(t, SILENCE, SLASH + 8));
            Vec3 at = p.add(d.scale(-Mth.lerp(k, 4.6, 4))).add(s.scale(Mth.lerp(k, 1.7, 1.5))).add(0, Mth.lerp(k, 1.5, 1.35), 0);
            shot = new Shot(at, p.add(d.scale(9)).add(0, Mth.lerp(k, 4.2, 3.6), 0), Mth.lerp(k, 70, 66), 0);
        } else if (t < SPLIT + 4) {
            // On recule derriere Yami, qui reste au premier plan : la sphere blanchit, se fend, ses moities
            // s'ecartent a gauche et a droite.
            float k = (float) smooth(ramp(t, SLASH + 8, SPLIT + 4));
            Vec3 at = p.add(d.scale(-Mth.lerp(k, 4, 9))).add(s.scale(Mth.lerp(k, 1.5, 2.4))).add(0, Mth.lerp(k, 1.4, 3), 0);
            shot = new Shot(at, sphere.add(0, SPHERE * Mth.lerp(k, -.05, .1), 0), Mth.lerp(k, 66, 62), 0);
        } else if (t < IMPACT) {
            // La coupe file : vue du ciel, en oblique, on suit le front le long de la tranchee.
            float k = (float) smooth(ramp(t, SPLIT + 4, IMPACT));
            Vec3 front = active.along(Math.max(LEAD, active.front(t)));
            // Assez loin sur le cote et en hauteur pour ne jamais froler les moities de la sphere qui s'ecartent.
            Vec3 at = front.add(d.scale(-Mth.lerp(k, 12, 8))).add(s.scale(-Mth.lerp(k, 30, 19))).add(0, Mth.lerp(k, 26, 15), 0);
            shot = new Shot(at, front.add(d.scale(5)), 72, 0);
        } else if (t < IMPACT + 20) {
            // La cible tranchee : de profil, la ligne blanche la traverse ; on recule.
            float k = (float) smooth(ramp(t, IMPACT, IMPACT + 20));
            Vec3 at = a.add(s.scale(Mth.lerp(k, 6.5, 10))).add(d.scale(-Mth.lerp(k, 1.5, 3))).add(0, Mth.lerp(k, 1.1, 2.2), 0);
            shot = new Shot(at, a.add(0, Mth.lerp(k, 1.3, 3), 0), Mth.lerp(k, 56, 70), 0);
        } else if (t < RELEASE - 24) {
            // Bilan : plan aerien qui s'eleve au-dessus de la tranchee et des coupes, en tournant lentement.
            float k = (float) smooth(ramp(t, IMPACT + 20, RELEASE - 24));
            Vec3 mid = active.along(active.distance * .75);
            Vec3 around = rotate(s.scale(-1), Mth.lerp(k, -20, 25)).scale(Mth.lerp(k, 34, 28) * Math.max(.6, active.scale()));
            Vec3 at = mid.add(around).add(d.scale(-12)).add(0, Mth.lerp(k, 26, 48) * Math.max(.6, active.scale()), 0);
            shot = new Shot(at, mid.add(d.scale(10)), Mth.lerp(k, 70, 76), 0);
        } else {
            // Yami se detourne : par-dessus l'epaule, la tranchee file jusqu'a l'horizon.
            float k = (float) smooth(ramp(t, RELEASE - 24, RELEASE));
            Vec3 at = p.add(d.scale(-Mth.lerp(k, 3.4, 4.2))).add(s.scale(1.6)).add(0, Mth.lerp(k, 1.7, 2.1), 0);
            shot = new Shot(at, active.along(active.distance + 10), Mth.lerp(k, 60, 66), 0);
        }
        // Plan rapproche : au-dessus du sol, mais sous la canopee, sinon Yami disparait sous les feuilles.
        boolean close = shot.position.distanceTo(p) < 8;
        return new Shot(aboveGround(shot.position, !close), shot.target, shot.fov, shot.roll);
    }

    /** Une camera dans une colline ou sous une canopee ne montre rien : on la remonte au-dessus du relief voisin. */
    private static Vec3 aboveGround(Vec3 position, boolean canopy) {
        var level = Minecraft.getInstance().level;
        if (level == null) return position;
        int ground = Integer.MIN_VALUE;
        for (int dx = -3; dx <= 3; dx += 3) {
            for (int dz = -3; dz <= 3; dz += 3) {
                ground = Math.max(ground, level.getHeight(canopy ? Heightmap.Types.MOTION_BLOCKING : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Mth.floor(position.x) + dx, Mth.floor(position.z) + dz));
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
            BlackClover.LOGGER.warn("Camera.setRotation introuvable : effets de la Taillade orientes sur le joueur", failure);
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
        BlackClover.LOGGER.warn("Camera.setPosition introuvable : plans de la Taillade desactives");
        return null;
    }
}
