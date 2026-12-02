package com.blackclover.mod.magic.dark;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Minutage et geometrie de l'ultime de Yami, la Taillade dimensionnelle des tenebres, partages tels quels par
 * le serveur (entrave, degats, destruction) et le client (camera, rendu, sons). Une seule source : les coupes
 * vues a l'ecran sont celles qui blessent et qui tranchent le terrain.
 *
 * <p>Les temps sont en ticks depuis le relachement de la charge. Le deroule suit l'episode de reference
 * (references/combat/anime, de 1:15 a 1:51) : le monde vire au rouge, le ciel se dechire, Yami leve le sabre et
 * son aura monte longuement autour de lui et dans la lame, tout se tait, une sphere de tenebres geante enferme
 * la cible, il l'abat d'un coup de sabre, elle se fissure puis se fend en deux, la coupe file dans le sol
 * jusqu'a la cible, que traverse une ligne blanche, puis des colonnes de lumiere montent des coupes.</p>
 */
public final class DimensionTimeline {
    /** Main sur la poignee : la cible est entravee, le monde vire au rouge. */
    public static final int GRIP = 0;
    /** Le ciel se dechire au-dessus de la cible. */
    public static final int TEARS = 16;
    /** Yami leve lentement le sabre au-dessus de sa tete ; les tenebres se levent autour de lui. */
    public static final int RAISE = 34;
    /** L'aura monte : flammes de tenebres autour de Yami, tourbillon au sol, la lame se voile et s'allonge. */
    public static final int GATHER = 62;
    /** Pulsations de l'aura, de plus en plus rapprochees jusqu'au silence : onde au sol, grondement. */
    public static final int[] PULSES = {GATHER + 2, GATHER + 14, GATHER + 24, GATHER + 31, GATHER + 35};
    /** Tout se tait : l'aura est aspiree dans la lame, qui tremble. */
    public static final int SILENCE = 100;
    /** La sphere de la dimension se forme autour de la cible ; Yami tient le sabre leve. */
    public static final int FORM = SILENCE;
    /** Le coup de sabre de Yami touche son point bas : la sphere est tranchee. */
    public static final int SLASH = 112;
    /** Duree du coup de sabre, qui se termine a SLASH. */
    public static final int SWING = 3;
    /** La fissure blanche court sur la sphere, du sommet au bas, juste apres le coup. */
    public static final int CRACK = SLASH + 1;
    /** Duree de la course de la fissure ; la sphere blanchit quand elle est finie. */
    public static final int CRACK_RUN = 5;
    /** La sphere se fend en deux ; la coupe part dans le sol. */
    public static final int SPLIT = 134;
    /** La coupe atteint la cible : ligne blanche, degats, coupes secondaires. */
    public static final int IMPACT = 148;
    /** La coupe atteint le bout de sa course. */
    public static final int RUN_END = 158;
    /** Plan aerien sur la tranchee, puis Yami reprend le controle. */
    public static final int RELEASE = 206;
    /** Fin des effets visuels. */
    public static final int END = 228;

    /** Portee du ciblage, en blocs. */
    public static final double REACH = 64;
    /** Course de la coupe au-dela de la cible, a l'echelle 1. */
    public static final double OVERSHOOT = 34;
    /** Longueur maximale de la coupe principale. */
    public static final double MAX_LENGTH = 130;
    /** La coupe part a cette distance devant les pieds de Yami : il ne se tranche pas le sol sous lui. */
    public static final double LEAD = 2.5;
    /** Rayon de la sphere de la dimension pour une cible a 22 blocs ; il suit la distance. */
    public static final double SPHERE = 11;
    /** Coupe principale : demi-largeur, profondeur sous le sol et hauteur au-dessus, a l'echelle 1. */
    public static final double CUT_HALF = 1, CUT_BELOW = 22, CUT_ABOVE = 30;
    /** Zone d'impact autour de la cible : rayon des coupes secondaires et puits central. */
    public static final double ZONE = 22, SHAFT = 3.5, SHAFT_DEPTH = 28;
    /** Coupes secondaires : profondeur et hauteur. */
    public static final double SLICE_BELOW = 16, SLICE_ABOVE = 26;
    public static final int SLICES = 11;

    private DimensionTimeline() {}

    /**
     * Une coupe secondaire de la zone d'impact : un plan vertical de {@code from} a {@code to} (au sol, y ignore),
     * qui s'ouvre au tick {@code tick}. {@code half} : demi-largeur en blocs (0 = un bloc de large).
     */
    public record Slice(int tick, double fromX, double fromZ, double toX, double toZ, int half) {
        public Vec3 from(double y) { return new Vec3(fromX, y, fromZ); }

        public Vec3 to(double y) { return new Vec3(toX, y, toZ); }
    }

    /** Direction horizontale de la coupe, de Yami vers la cible. */
    public static Vec3 heading(Vec3 origin, Vec3 aim) {
        Vec3 flat = new Vec3(aim.x - origin.x, 0, aim.z - origin.z);
        return flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
    }

    /** Distance horizontale de Yami a la cible, le long de la coupe. */
    public static double distance(Vec3 origin, Vec3 aim) {
        return Math.max(LEAD + 1, Math.sqrt(Math.pow(aim.x - origin.x, 2) + Math.pow(aim.z - origin.z, 2)));
    }

    /** Longueur totale de la coupe principale. */
    public static double length(Vec3 origin, Vec3 aim, double scale) {
        return Math.min(MAX_LENGTH, distance(origin, aim) + OVERSHOOT * scale);
    }

    /**
     * Avancee du front de la coupe a l'instant t, depuis les pieds de Yami : de {@link #LEAD} a la cible entre
     * SPLIT et IMPACT (le front accelere), puis de la cible au bout de la coupe jusqu'a RUN_END.
     */
    public static double front(double t, Vec3 origin, Vec3 aim, double scale) {
        double distance = distance(origin, aim);
        if (t <= SPLIT) return LEAD;
        if (t <= IMPACT) {
            double k = (t - SPLIT) / (IMPACT - SPLIT);
            return LEAD + (distance - LEAD) * k * k * (1.6 - .6 * k);
        }
        double k = Math.min(1, (t - IMPACT) / (RUN_END - IMPACT));
        return distance + (length(origin, aim, scale) - distance) * (1 - (1 - k) * (1 - k));
    }

    /** Rayon de la sphere : plus grande pour une cible lointaine, pour rester lisible depuis Yami. */
    public static double sphereRadius(Vec3 origin, Vec3 aim) {
        return SPHERE * Math.max(.6, Math.min(1.2, distance(origin, aim) / 22));
    }

    /**
     * Centre de la sphere de la dimension : sur la cible, qu'elle enferme, posee sur le sol. Si la cible est si
     * proche que la sphere engloberait Yami, elle recule le long de la coupe pour lui laisser quatre blocs.
     */
    public static Vec3 sphereCenter(Vec3 origin, Vec3 aim) {
        double radius = sphereRadius(origin, aim);
        double ahead = Math.max(distance(origin, aim), radius + 4);
        Vec3 base = origin.add(heading(origin, aim).scale(ahead));
        return new Vec3(base.x, aim.y + radius * .45, base.z);
    }

    /**
     * Coupes secondaires de la zone d'impact, tirees d'une graine : meme liste des deux cotes du reseau. Elles
     * rayonnent autour de la cible, presque paralleles a la coupe principale, et s'ouvrent l'une apres l'autre.
     */
    public static List<Slice> slices(long seed, Vec3 origin, Vec3 aim, double scale) {
        RandomSource random = RandomSource.create(seed);
        Vec3 heading = heading(origin, aim);
        double yaw = Math.atan2(heading.z, heading.x);
        double zone = ZONE * scale;
        List<Slice> slices = new ArrayList<>();
        for (int i = 0; i < SLICES; i++) {
            // Centre dans la zone, etire le long de la coupe ; cote alterne pour couvrir les deux flancs.
            double side = (i % 2 == 0 ? 1 : -1) * (2.5 + random.nextDouble() * (zone - 2.5));
            double along = (random.nextDouble() * 2 - 1) * zone * .7;
            double cx = aim.x + heading.x * along - heading.z * side;
            double cz = aim.z + heading.z * along + heading.x * side;
            double angle = yaw + (random.nextDouble() * 2 - 1) * Math.toRadians(32);
            // Demi-longueur : chaque coupe fait de 16 a 40 blocs a l'echelle 1.
            double half = (8 + random.nextDouble() * 12) * scale;
            double dx = Math.cos(angle) * half, dz = Math.sin(angle) * half;
            int tick = IMPACT + 1 + (int) Math.round(i * 1.4 + random.nextDouble() * 3);
            slices.add(new Slice(tick, cx - dx, cz - dz, cx + dx, cz + dz, i % 3 == 0 ? 1 : 0));
        }
        return slices;
    }

    /** Montee de l'aura, de 0 (sabre leve) a 1 (silence) : flammes, tourbillon et voile de la lame. */
    public static double aura(double t) {
        return smooth(ramp(t, RAISE + 6, SILENCE - 4));
    }

    public static double ramp(double t, double from, double to) {
        return Mth.clamp((t - from) / (to - from), 0, 1);
    }

    public static double smooth(double x) { return x * x * (3 - 2 * x); }
}
