package com.blackclover.mod.client.render;

import com.blackclover.mod.client.CombatClient;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationProcessor;

/**
 * Joue un clip de melee partage sur un rig GeckoLib (Yami, Patry, Lucifero, Julius).
 *
 * Les clips cuits donnent des rotations et des decalages en espace du modele vanilla, ou chaque partie est a la
 * racine. GeckoLib differe sur trois points :
 * <ul>
 *   <li>il dessine sans le {@code scale(-1, -1, 1)} du rendu vanilla : une rotation vanilla (x, y, z) devient
 *       (-x, -y, z), et un decalage (x, y, z) devient la position d'os (x, -y, z) ;</li>
 *   <li>la tete et les bras sont enfants du buste : leur rotation est ramenee dans le repere du buste ;</li>
 *   <li>le buste pivote a la taille et non au cou : son decalage est recalcule pour que le cou tombe au meme
 *       endroit que dans le clip.</li>
 * </ul>
 */
final class GeoCombatPose {
    /**
     * Rig GeckoLib qui joue les clips.
     *
     * @param legacy   signes des anciens clips Bedrock, non cuits, propres a chaque rig
     * @param weapon   os de la lame, enfant du bras droit
     * @param legRight os de la jambe droite du personnage (celui de Yami s'appelle leg_left)
     * @param waist    hauteur du pivot du buste sous le cou, en pixels
     * @param armRight os du bras droit du personnage (celui de Nacht s'appelle arm_left)
     */
    record Rig(Vector3f legacy, String weapon, String legRight, String legLeft, float waist, String armRight, String armLeft) {
        Rig(Vector3f legacy, String weapon, String legRight, String legLeft, float waist) {
            this(legacy, weapon, legRight, legLeft, waist, "arm_right", "arm_left");
        }

        /** Avant-bras, enfant du bras : present sur Yami et Lucifero, qui plient alors les coudes du clip. */
        String forearmRight() { return "fore" + armRight; }

        String forearmLeft() { return "fore" + armLeft; }
    }

    static final Rig YAMI = new Rig(new Vector3f(-1, 1, -1), "weapon", "leg_left", "leg_right", 11);
    static final Rig PATRY = new Rig(new Vector3f(-1, -1, 1), "sword", "leg_right", "leg_left", 11);
    /** Lucifero : rig de Yami, jambes nommees du bon cote, mains nues (pas d'os de lame). */
    static final Rig LUCIFERO = new Rig(new Vector3f(-1, 1, -1), "weapon", "leg_right", "leg_left", 11);
    /** Julius : buste pivote a 12 pixels sous le cou, jambes du bon cote, mains nues. */
    static final Rig JULIUS = new Rig(new Vector3f(-1, 1, -1), "weapon", "leg_right", "leg_left", 12);

    /** PNJ nommes non jouables ({@code tools/make_first_bosses.py}) : jambes du bon cote, pivot du buste a 11 pixels. */
    static final Rig NAMED = new Rig(new Vector3f(-1, 1, -1), "weapon", "leg_right", "leg_left", 11);

    /** Derniere pose des os de combat de chaque entite : rotation (x, y, z) puis position (x, y, z). */
    private static final PoseFade<float[][]> FADE = new PoseFade<>();

    private GeoCombatPose() {}

    /**
     * Pose le clip, puis fond depuis la pose deja affichee si ce coup en remplace un autre : sans ce fondu, le rig
     * repartait de l'animation de base a chaque coup enchaine.
     */
    static void apply(AnimationProcessor<?> processor, CombatAnimations.Clip clip, CombatClient.Frame frame, Rig rig,
                      Entity entity, float partialTick) {
        CoreGeoBone[] bones = {processor.getBone("body"), processor.getBone("head"), processor.getBone(rig.armRight()),
                processor.getBone(rig.armLeft()), processor.getBone(rig.legRight()), processor.getBone(rig.legLeft()),
                processor.getBone(rig.weapon()), processor.getBone(rig.forearmRight()), processor.getBone(rig.forearmLeft())};
        float now = entity.level().getGameTime() + partialTick;
        rest(bones, FADE.last(entity, now));
        pose(processor, clip, frame, rig);
        float[][] origin = FADE.origin(entity, frame, now);
        float fade = frame.originWeight();
        float[][] shown = new float[bones.length][];
        for (int i = 0; i < bones.length; i++) {
            CoreGeoBone bone = bones[i];
            if (bone == null) continue;
            if (origin != null && origin[i] != null && fade > 0) {
                float[] o = origin[i];
                set(bone, rotation(bone).slerp(new Quaternionf().rotationZYX(o[2], o[1], o[0]), fade));
                bone.setPosX(Mth.lerp(fade, bone.getPosX(), o[3]));
                bone.setPosY(Mth.lerp(fade, bone.getPosY(), o[4]));
                bone.setPosZ(Mth.lerp(fade, bone.getPosZ(), o[5]));
            }
            shown[i] = new float[]{bone.getRotX(), bone.getRotY(), bone.getRotZ(), bone.getPosX(), bone.getPosY(), bone.getPosZ()};
        }
        FADE.remember(entity, shown, now);
        SwordBladeTrail.geo(entity, frame, clip, bones[6], partialTick);
    }

    /**
     * Un os qu'aucune animation GeckoLib n'ecrit (bras, jambes, lame hors de l'animation de base) garde la valeur
     * posee a l'image precedente : le fondu de sortie partait alors de la pose de combat elle-meme, restait fige
     * jusqu'a la fin, puis sautait au repos. Un tel os est ramene a sa pose de repos avant d'y meler le clip.
     */
    private static void rest(CoreGeoBone[] bones, float[][] last) {
        if (last == null) return;
        for (int i = 0; i < bones.length; i++) {
            CoreGeoBone bone = bones[i];
            float[] l = last[i];
            if (bone == null || l == null) continue;
            if (bone.getRotX() != l[0] || bone.getRotY() != l[1] || bone.getRotZ() != l[2]
                    || bone.getPosX() != l[3] || bone.getPosY() != l[4] || bone.getPosZ() != l[5]) continue;
            var initial = bone.getInitialSnapshot();
            bone.setRotX(initial.getRotX());
            bone.setRotY(initial.getRotY());
            bone.setRotZ(initial.getRotZ());
            bone.setPosX(initial.getOffsetX());
            bone.setPosY(initial.getOffsetY());
            bone.setPosZ(initial.getOffsetZ());
        }
    }

    private static void pose(AnimationProcessor<?> processor, CombatAnimations.Clip clip, CombatClient.Frame frame, Rig rig) {
        float weight = frame.blend();
        float progress = frame.progress();
        if (!clip.baked()) {
            Vector3f s = rig.legacy();
            blend(processor.getBone("body"), clip.sample("body", progress), weight, s);
            blend(processor.getBone(rig.armRight()), clip.sample("arm_right", progress), weight, s);
            blend(processor.getBone(rig.armLeft()), clip.sample("arm_left", progress), weight, s);
            blend(processor.getBone(rig.legRight()), clip.sample("leg_right", progress), weight, s);
            blend(processor.getBone(rig.legLeft()), clip.sample("leg_left", progress), weight, s);
            blend(processor.getBone(rig.weapon()), clip.sample("weapon", progress), weight, s);
            return;
        }
        CoreGeoBone body = processor.getBone("body");
        CoreGeoBone head = processor.getBone("head");
        Quaternionf before = body == null ? new Quaternionf() : rotation(body);
        Quaternionf torso = new Quaternionf(before);
        if (body != null) {
            Quaternionf authored = CombatPlayerModel.rotation(clip.sample("body", progress));
            set(body, before.slerp(geo(authored), weight, torso));
            // Cou du clip = taille + decalage + buste tourne autour de la taille.
            Vector3f neck = new Vector3f(0, -rig.waist(), 0);
            Vector3f offset = clip.position("body", progress).add(neck).sub(authored.transform(new Vector3f(neck)));
            move(body, offset, weight);
        }
        Quaternionf toTorso = new Quaternionf(torso).conjugate();
        boolean bentRight = arm(processor.getBone(rig.armRight()), processor.getBone(rig.forearmRight()), clip, "arm_right",
                progress, weight, before, toTorso);
        arm(processor.getBone(rig.armLeft()), processor.getBone(rig.forearmLeft()), clip, "arm_left", progress, weight,
                before, toTorso);
        if (head != null) {
            // Comme le modele vanilla : regard compose avec la tete du clip.
            Quaternionf look = rotation(head);
            Quaternionf current = new Quaternionf(before).mul(look);
            Quaternionf target = new Quaternionf(look).mul(geo(CombatPlayerModel.rotation(clip.sample("head", progress))));
            set(head, new Quaternionf(toTorso).mul(current.slerp(target, weight)));
        }
        leg(processor.getBone(rig.legRight()), clip, "leg_right", progress, weight);
        leg(processor.getBone(rig.legLeft()), clip, "leg_left", progress, weight);
        CoreGeoBone weapon = processor.getBone(rig.weapon());
        if (weapon != null) {
            // Rotation deja relative au bras (ou a l'avant-bras plie) : seul le changement de repere s'applique.
            Quaternionf current = rotation(weapon);
            Vector3f wrist = bentRight ? clip.limb("weapon", progress) : clip.sample("weapon", progress);
            set(weapon, current.slerp(geo(CombatPlayerModel.rotation(wrist)), weight));
        }
    }

    /**
     * Les bras sont enfants du buste : la rotation du clip, donnee a la racine, est ramenee dans son repere. Un rig qui
     * a un avant-bras joue le bras plie du clip ; les autres, le bras redresse. Rend vrai si le coude est plie.
     */
    private static boolean arm(CoreGeoBone bone, CoreGeoBone forearm, CombatAnimations.Clip clip, String name,
                               float progress, float weight, Quaternionf before, Quaternionf toTorso) {
        if (bone == null) return false;
        boolean bent = forearm != null && clip.bends(name);
        Quaternionf current = new Quaternionf(before).mul(rotation(bone));
        Vector3f angles = bent ? clip.limb(name, progress) : clip.sample(name, progress);
        set(bone, new Quaternionf(toTorso).mul(current.slerp(geo(CombatPlayerModel.rotation(angles)), weight)));
        if (forearm != null) {
            Quaternionf elbow = bent ? geo(CombatAnimations.elbow(clip.bend(name, progress))) : new Quaternionf();
            set(forearm, rotation(forearm).slerp(elbow, weight));
        }
        return bent;
    }

    private static void leg(CoreGeoBone bone, CombatAnimations.Clip clip, String name, float progress, float weight) {
        if (bone == null) return;
        Quaternionf current = rotation(bone);
        set(bone, current.slerp(geo(CombatPlayerModel.rotation(clip.sample(name, progress))), weight));
        move(bone, clip.position(name, progress), weight);
    }

    /** Rotation du repere vanilla vers celui de GeckoLib : conjugaison par le demi-tour autour de Z. */
    private static Quaternionf geo(Quaternionf vanilla) {
        return new Quaternionf(-vanilla.x, -vanilla.y, vanilla.z, vanilla.w);
    }

    /** Decalage vanilla en pixels ; GeckoLib translate de (-posX, posY, posZ) sans retourner le modele. */
    private static void move(CoreGeoBone bone, Vector3f offset, float weight) {
        bone.setPosX(Mth.lerp(weight, bone.getPosX(), offset.x));
        bone.setPosY(Mth.lerp(weight, bone.getPosY(), -offset.y));
        bone.setPosZ(Mth.lerp(weight, bone.getPosZ(), offset.z));
    }

    private static void blend(CoreGeoBone bone, Vector3f angles, float weight, Vector3f signs) {
        if (bone == null) return;
        Quaternionf target = new Quaternionf().rotationZYX(signs.z * angles.z, signs.y * angles.y, signs.x * angles.x);
        set(bone, rotation(bone).slerp(target, weight));
    }

    /** GeckoLib tourne un os en Z, puis Y, puis X : la meme composition que {@code rotationZYX}. */
    private static Quaternionf rotation(CoreGeoBone bone) {
        return new Quaternionf().rotationZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX());
    }

    private static void set(CoreGeoBone bone, Quaternionf rotation) {
        Vector3f angles = ZyxAngles.of(rotation);
        bone.setRotX(angles.x);
        bone.setRotY(angles.y);
        bone.setRotZ(angles.z);
    }
}
