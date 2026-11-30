package com.blackclover.mod.magic.light;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Minutage et geometrie des Fleches du jugement, partages tels quels par le serveur (degats,
 * destruction, vol du lanceur), le client (camera, rendu, sons) et la previsualisation Blender
 * ({@code tools/cinematic/previz_judgment.py}). Une seule source : les impacts vus a l'ecran sont
 * ceux qui blessent.
 *
 * <p>Les temps sont en ticks depuis le lancement.</p>
 */
public final class JudgmentTimeline {
    /** Ascension : Licht s'eleve, cercles sous ses pieds, le ciel vire a l'ambre. */
    public static final int ASCEND = 0;
    /** Le sceau s'ouvre dans le ciel et le plafond de pointes se forme. */
    public static final int FIRMAMENT = 24;
    /** Tout se fige, Licht abaisse la main. */
    public static final int SILENCE = 56;
    /** Premiere vague de fleches. */
    public static final int RAIN = 64;
    /** La fleche colossale sort du sceau, apres 3,6 s de pluie. */
    public static final int COLOSSUS = 136;
    /** Elle tombe. */
    public static final int DROP = 148;
    /** Elle frappe le centre : degats finaux et cratere. */
    public static final int IMPACT = 156;
    /** Le sceau se referme. */
    public static final int CLOSE = 168;
    /** Plan aerien sur la zone ravagee, puis Licht reprend le controle et redescend en planant. */
    public static final int RELEASE = 210;
    /** Fin des effets visuels. */
    public static final int END = 236;

    /** Hauteur de vol au-dessus du point de depart. */
    public static final double RISE = 15;
    /** Hauteur minimale du sceau au-dessus du sol vise ; il monte avec le rayon (voir {@link #ceiling}). */
    public static final double CEILING = 40;
    /** Rayon du souffle de la fleche colossale : au-dela, seule la pluie frappe. */
    public static final double BLAST = 40;
    /** Duree de chute d'une fleche, du sceau au sol. */
    public static final int FALL_TICKS = 5;

    private JudgmentTimeline() {}

    /** Une fleche de la pluie. dx, dz : decalage horizontal depuis le centre, en blocs. */
    public record Strike(int tick, double dx, double dz, boolean heavy) {
        /** Instant ou la fleche touche le sol. */
        public int landing() { return tick + FALL_TICKS; }
    }

    /**
     * Point d'impact d'une fleche : le premier obstacle sous le sceau (feuillage et toits compris),
     * lu sur la carte des hauteurs. Meme regle cote serveur et client. MIN_VALUE si rien a frapper.
     */
    public static int ground(net.minecraft.world.level.LevelReader level, int x, int z, double ceiling) {
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
        return y <= level.getMinBuildHeight() || y > ceiling ? Integer.MIN_VALUE : y;
    }

    /** Hauteur du sceau au-dessus du sol vise : un ciel entier pour un royaume entier. */
    public static double ceiling(double radius) {
        return Math.max(CEILING, radius * .45);
    }

    /** Rayon du souffle de la fleche colossale pour un Jugement de ce rayon. */
    public static double blast(double radius) {
        return Math.min(radius, BLAST);
    }

    /**
     * Liste deterministe des fleches : meme graine, meme pluie des deux cotes du reseau. La densite
     * suit la surface jusqu'a vingt-six fois celle d'un cercle de 24 blocs (environ 7 000 fleches) :
     * au-dela, la pluie s'eclaircit plutot que d'ecraser le client.
     */
    public static List<Strike> strikes(long seed, double radius) {
        RandomSource random = RandomSource.create(seed);
        List<Strike> strikes = new ArrayList<>();
        int first = RAIN + 1;
        int last = COLOSSUS + 4;
        int index = 0;
        for (int tick = first; tick <= last; tick++) {
            // La pluie s'intensifie puis s'eclaircit pour laisser place a la fleche colossale.
            double k = (tick - first) / (double) (last - first);
            double density = Math.min(26, Math.max(1, radius * radius / (24 * 24)));
            int count = (int) Math.round((3 + 9 * Math.sin(Math.PI * Math.min(1, k * 1.25))) * density);
            for (int i = 0; i < count; i++, index++) {
                double angle = random.nextDouble() * Mth.TWO_PI;
                double length = radius * Math.sqrt(random.nextDouble());
                strikes.add(new Strike(tick, Math.cos(angle) * length, Math.sin(angle) * length, index % 37 == 7));
            }
        }
        return strikes;
    }

    /** Hauteur du lanceur au-dessus de son point de depart, de 0 a RISE. Apres RELEASE, il plane jusqu'au sol. */
    public static double lift(float age) {
        return RISE * smooth(ramp(age, 2, 30));
    }

    public static double ramp(double t, double from, double to) {
        return Mth.clamp((t - from) / (to - from), 0, 1);
    }

    public static double smooth(double x) { return x * x * (3 - 2 * x); }
}
