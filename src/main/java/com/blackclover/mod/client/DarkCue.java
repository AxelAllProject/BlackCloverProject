package com.blackclover.mod.client;

/**
 * Instants visuels de la magie des tenebres, decides par le serveur et joues par {@link DarkFx}.
 * Sans dependance client : un paquet peut l'importer sur un serveur dedie, comme {@link ScreenFx}.
 * L'ordre est celui de l'encodage : ajouter en fin de liste.
 *
 * <p>Notations : o = lanceur, s = start, e = end, t = ticks, v = value. Un champ non cite est ignore.</p>
 */
public enum DarkCue {
    /** Tick 0 de dark_cloaked_slash. o, t = 5. */
    SLASH_WINDUP,
    /** Tick 5. o, s = main, e = fin reelle de l'onde (mur ou 28 blocs). */
    SLASH_WAVE,
    /** Cible touchee par un sort. s = point, e = s + direction du coup, v = taille (1 par defaut). */
    HIT,
    /** Mur touche. s = point, e = s + direction incidente, v = taille. */
    WALL,
    /** Tick 0 de death_thrust. o, t = 9. */
    THRUST_WINDUP,
    /** Tick 9. o, s = depart, e = fin reelle du souffle (ou de la pointe), v = 1 si une cible est touchee, sinon 0. */
    THRUST,
    /** Debut de ki_perception. o, t = 80, v = charges restantes. */
    KI_STANCE,
    /** Esquive. o, s = pieds avant, e = pieds apres, t = pose (POSE_*), v = charges restantes. */
    KI_DODGE,
    /** Riposte, 4 ticks apres l'esquive. o, s = main, e = cible. */
    KI_RIPOSTE,
    /** Fin anticipee de la posture. o. */
    KI_END,
    /** Tick 0 de black_hole. o, s = centre, t = 44. */
    HOLE_OPEN,
    /** Tick 44. o, s = centre, v = rayon (3,5). */
    HOLE_IMPLODE,
    /** Tick 0 de black_moon. o, t = 16. */
    MOON_WINDUP,
    /** Tick 16. o. La Lune elle-meme est l'entite, lue par DarkEffectRenderer. */
    MOON_RISE,
    /** Projectile absorbe. o, s = position du projectile. */
    MOON_ABSORB,
    /** Preparation de la Lune interrompue. o. */
    MOON_FAIL,
    /** Debut de charge de dimension_slash. o, t = 40, v = ticks minimaux (20). */
    DIM_CHARGE,
    /** Relachement valide, tick 0. o, s = yeux, e = s + direction figee x portee, t = 10. */
    DIM_RELEASE,
    /** Tick 10. o, s = origine figee, e = fin reelle du segment, t = 12 (fermeture). */
    DIM_CUT,
    /** Tick 22. o, s et e de DIM_CUT. */
    DIM_CLOSE,
    /** Charge annulee, sans cout. o. */
    DIM_CANCEL,
    /** Gel, mort, dimension, changement de magie : retire tout etat visuel du lanceur. o. */
    CLEAR;

    /** Poses d'une esquive : pas de cote, pas de cote puis riposte, ou aucune (un autre sort est en cours). */
    public static final int POSE_DODGE = 0, POSE_RIPOSTE = 1, POSE_NONE = 2;
}
