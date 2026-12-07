package com.blackclover.mod.magic.gravity;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Minutage et geometrie de l'ultime de Lucifero, la Gravite du Roi demon (docs/gameplay/LUCIFERO.md, section 5),
 * partages tels quels par le serveur (pression, degats, destruction) et le client (camera, rendu, sons). Les temps
 * sont en ticks depuis le relachement de la charge.
 */
public final class DevilKingTimeline {
    /** Charge du joueur, et seuil au-dessous duquel le relachement ne part pas. */
    public static final int CHARGE = 40, MIN_CHARGE = 20;
    /** Portee de visee du joueur, en blocs. */
    public static final double RANGE = 96;

    /** Lucifero s'eleve, la lune vire au sang, la pression tombe sur la zone. */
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

    /** Rayon du cratere principal et de la pression, a l'echelle 1. */
    public static final double CRATER_RADIUS = 64, PRESSURE_RADIUS = 96;
    /** Profondeur du cratere principal a l'echelle 1. */
    public static final double CRATER_DEPTH = 18;
    /** Hauteur de la singularite au-dessus de la cible. */
    public static final double SINGULARITY_HEIGHT = 40;
    /** Hauteur d'elevation de Lucifero. */
    public static final double RISE_HEIGHT = 14;
    /** Plafond des degats par cible (degats de base 90). */
    public static final float DAMAGE_CAP = 140;
    /** Nombre de crateres secondaires. */
    public static final int SECONDARY_CRATERS = 12;

    private DevilKingTimeline() {}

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

    /** Hauteur de la singularite au-dessus de la cible a ce tick (elle tombe entre FALL et IMPACT). */
    public static double singularityHeight(float tick, double scale) {
        if (tick < FALL) return SINGULARITY_HEIGHT * scale;
        return Mth.lerp(Mth.clamp((tick - FALL) / (IMPACT - FALL), 0, 1), SINGULARITY_HEIGHT * scale, 0);
    }
}
