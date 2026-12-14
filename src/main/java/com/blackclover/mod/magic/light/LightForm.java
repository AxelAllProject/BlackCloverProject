package com.blackclover.mod.magic.light;

import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import net.minecraft.world.entity.LivingEntity;

/**
 * Forme de Patry vue par ses sorts : les six techniques gardent leur ordre et leurs identifiants, seuls changent leur
 * frise, leur portee, leur couleur et leur effet en plus (docs/gameplay/PATRY.md). L'etat lui-meme appartient au socle
 * commun ({@link Forms}) ; ceci n'en est que la lecture. L'ordinal est transmis aux clients : ajouter en fin de liste.
 */
public enum LightForm {
    BASE(1, 1, Pace.NORMAL),
    /** Lumiere demoniaque : deux fois plus vive, plus longue. */
    DARK(1.2, 1, new Pace(5, 1, 3, 18, new int[]{4, 8, 12, 16, 20, 25}, 34, 30, 3, 8, 2, 20, 15)),
    /** Protecteur d'Elysia : memes frises, terrain menage. */
    GUARDIAN(1, .5, Pace.NORMAL);

    /**
     * Frise des techniques, en ticks depuis le lancement.
     *
     * @param swordFirst    premier tir des lames
     * @param armStep       ecart entre deux des quatre vagues d'armement
     * @param swordsPerTick lames tirees par tick
     * @param whipLength    longueur du fouet, en blocs
     * @param flashSpawn    naissance de la premiere orbe
     * @param shaftCharge   charge du rayon pour un PNJ
     */
    public record Pace(int swordFirst, int armStep, int swordsPerTick, int swordEnd, int[] whipCracks, int whipEnd,
                       double whipLength, int flashSpawn, int flashFirst, int flashInterval, int flashEnd, int shaftCharge) {
        static final Pace NORMAL = new Pace(10, 2, 2, 30, new int[]{5, 11, 17, 23, 29, 36}, 48, 24, 7, 14, 3, 30, 23);

        public int swordLast() { return swordFirst + swordCycle() - 1; }
        /** Les lames convergees ouvrent un cratere deux ticks apres la derniere. */
        public int swordCrater() { return swordLast() + 2; }
        /** Ticks pour tirer les vingt-quatre lames : duree d'un rearmement en rafale. */
        public int swordCycle() { return (LightCombat.SWORD_COUNT + swordsPerTick - 1) / swordsPerTick; }
        /** Duree de vie de l'orbe {@code k} : le client en deduit son indice. Toutes s'eteignent ensemble. */
        public int flashLife(int k) { return flashEnd - flashSpawn - k; }
        public int flashSpawnTick(int k) { return flashSpawn + k; }
        public int flashBeamTick(int k) { return flashFirst + k * flashInterval; }
    }

    /** Multiplicateur de portee des techniques. */
    public final double range;
    /** Part de la destruction du terrain. */
    public final double terrain;
    public final Pace pace;

    LightForm(double range, double terrain, Pace pace) {
        this.range = range;
        this.terrain = terrain;
        this.pace = pace;
    }

    /** Forme en cours, cote serveur. */
    public static LightForm of(LivingEntity caster) { return of(Forms.active(caster)); }

    public static LightForm of(Form form) {
        if (form == null) return BASE;
        return form == LightForms.DARK_ELF ? DARK : form == LightForms.PROTECTOR ? GUARDIAN : BASE;
    }

    public static LightForm byOrdinal(int index) { return index > 0 && index < values().length ? values()[index] : BASE; }

    /** Vitesse du clip d'une technique dans cette forme : le geste suit la frise. */
    public float clipSpeed(String spell) {
        if (this != DARK) return 1;
        return switch (spell) {
            case "light_sword_of_judgment" -> 1.8f;
            case "bright_judgment_whip" -> 1.42f;
            case "heaven_splitting_flash" -> 1.6f;
            case "light_shaft_of_divine_punishment" -> 1.4f;
            default -> 1;
        };
    }
}
