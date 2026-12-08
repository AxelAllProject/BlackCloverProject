package com.blackclover.mod.magic.gravity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Minutage et geometrie de l'ultime de Lucifero, la Gravite du Roi demon (docs/gameplay/LUCIFERO.md, section 4),
 * partages tels quels par le serveur (pression, degats, destruction) et le client (camera, rendu, sons). Les temps
 * sont en ticks depuis le relachement de la charge.
 *
 * <p>Tout ce qui doit coincider des deux cotes vient d'ici et d'une graine : profil du cratere en terrasses, pans
 * de terrain arraches (emprise au sol, profondeur, instant d'arrachement, trajectoire), crateres secondaires la ou
 * retombent les douze pans qui ne sont pas avales.</p>
 */
public final class DevilKingTimeline {
    /** Charge du joueur, et seuil au-dessous duquel le relachement ne part pas. */
    public static final int CHARGE = 40, MIN_CHARGE = 20;
    /** Portee de visee du joueur, en blocs. */
    public static final double RANGE = 96;

    /** Lucifero s'eleve, le ciel vire au crepuscule, la pression tombe sur la zone. */
    public static final int RISE = 0;
    /** Il leve un doigt : le ciel se creuse au-dessus de la cible. */
    public static final int FINGER = 30;
    /** La singularite geante se forme au-dessus de la cible. */
    public static final int SINGULARITY = 50;
    /** Le terrain s'arrache par pans et monte vers la singularite. */
    public static final int TEAR = 80;
    /** Tension : tout se fige, silence. */
    public static final int TENSION = 140;
    /** La singularite tombe. */
    public static final int FALL = 160;
    /** Impact : cratere en terrasses, degats, crateres secondaires. */
    public static final int IMPACT = 162;
    /** Plan aerien sur le cratere. */
    public static final int REVIEW = 200;
    /** Lucifero est rendu a lui-meme. */
    public static final int RELEASE = 250;
    /** Fin des effets visuels. */
    public static final int END = 270;
    /** Lucifero commence a redescendre. */
    public static final int DESCEND = RELEASE - 22;
    /** Dernier pan arrache. */
    public static final int TEAR_END = 124;
    /** Les pans qui ne retombent pas sont avales entre TENSION et cet instant. */
    public static final int SWALLOWED = 154;

    /** Rayon du cratere principal et de la pression, a l'echelle 1. */
    public static final double CRATER_RADIUS = 64, PRESSURE_RADIUS = 96;
    /** Profondeur du cratere principal a l'echelle 1. */
    public static final double CRATER_DEPTH = 18;
    /** Hauteur de la singularite au-dessus de la cible. */
    public static final double SINGULARITY_HEIGHT = 40;
    /** Rayon de la singularite pleinement formee, a l'echelle 1. */
    public static final double SINGULARITY_RADIUS = 9;
    /** Hauteur d'elevation de Lucifero. */
    public static final double RISE_HEIGHT = 14;
    /** Plafond des degats par cible (degats de base 90). */
    public static final float DAMAGE_CAP = 140;
    /** Nombre de crateres secondaires. */
    public static final int SECONDARY_CRATERS = 12;
    /** Terrasses concentriques du cratere principal. */
    public static final int TERRACES = 5;
    /** Largeur d'une terrasse, en part du rayon (la derniere est le fond, de rayon 1 - 4 x STEP). */
    public static final double TERRACE_STEP = .18;
    /** Pans de terrain arraches a l'echelle 1. */
    public static final int SLABS = 30;
    /** Couches rasees au-dessus de la surface d'un pan (herbes, neige, fleurs). */
    public static final int SLAB_ABOVE = 2;

    /** Pulsations de la singularite, de plus en plus rapprochees entre SINGULARITY et TENSION. */
    public static final int[] PULSES = pulses();

    private DevilKingTimeline() {}

    private static int[] pulses() {
        List<Integer> list = new ArrayList<>();
        double at = SINGULARITY, gap = 15;
        while (at < TENSION - 2) {
            list.add((int) Math.round(at));
            at += gap;
            gap = Math.max(3, gap * .82);
        }
        return list.stream().mapToInt(Integer::intValue).toArray();
    }

    // ------------------------------------------------------------------ outils

    public static double ramp(double t, double from, double to) {
        return Mth.clamp((t - from) / (to - from), 0, 1);
    }

    public static double smooth(double k) {
        return k * k * (3 - 2 * k);
    }

    /** Echelle des tailles visibles (pans, camera) : ni minuscule dans un GameTest, ni demesuree. */
    public static double size(double scale) {
        return Mth.clamp(scale, .25, 2);
    }

    // ------------------------------------------------------------------ sol

    /** Un bloc qui porte : comme la carte MOTION_BLOCKING_NO_LEAVES, feuillage exclu. */
    public static boolean ground(BlockState state) {
        return (state.blocksMotion() || !state.getFluidState().isEmpty()) && !(state.getBlock() instanceof LeavesBlock);
    }

    /**
     * Sol d'une colonne, cherche depuis la hauteur {@code line} (le bloc sous la cible) : on monte tant que le bloc
     * au-dessus porte, ou l'on descend jusqu'au premier qui porte, sur {@code reach} blocs au plus. La carte des
     * hauteurs ne convient pas : sous un plafond (grotte, scene de GameTest sous l'ocean), elle donne la surface
     * au-dessus de la scene. Meme lecture cote serveur et client. {@link Integer#MIN_VALUE} : aucun sol.
     */
    public static int surface(Level level, int x, int z, int line, int reach) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, line, z);
        int top = Math.min(level.getMaxBuildHeight() - 1, line + reach), bottom = Math.max(level.getMinBuildHeight(), line - reach);
        if (line > top || line < bottom) return Integer.MIN_VALUE;
        if (ground(level.getBlockState(cursor))) {
            int y = line;
            while (y < top && ground(level.getBlockState(cursor.setY(y + 1)))) y++;
            return y;
        }
        for (int y = line - 1; y >= bottom; y--) {
            if (ground(level.getBlockState(cursor.setY(y)))) return y;
        }
        return Integer.MIN_VALUE;
    }

    /** Hauteur de recherche du sol autour de la cible, a cette echelle. */
    public static int reach(double scale) {
        return (int) Math.ceil(12 + 36 * size(scale));
    }

    // ------------------------------------------------------------------ Lucifero

    /** Hauteur de Lucifero au-dessus de son point de depart a ce tick, plafonnee par {@code clearance}. */
    public static double lift(float tick, double clearance) {
        double up = smooth(ramp(tick, RISE, FINGER)) * (1 - smooth(ramp(tick, DESCEND, RELEASE)));
        return Math.min(clearance, RISE_HEIGHT) * up;
    }

    // ------------------------------------------------------------------ singularite

    /** Hauteur de la singularite au-dessus de la cible a ce tick (elle tombe entre FALL et IMPACT). */
    public static double singularityHeight(float tick, double scale) {
        if (tick < FALL) return SINGULARITY_HEIGHT * scale;
        return Mth.lerp(Mth.clamp((tick - FALL) / (IMPACT - FALL), 0, 1), SINGULARITY_HEIGHT * scale, 0);
    }

    /** Gonflement de la derniere pulsation, de 1 au battement a 0 quelques ticks plus tard. */
    public static double pulse(float tick) {
        double best = 0;
        for (int at : PULSES) {
            if (tick < at) break;
            best = Math.exp(-(tick - at) / 2.5);
        }
        return best;
    }

    /** Rayon de la singularite a ce tick : elle nait, grossit par pulsations, avale, puis s'ecrase au sol. */
    public static double singularityRadius(float tick, double scale) {
        if (tick < SINGULARITY) return 0;
        double grown = Math.pow(ramp(tick, SINGULARITY, TENSION), .7);
        double r = SINGULARITY_RADIUS * (.12 + .88 * grown) * (1 + .14 * pulse(tick));
        r *= 1 + .18 * smooth(ramp(tick, TENSION, SWALLOWED));
        r *= 1 - .25 * ramp(tick, FALL, IMPACT);
        r *= 1 - smooth(ramp(tick, IMPACT, IMPACT + 6));
        return r * scale;
    }

    // ------------------------------------------------------------------ cratere en terrasses

    /** Phases du bord dechiquete, tirees de la graine (l'etalonnage du client fait rougeoyer les marches). */
    public static double[] rimPhases(long seed) {
        RandomSource random = RandomSource.create(seed ^ 0x5DEECE66DL);
        return new double[] {random.nextDouble() * Mth.TWO_PI, random.nextDouble() * Mth.TWO_PI, random.nextDouble() * Mth.TWO_PI};
    }

    /** Rayon du bord dans cette direction, a l'echelle donnee : un cercle legerement dechiquete. */
    public static double rimRadius(long seed, double angle, double scale) {
        double[] p = rimPhases(seed);
        return CRATER_RADIUS * scale * (1 + .035 * Math.sin(7 * angle + p[0]) + .025 * Math.sin(13 * angle + p[1])
                + .015 * Math.sin(23 * angle + p[2]));
    }

    /**
     * Terrasse sous ce point (decalage horizontal depuis la cible) : 0 pour la plus haute, au bord, jusqu'a
     * {@code TERRACES - 1} pour le fond ; -1 hors du cratere.
     */
    public static int terrace(long seed, double dx, double dz, double scale) {
        double distance = Math.sqrt(dx * dx + dz * dz);
        double edge = distance / rimRadius(seed, Math.atan2(dz, dx), scale);
        if (edge > 1) return -1;
        return Math.min(TERRACES - 1, (int) Math.floor((1 - edge) / TERRACE_STEP));
    }

    /** Profondeur du cratere sous ce point, sous le sol d'origine de la cible ; 0 hors du cratere. */
    public static double craterDepth(long seed, double dx, double dz, double scale) {
        int terrace = terrace(seed, dx, dz, scale);
        return terrace < 0 ? 0 : Math.max(1, Math.round(CRATER_DEPTH * scale * (terrace + 1) / TERRACES));
    }

    /** Rayon interieur de la terrasse {@code index} (sa marche), en part du rayon du bord. */
    public static double terraceEdge(int index) {
        return 1 - index * TERRACE_STEP;
    }

    // ------------------------------------------------------------------ crateres secondaires

    /** Un cratere secondaire : centre horizontal relatif a la cible, rayon, tick d'ouverture. */
    public record Secondary(double dx, double dz, double radius, int tick) {
        public Vec3 at(Vec3 target) { return target.add(dx, 0, dz); }
    }

    /** Crateres secondaires, identiques cote serveur et client pour une meme graine. */
    public static List<Secondary> secondaries(long seed, double scale) {
        RandomSource random = RandomSource.create(seed);
        List<Secondary> list = new ArrayList<>();
        for (int i = 0; i < SECONDARY_CRATERS; i++) {
            double angle = Math.PI * 2 * i / SECONDARY_CRATERS + random.nextDouble() * .4;
            double distance = (CRATER_RADIUS * .8 + random.nextDouble() * CRATER_RADIUS * .5) * scale;
            list.add(new Secondary(Math.cos(angle) * distance, Math.sin(angle) * distance,
                    (8 + random.nextDouble() * 8) * scale, IMPACT + 2 + random.nextInt(14)));
        }
        return list;
    }

    // ------------------------------------------------------------------ pans de terrain

    /**
     * Un pan de terrain arrache : emprise rectangulaire aux coins arrondis, centree a (dx, dz) de la cible et
     * orientee de {@code angle} ; profondeur au centre ; tick d'arrachement. {@code secondary} : indice du cratere
     * secondaire ou il retombe, ou -1 s'il est avale par la singularite. Axe et vitesse de rotation pour le client.
     */
    public record Slab(int index, double dx, double dz, double angle, double length, double width, double depth,
                       int tick, int secondary, Vec3 axis, double spin, double turn) {
        public Vec3 center(Vec3 target) { return target.add(dx, 0, dz); }

        /** Le pan retombe pour ouvrir un cratere secondaire. */
        public boolean falls() { return secondary >= 0; }

        /** Instant ou un pan avale disparait dans la singularite. */
        public int swallowTick() { return TENSION + 2 + index % 7 * 2; }
    }

    /** Nombre de pans a cette echelle. */
    public static int slabCount(double scale) {
        return Mth.clamp((int) Math.round(SLABS * scale), 6, 48);
    }

    /** Pans de terrain, identiques cote serveur et client pour une meme graine. */
    public static List<Slab> slabs(long seed, double scale) {
        RandomSource random = RandomSource.create(seed ^ 0x9E3779B97F4A7C15L);
        int count = slabCount(scale);
        double size = size(scale);
        List<Slab> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996323 + random.nextDouble() * .5;
            double distance = CRATER_RADIUS * scale * (.22 + .72 * Math.sqrt((i + .5) / count)) * (.9 + random.nextDouble() * .2);
            double length = (5 + random.nextDouble() * 4) * size, width = (3.5 + random.nextDouble() * 2.5) * size;
            double depth = Math.max(1, (2 + random.nextDouble() * 2.5) * size);
            int tick = TEAR + (int) Math.round((TEAR_END - TEAR - 4) * i / (double) count) + random.nextInt(5);
            Vec3 axis = new Vec3(random.nextGaussian(), random.nextGaussian() * .5, random.nextGaussian()).normalize();
            double spin = (.6 + random.nextDouble() * 1.4) * (random.nextBoolean() ? 1 : -1);
            double turn = Math.PI * (.9 + random.nextDouble() * .7);
            list.add(new Slab(i, Math.cos(angle) * distance, Math.sin(angle) * distance, random.nextDouble() * Math.PI,
                    length, width, depth, tick, i < SECONDARY_CRATERS ? i : -1, axis, spin, turn));
        }
        return list;
    }

    /** Une colonne d'un pan : position du bloc et nombre de couches arrachees sous la surface. */
    public record Column(int x, int z, int depth) {}

    /**
     * Colonnes de blocs d'un pan, de la plus profonde (le centre) aux bords : un bloc de terre qui s'amincit vers
     * ses bords, comme une motte arrachee. Le serveur retire, de la surface de chaque colonne moins
     * {@code depth - 1} jusqu'a {@code SLAB_ABOVE} couches au-dessus, ce que le client a capture pour le dessiner.
     */
    public static List<Column> columns(Slab slab, Vec3 target) {
        Vec3 center = slab.center(target);
        double cos = Math.cos(slab.angle), sin = Math.sin(slab.angle);
        double hl = slab.length / 2, hw = slab.width / 2;
        int bound = (int) Math.ceil(Math.max(hl, hw)) + 1;
        int cx = Mth.floor(center.x), cz = Mth.floor(center.z);
        List<Column> list = new ArrayList<>();
        for (int x = cx - bound; x <= cx + bound; x++) {
            for (int z = cz - bound; z <= cz + bound; z++) {
                double ox = x + .5 - center.x, oz = z + .5 - center.z;
                double u = (ox * cos + oz * sin) / hl, v = (-ox * sin + oz * cos) / hw;
                double shape = Math.pow(Math.abs(u), 3) + Math.pow(Math.abs(v), 3);
                if (shape > 1) continue;
                int depth = (int) Math.max(1, Math.round(slab.depth * (1 - .65 * Math.cbrt(shape))));
                list.add(new Column(x, z, depth));
            }
        }
        // A petite echelle, l'emprise peut tomber entre les centres des blocs : le pan garde au moins sa colonne centrale.
        if (list.isEmpty()) list.add(new Column(cx, cz, (int) Math.max(1, Math.round(slab.depth))));
        return list;
    }

    /**
     * Pose d'un pan arrache a ce tick : position de son pivot et echelle (0 une fois avale ou retombe). {@code rest}
     * est la position du pivot au repos, dans le sol ; {@code landing} le sol du cratere secondaire ou il retombe, a
     * l'instant {@code land} (le tick de ce cratere).
     */
    public record Pose(Vec3 position, double scale, double angle) {}

    public static Pose slabPose(Slab slab, Vec3 target, Vec3 rest, Vec3 landing, int land, float tick, double scale) {
        if (tick < slab.tick) return new Pose(rest, 1, 0);
        double age = tick - slab.tick;
        double sphereY = target.y + SINGULARITY_HEIGHT * scale;
        double orbit = SINGULARITY_RADIUS * scale * 1.9 + 5 * size(scale) + slab.index % 5 * 1.6 * size(scale);
        // L'arrachement : le pan se decolle d'un bloc et demi en tremblant, puis monte en spirale.
        double free = smooth(ramp(age, 0, 10)) * 1.5 * size(scale);
        double u = smooth(ramp(age, 8, TENSION - slab.tick));
        double rest0 = Math.sqrt(slab.dx * slab.dx + slab.dz * slab.dz);
        double start = Math.atan2(slab.dz, slab.dx);
        double around = start + slab.turn * u * Math.signum(slab.spin);
        double radius = Mth.lerp(u, rest0, orbit);
        double height = Mth.lerp(Math.pow(u, .8), rest.y + free, sphereY - 3 * size(scale) + (slab.index % 3 - 1) * 4 * size(scale));
        double turned = slab.spin * (age * .05 + u * 2.5);
        Vec3 spiral = new Vec3(target.x + Math.cos(around) * radius, height, target.z + Math.sin(around) * radius);
        if (!slab.falls()) {
            // Avale : il plonge vers le centre et retrecit en entrant dans la sphere.
            double k = smooth(ramp(tick, slab.swallowTick() - 8, slab.swallowTick()));
            Vec3 core = new Vec3(target.x, sphereY, target.z);
            return new Pose(spiral.lerp(core, k), 1 - k, turned + k * 4 * slab.spin);
        }
        // Retombe : repousse au-dessus de son cratere secondaire pendant la tension, puis s'ecrase a l'instant voulu.
        double out = smooth(ramp(tick, TENSION, FALL - 2));
        Vec3 hover = new Vec3(landing.x, Math.max(landing.y, target.y) + (24 + slab.index % 4 * 3) * scale + 6, landing.z);
        Vec3 held = spiral.lerp(hover, out);
        if (tick < FALL) return new Pose(held, 1, turned);
        double fall = ramp(tick, FALL, land);
        double y = Mth.lerp(fall * fall, held.y, landing.y);
        return new Pose(new Vec3(held.x, y, held.z), tick >= land ? 0 : 1, turned + fall * 2 * slab.spin);
    }
}
