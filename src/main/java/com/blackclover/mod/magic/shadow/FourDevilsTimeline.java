package com.blackclover.mod.magic.shadow;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Minutage et geometrie de l'Union des quatre demons (docs/gameplay/NACHT.md, section 5), partages tels quels par le
 * serveur (forme, degats, tranchee) et le client (betes, camera, sons). Temps en ticks depuis le relachement.
 */
public final class FourDevilsTimeline {
    /** Charge du joueur, et seuil au-dessous duquel le relachement ne part pas. */
    public static final int CHARGE = 40, MIN_CHARGE = 20;

    /** L'ombre a recouvert le sol ; les quatre betes se dressent. */
    public static final int RISE = 30;
    /** Les betes plongent sur lui. */
    public static final int PLUNGE = 80;
    /** Elles se fondent en lui : la forme apparait. */
    public static final int MERGE = 100;
    /** Un bouclier s'etire et devient l'epee. */
    public static final int SWORD = 110;
    /** La taille part. */
    public static final int SLASH = 140;
    /** Nacht est rendu a lui-meme. */
    public static final int RELEASE = 170;
    /** Fin des effets visuels. */
    public static final int END = 190;

    /** L'ombre au sol, puis la distance et la hauteur des betes. */
    public static final double SHADOW_RADIUS = 64, BEAST_DISTANCE = 24, BEAST_HEIGHT = 26;
    /** La lame d'ombre : portee, demi-largeur, blocs parcourus par tick. */
    public static final double LENGTH = 96, HALF_WIDTH = 30, SPEED = 8;
    /** Ticks que met la lame pour parcourir sa portee. */
    public static final int FLIGHT = (int) Math.ceil(LENGTH / SPEED);
    /** Tranchee centrale : demi-largeur et profondeur. Le reste de la largeur est rase au niveau du sol, sur cette hauteur. */
    public static final double TRENCH_HALF = 6, TRENCH_DEPTH = 8;
    public static final int SHEAR_HEIGHT = 26;
    /** Plafond des degats par cible. */
    public static final float DAMAGE_CAP = 140;

    private FourDevilsTimeline() {}

    /** Axe de la taille. */
    public static Vec3 heading(float yaw) { return Vec3.directionFromRotation(0, yaw); }

    /** Distance deja parcourue par la lame ; 0 avant la taille. */
    public static double front(float time) { return Mth.clamp((time - SLASH) * SPEED, 0, LENGTH); }

    /** Bete {@code index} (Canis, Equus, Felis, Gallus) : devant a gauche, devant a droite, puis derriere. */
    public static Vec3 beast(Vec3 origin, float yaw, int index) {
        float turn = switch (index) {
            case 0 -> -48;
            case 1 -> 48;
            case 2 -> 138;
            default -> -138;
        };
        return origin.add(heading(yaw + turn).scale(BEAST_DISTANCE));
    }
}
