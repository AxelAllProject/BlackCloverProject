package com.blackclover.mod.client.judgment;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;

import com.blackclover.mod.magic.light.JudgmentTimeline;

import static com.blackclover.mod.magic.light.JudgmentTimeline.*;

/**
 * Plans de camera du lanceur. Quatre plans scriptes (contre-plongee sur l'ascension, plan large du
 * firmament, gros plan du silence, plan exterieur de la fleche colossale) ; entre eux, la camera
 * revient a la troisieme personne du joueur, qui garde la main sur l'orientation pendant la pluie.
 *
 * <p>Purement visuel : la position du joueur, ses collisions et le serveur ne voient rien de ces plans.
 * Accroupi rend la camera ; {@code cinematicCamera = false} les coupe tous.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class JudgmentCamera {
    private static final Method SET_POSITION = findSetPosition();
    private static float weight, weightO;
    private static CameraType saved;
    private static long skippedSeed = Long.MIN_VALUE;
    private static boolean wasScripted;

    private JudgmentCamera() {}

    /** Plan a un instant donne. */
    private record Shot(Vec3 position, Vec3 target, float fov, float roll) {}

    /** Poids du plan scripte, 0 (vue du joueur) a 1 (plan scripte). */
    public static float weight(float partial) { return Mth.lerp(partial, weightO, weight); }

    static void reset() {
        weight = weightO = 0;
        restore();
        skippedSeed = Long.MIN_VALUE;
        framingSeed = Long.MIN_VALUE;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        JudgmentClient.Active active = JudgmentClient.mine();
        weightO = weight;
        boolean enabled = active != null && BCConfig.CINEMATIC_CAMERA.get() && active.packet.seed() != skippedSeed;
        if (enabled && scripted(active.age) && mc.options.keyShift.isDown()) {
            skippedSeed = active.packet.seed();
            enabled = false;
        }
        if (!enabled || active.age >= RELEASE) {
            weight = Math.max(0, weight - .2f);
            if (weight == 0) restore();
            wasScripted = false;
            return;
        }
        if (saved == null) {
            saved = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        boolean scripted = scripted(active.age);
        // Plans enchaines en coupes franches ; a la fin, retour fondu vers la vue du joueur.
        if (scripted) weight = 1;
        else weight = Math.max(0, weight - (active.age >= CLOSE ? .1f : .18f));
        if (scripted || !wasScripted && active.age < RAIN) face(mc, active);
        if (wasScripted && !scripted) face(mc, active);
        wasScripted = scripted;
    }

    /** Pendant les plans scriptes, le joueur regarde le centre : la vue reprise ensuite est deja cadree. */
    private static void face(Minecraft mc, JudgmentClient.Active active) {
        var player = mc.player;
        if (player == null) return;
        Vec3 look = active.center().add(0, 2, 0).subtract(player.getEyePosition());
        float yaw = yaw(look);
        float pitch = Mth.clamp(pitch(look) - 12, -60, 80);
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
    }

    private static void restore() {
        if (saved != null) Minecraft.getInstance().options.setCameraType(saved);
        saved = null;
    }

    /** Tout le sort est cadre jusqu'a la liberation ; ensuite la camera revient au joueur. */
    static boolean scripted(int age) {
        return age < RELEASE;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick();
        float w = weight(partial);
        JudgmentClient.Active active = JudgmentClient.mine();
        if (w <= 0 || active == null || SET_POSITION == null) return;
        Shot shot = shot(active, active.time(partial), partial);
        Camera camera = event.getCamera();
        Vec3 from = camera.getPosition();
        Vec3 position = from.lerp(shot.position, w);
        Vec3 look = shot.target.subtract(shot.position);
        event.setYaw(event.getYaw() + Mth.wrapDegrees(yaw(look) - event.getYaw()) * w);
        event.setPitch(Mth.lerp(w, event.getPitch(), pitch(look)));
        event.setRoll(Mth.lerp(w, event.getRoll(), shot.roll));
        try {
            SET_POSITION.invoke(camera, position);
        } catch (ReflectiveOperationException failure) {
            BlackClover.LOGGER.warn("Camera de cinematique indisponible", failure);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        float partial = (float) event.getPartialTick();
        float w = weight(partial);
        JudgmentClient.Active active = JudgmentClient.mine();
        if (w <= 0 || active == null) return;
        event.setFOV(Mth.lerp(w, event.getFOV(), shot(active, active.time(partial), partial).fov));
    }

    private static Shot shot(JudgmentClient.Active active, float t, float partial) {
        Vec3 p = active.casterPosition(partial);
        Vec3 c = active.center();
        Vec3 flat = new Vec3(c.x - active.packet.start().x, 0, c.z - active.packet.start().z);
        double distance = flat.length();
        Vec3 d = distance < .5 ? Vec3.directionFromRotation(0, Minecraft.getInstance().player.getYRot()) : flat.scale(1 / distance);
        d = new Vec3(d.x, 0, d.z).normalize();
        Vec3 s = new Vec3(-d.z, 0, d.x);
        Shot shot;
        if (t < FIRMAMENT) {
            // Ascension : contre-plongee qui tourne autour de Licht et s'eloigne.
            float k = (float) smooth(t / FIRMAMENT);
            Vec3 around = rotate(d, Mth.lerp(k, -55, 25)).scale(Mth.lerp(k, 2.7, 6.5));
            shot = new Shot(p.add(around).add(0, Mth.lerp(k, .9, -1.6), 0), p.add(0, Mth.lerp(k, 1.5, 2.2), 0),
                    Mth.lerp(k, 48, 62), 0);
        } else if (t < SILENCE) {
            // Firmament : plan large depuis le bord du cercle, en contre-plongee. Licht en silhouette,
            // le sceau entier au-dessus de lui ; on s'en rapproche lentement.
            float k = (float) smooth(ramp(t, FIRMAMENT, SILENCE));
            // Sur un petit cercle, on se place au bord ; sur un royaume, a 48 blocs du centre au plus :
            // le sceau couvre alors tout le ciel.
            double reach = Math.min(active.radius() * Mth.lerp(k, 1.9, 1.55), Mth.lerp(k, 48, 40));
            Vec3 at = aboveGround(c.add(s.scale(-reach)).add(d.scale(-reach * .35)).add(0, Mth.lerp(k, 3, 5), 0));
            // Si le relief force la camera a monter, elle se rapproche : le sceau reste vu de dessous (35 degres au moins).
            for (int i = 0; i < 3 && active.ceiling() - at.y < reach * 1.06 * .7; i++) {
                reach = Math.max(8, (active.ceiling() - at.y) / .7 / 1.06);
                at = aboveGround(c.add(s.scale(-reach)).add(d.scale(-reach * .35)).add(0, Mth.lerp(k, 3, 5), 0));
            }
            Vec3 sky = new Vec3(c.x, active.ceiling(), c.z);
            Vec3 target = p.add(0, 1.5, 0).lerp(sky.add(0, 4, 0), Mth.lerp(k, .9, 1));
            shot = new Shot(at, target, Mth.lerp(k, 88, 96), Mth.lerp(k, 3, 0));
        } else if (t < RAIN) {
            // Silence : gros plan, la main s'abaisse.
            float k = (float) ramp(t, SILENCE, RAIN);
            shot = new Shot(p.add(d.scale(Mth.lerp(k, 2.5, 2))).add(s.scale(.9)).add(0, 1.35, 0), p.add(0, 1.55, 0),
                    Mth.lerp(k, 44, 38), -4);
        } else if (t < COLOSSUS + 4) {
            // Pluie : on recule derriere Licht, presque a l'horizontale, pour que les fleches tombent
            // droit a l'ecran comme au sol, jusqu'a l'horizon. Lente orbite ; le gros plan du silence
            // s'ouvre en travelling arriere sur les premiers ticks.
            float k = (float) ramp(t, RAIN, COLOSSUS + 4);
            float open = (float) smooth(ramp(t, RAIN, RAIN + 10));
            Vec3 back = rotate(d.scale(-1), Mth.lerp(k, -28, 18));
            double pull = Mth.lerp(open, 2.5, Mth.lerp(k, 9, 12));
            Vec3 at = p.add(back.scale(pull)).add(rotate(s, Mth.lerp(k, -28, 18)).scale(Mth.lerp(open, .9, 3.5)))
                    .add(0, Mth.lerp(open, 1.35, 2.2), 0);
            // Licht reste dans le tiers bas du cadre, la pluie et le sceau occupent le reste.
            Vec3 ahead = p.add(d.scale(40)).add(0, Mth.lerp(open, 1.5, 2), 0);
            shot = new Shot(at, p.add(0, 1.55, 0).lerp(ahead, open), Mth.lerp(open, 38, 82), 0);
        } else if (t < IMPACT + 14) {
            // Fleche colossale : plan exterieur, on suit sa chute jusqu'au dome.
            float k = (float) smooth(ramp(t, COLOSSUS + 4, IMPACT + 14));
            float fall = (float) smooth(ramp(t, COLOSSUS + 4, IMPACT));
            Vec3 at = colossusPosition(active, d, s, k, colossusFraming(active, d, s));
            double lift = active.ceiling() - c.y;
            shot = new Shot(at, c.add(0, Mth.lerp(fall, lift * .62, 9), 0), Mth.lerp(k, 72, 80), 0);
        } else {
            // Bilan : la camera s'eleve au-dessus de la zone ravagee et tourne lentement, cratere au centre.
            float k = (float) smooth(ramp(t, IMPACT + 14, RELEASE));
            Vec3 around = rotate(s.scale(-1), Mth.lerp(k, 0, 50)).scale(Mth.lerp(k, 70, 45));
            Vec3 at = c.add(around).add(0, Mth.lerp(k, 45, Math.max(110, active.radius() * .75)), 0);
            shot = new Shot(at, c.add(around.scale(-.15)), Mth.lerp(k, 72, 80), 0);
        }
        return new Shot(aboveGround(shot.position), shot.target, shot.fov, shot.roll);
    }


    /** Cadrage retenu pour la fleche colossale : rotation autour du centre (degres) et hauteur ajoutee. */
    private record Framing(float angle, double lift) {}

    private static long framingSeed = Long.MIN_VALUE;
    private static Framing framing = new Framing(0, 0);

    /** Hors du dome, assez loin pour voir la fleche colossale, le sceau et la pluie qui s'acheve. */
    private static Vec3 colossusPosition(JudgmentClient.Active active, Vec3 d, Vec3 s, float k, Framing f) {
        Vec3 c = active.center();
        double back = JudgmentTimeline.blast(active.radius()) * 1.25 + Mth.lerp(k, 22, 30);
        Vec3 offset = rotate(s.scale(-back).add(d.scale(Mth.lerp(k, 20, 12))), f.angle);
        return c.add(offset).add(0, Mth.lerp(k, 7, 15) + f.lift, 0);
    }

    /**
     * Relief, arbres ou collines entre la camera et la fleche : le plan par defaut ne montrait alors
     * rien de la chute. On choisit une fois par sort le cadrage le plus proche du plan d'origine dont
     * la camera, au debut comme a la fin du plan, voit toute la colonne de la fleche. Si aucun ne
     * convient, le plus degage l'emporte.
     */
    private static Framing colossusFraming(JudgmentClient.Active active, Vec3 d, Vec3 s) {
        long seed = active.packet.seed();
        if (seed == framingSeed) return framing;
        framingSeed = seed;
        var level = Minecraft.getInstance().level;
        Framing best = new Framing(0, 0);
        if (level == null) return framing = best;
        Vec3 c = active.center();
        double height = active.ceiling() - c.y;
        float[] angles = {0, 30, -30, 60, -60, 90, -90, 130, -130, 180};
        double[] lifts = {0, 8, 18, 32};
        double bestScore = Double.MAX_VALUE;
        for (double lift : lifts) {
            for (float angle : angles) {
                Framing candidate = new Framing(angle, lift);
                int blocked = 0;
                for (float k : new float[] {0, .5f, 1}) {
                    Vec3 at = aboveGround(colossusPosition(active, d, s, k, candidate));
                    for (double h : new double[] {.25, .5, .8, 1}) {
                        Vec3 point = c.add(0, Math.max(4, height * h), 0);
                        var hit = level.clip(new ClipContext(at, point, ClipContext.Block.VISUAL,
                                ClipContext.Fluid.NONE, Minecraft.getInstance().player));
                        if (hit.getType() != HitResult.Type.MISS) blocked++;
                    }
                }
                // Degagement d'abord, puis le moins de deviation et de hauteur possible.
                double score = blocked * 1000 + Math.abs(angle) + lift * 2;
                if (score < bestScore) {
                    bestScore = score;
                    best = candidate;
                }
                if (blocked == 0) break;
            }
            if (bestScore < 1000) break;
        }
        return framing = best;
    }

    /**
     * Une camera dans une colline ou sous une canopee ne montre rien : on la remonte au-dessus du
     * plus haut relief de son voisinage (feuillage compris), pas seulement du bloc sous elle.
     */
    private static Vec3 aboveGround(Vec3 position) {
        var level = Minecraft.getInstance().level;
        if (level == null) return position;
        int ground = Integer.MIN_VALUE;
        for (int dx = -6; dx <= 6; dx += 3) {
            for (int dz = -6; dz <= 6; dz += 3) {
                ground = Math.max(ground, level.getHeight(Heightmap.Types.MOTION_BLOCKING,
                        Mth.floor(position.x) + dx, Mth.floor(position.z) + dz));
            }
        }
        return position.y < ground + 1.5 ? new Vec3(position.x, ground + 1.5, position.z) : position;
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

    /** Camera.setPosition(Vec3) est protegee ; elle est la seule methode a prendre un unique Vec3. */
    private static Method findSetPosition() {
        for (Method method : Camera.class.getDeclaredMethods()) {
            var types = method.getParameterTypes();
            if (types.length == 1 && types[0] == Vec3.class && method.getReturnType() == void.class) {
                method.setAccessible(true);
                return method;
            }
        }
        BlackClover.LOGGER.warn("Camera.setPosition introuvable : plans de cinematique desactives");
        return null;
    }
}
