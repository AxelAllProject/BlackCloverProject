package com.blackclover.mod.client.judgment;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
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
 * Camera du Jugement, en deux pistes exclusives.
 *
 * <p><b>Le lanceur</b> recoit six plans scriptes enchaines en coupes franches (ascension, firmament,
 * silence, pluie, fleche colossale, plan aerien), du debut jusqu'a {@code RELEASE}, puis la camera
 * revient a sa vue en fondu.</p>
 *
 * <p><b>Celui qui le subit</b> ne recoit aucun plan : il garde ses deplacements et sa visee, parce
 * qu'il doit pouvoir esquiver pendant les 3,6 s de pluie. Il recoit seulement une aide de cadrage,
 * {@link #assistWitness} : la camera est degagee du feuillage et inclinee vers le sceau.</p>
 *
 * <p>Purement visuel : la position du joueur, ses collisions et le serveur ne voient rien de ces
 * plans. Accroupi rend la camera ; {@code cinematicCamera = false} coupe les plans du lanceur et
 * {@code witnessCamera = false} l'aide de cadrage.</p>
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class JudgmentCamera {
    /** Relevement maximal de la camera d'un temoin, en blocs : une camera d'epaule, pas une vue aerienne. */
    private static final double ASSIST_LIFT = 4;

    private static final Method SET_POSITION = findSetPosition();
    private static final Method SET_ROTATION = findSetRotation();
    private static float weight, weightO;
    private static float assist, assistO;
    private static CameraType saved;
    private static long skippedSeed = Long.MIN_VALUE;
    private static long assistSkippedSeed = Long.MIN_VALUE;
    private static boolean wasScripted;

    private JudgmentCamera() {}

    /** Plan a un instant donne. */
    private record Shot(Vec3 position, Vec3 target, float fov, float roll) {}

    /** Poids du plan scripte, 0 (vue du joueur) a 1 (plan scripte). */
    public static float weight(float partial) { return Mth.lerp(partial, weightO, weight); }

    /** Poids de l'aide de cadrage du temoin, 0 (vue intacte) a 1 (aide pleine). */
    public static float assistWeight(float partial) { return Mth.lerp(partial, assistO, assist); }

    /**
     * Entree et sortie de l'aide de cadrage. Plus lente que les coupes du lanceur : le temoin ne doit
     * pas sentir sa vue bouger d'un coup. Les deux pistes sont exclusives, le lanceur prime.
     */
    private static void tickAssist() {
        Minecraft mc = Minecraft.getInstance();
        assistO = assist;
        JudgmentClient.Active active = JudgmentClient.watched();
        boolean enabled = active != null && JudgmentClient.mine() == null && BCConfig.WITNESS_CAMERA.get()
                && active.packet.seed() != assistSkippedSeed;
        if (enabled && mc.options.keyShift.isDown()) {
            assistSkippedSeed = active.packet.seed();
            enabled = false;
        }
        if (!enabled || active.age >= RELEASE) assist = Math.max(0, assist - .09f);
        else assist = Math.min(1, assist + .07f);
    }

    static void reset() {
        weight = weightO = 0;
        assist = assistO = 0;
        restore();
        skippedSeed = Long.MIN_VALUE;
        assistSkippedSeed = Long.MIN_VALUE;
        framingSeed = Long.MIN_VALUE;
    }

    static void tick() {
        tickAssist();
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
        if (w <= 0 || active == null || SET_POSITION == null) {
            assistWitness(event, partial);
            return;
        }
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
        orient(camera, event.getYaw(), event.getPitch());
    }

    /**
     * L'evenement ne change que les angles du rendu du monde : les vecteurs de la camera gardent
     * l'orientation du joueur. Les halos et eclats du Jugement, orientes sur ces vecteurs, se voyaient
     * alors de profil des qu'un plan regardait ailleurs que le joueur (une trainee en biais, un eclat
     * d'impact invisible). On les realigne sur le plan.
     */
    private static void orient(Camera camera, float yaw, float pitch) {
        if (SET_ROTATION == null) return;
        try {
            SET_ROTATION.invoke(camera, yaw, pitch);
        } catch (ReflectiveOperationException failure) {
            BlackClover.LOGGER.warn("Orientation de la camera de cinematique indisponible", failure);
        }
    }

    /**
     * Aide de cadrage pour qui subit le Jugement sans le lancer : la camera est degagee du feuillage
     * et inclinee vers le sceau. Aucun plan, aucune prise de controle : le joueur garde ses
     * deplacements et sa visee, et sa rotation n'est jamais touchee, donc le serveur ne voit rien.
     */
    private static void assistWitness(ViewportEvent.ComputeCameraAngles event, float partial) {
        float w = assistWeight(partial);
        JudgmentClient.Active active = JudgmentClient.watched();
        if (w <= 0 || active == null) return;
        Camera camera = event.getCamera();
        Vec3 from = camera.getPosition();
        Vec3 cleared = clearFoliage(from);
        if (SET_POSITION != null && cleared != from) {
            try {
                SET_POSITION.invoke(camera, from.lerp(cleared, w));
            } catch (ReflectiveOperationException failure) {
                BlackClover.LOGGER.warn("Camera de temoin indisponible", failure);
            }
        }
        // Le sceau est la ou tout se joue. L'inclinaison est plafonnee : regarder droit au zenith
        // ferait perdre le sol, et le temoin a besoin de voir ou il court.
        Vec3 seal = new Vec3(active.center().x, active.ceiling(), active.center().z);
        float tilt = Math.max(pitch(seal.subtract(from)), -35);
        event.setPitch(Mth.lerp(w * BCConfig.WITNESS_CAMERA_TILT.get().floatValue(), event.getPitch(), tilt));
        orient(camera, event.getYaw(), event.getPitch());
    }

    /**
     * Degage la camera du feuillage, comme {@link #aboveGround} pour les plans scriptes, mais sans
     * jamais traverser autre chose que de l'air et des feuilles : un temoin peut etre sous un toit
     * ou dans une grotte, ou relever la camera la mettrait dans la pierre et laisserait voir a
     * travers. Le relevement est plafonne a {@link #ASSIST_LIFT} et abandonne s'il est bloque.
     *
     * <p>En premiere personne il n'y a pas de recul de camera a degager, donc rien a faire.</p>
     */
    private static Vec3 clearFoliage(Vec3 from) {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null || minecraft.options.getCameraType().isFirstPerson()) return from;
        double lift = Math.min(aboveGround(from).y - from.y, ASSIST_LIFT);
        if (lift <= .1) return from;
        var cursor = new BlockPos.MutableBlockPos();
        int x = Mth.floor(from.x), z = Mth.floor(from.z);
        for (int y = Mth.floor(from.y); y <= Mth.floor(from.y + lift); y++) {
            cursor.set(x, y, z);
            var state = level.getBlockState(cursor);
            if (!state.isAir() && !state.is(BlockTags.LEAVES)) return from;
        }
        return from.add(0, lift, 0);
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
            // Silence : par-dessus l'epaule de Licht, en contre-plongee vers le sceau. Pas de gros plan
            // sur le visage : a deux blocs, le personnage remplissait l'ecran de sa texture.
            shot = silence(p, c, d, s, active.ceiling(), (float) smooth(ramp(t, SILENCE, RAIN)));
        } else if (t < COLOSSUS + 4) {
            // Pluie : on recule derriere Licht, presque a l'horizontale, pour que les fleches tombent
            // droit a l'ecran comme au sol, jusqu'a l'horizon. Lente orbite ; le plan du silence
            // s'ouvre en travelling arriere sur les premiers ticks, sans coupe.
            float k = (float) ramp(t, RAIN, COLOSSUS + 4);
            float open = (float) smooth(ramp(t, RAIN, RAIN + 12));
            Vec3 back = rotate(d.scale(-1), Mth.lerp(k, -28, 18));
            Vec3 at = p.add(back.scale(Mth.lerp(k, 9, 12))).add(rotate(s, Mth.lerp(k, -28, 18)).scale(3.5)).add(0, 2.2, 0);
            // Licht reste dans le tiers bas du cadre, la pluie et le sceau occupent le reste.
            Vec3 ahead = p.add(d.scale(40)).add(0, 2, 0);
            Shot from = silence(p, c, d, s, active.ceiling(), 1);
            shot = new Shot(from.position.lerp(at, open), from.target.lerp(ahead, open), Mth.lerp(open, from.fov, 82),
                    Mth.lerp(open, from.roll, 0));
        } else if (t < IMPACT + 14) {
            // Fleche colossale : plan exterieur, on suit sa chute jusqu'au dome.
            float k = (float) smooth(ramp(t, COLOSSUS + 4, IMPACT + 14));
            Vec3 at = colossusPosition(active, d, s, k, colossusFraming(active, d, s));
            shot = new Shot(at, colossusAim(active, t), Mth.lerp(k, 70, 78), 0);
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
        // Au-dessus des arbres : a hauteur d'homme, la moindre lisiere cachait la chute.
        double height = Math.max(Mth.lerp(k, 7, 15), (active.ceiling() - c.y) * Mth.lerp(k, .3, .22));
        return c.add(offset).add(0, height + f.lift, 0);
    }

    /** Point vise pendant la fleche colossale : son corps, puis sa pointe dans la chute, puis le dome. */
    private static Vec3 colossusAim(JudgmentClient.Active active, float t) {
        Vec3 c = active.center();
        double fall = smooth(ramp(t, DROP, IMPACT));
        double tip = JudgmentRenderer.colossusTip(active, t).y;
        double body = tip + JudgmentRenderer.colossusSize(active) * .4 * (1 - fall);
        return new Vec3(c.x, Math.max(body, c.y + 6), c.z);
    }

    /** Plan du silence : derriere Licht, sous son epaule, le regard monte de Licht vers le sceau. */
    private static Shot silence(Vec3 p, Vec3 c, Vec3 d, Vec3 s, double ceiling, float k) {
        Vec3 at = p.add(d.scale(-Mth.lerp(k, 5.5, 4.2))).add(s.scale(Mth.lerp(k, 1.9, 1.5))).add(0, Mth.lerp(k, .2, .5), 0);
        Vec3 sky = new Vec3(c.x, ceiling, c.z);
        Vec3 target = p.add(0, 1.6, 0).lerp(sky, Mth.lerp(k, .18, .3));
        return new Shot(at, target, Mth.lerp(k, 62, 54), Mth.lerp(k, -2, -4));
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
                for (float k : new float[] {0, .35f, .7f, 1}) {
                    Vec3 at = aboveGround(colossusPosition(active, d, s, k, candidate));
                    // La colonne de la fleche, puis le point d'impact : le dome et le cratere sont la
                    // conclusion du plan, un arbre devant eux compte double.
                    double[][] points = {{height * .25, 1}, {height * .5, 1}, {height * .8, 1}, {height, 1}, {3, 2}, {8, 2}};
                    for (double[] point : points) {
                        // Le rayon s'arrete deux blocs avant la cible : un arbre au centre meme sera rase par l'impact.
                        Vec3 target = c.add(0, Math.max(3, point[0]), 0);
                        Vec3 end = target.add(at.subtract(target).normalize().scale(2));
                        var hit = level.clip(new ClipContext(at, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                                Minecraft.getInstance().player));
                        if (hit.getType() != HitResult.Type.MISS) blocked += (int) point[1];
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

    /**
     * Camera.setRotation(float, float) (m_90572_) met a jour les angles et les vecteurs. Elle est
     * cherchee par son nom : Forge ajoute setAnglesInternal, de meme signature, qui ne touche pas aux
     * vecteurs, et la visibilite de setRotation change selon les transformations d'acces chargees.
     */
    private static Method findSetRotation() {
        try {
            return net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(Camera.class, "m_90572_", float.class, float.class);
        } catch (RuntimeException failure) {
            BlackClover.LOGGER.warn("Camera.setRotation introuvable : effets du Jugement orientes sur le joueur", failure);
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
        BlackClover.LOGGER.warn("Camera.setPosition introuvable : plans de cinematique desactives");
        return null;
    }
}
