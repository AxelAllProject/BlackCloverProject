package com.blackclover.mod.client.render;

import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationProcessor;

/**
 * Remise au repos des os poses a la main.
 *
 * GeckoLib remet chaque image au repos (ou a la cle de l'animation en cours) tout os que l'image precedente n'a pas
 * marque comme modifie, puis efface les marques avant {@code setCustomAnimations}. Un os que nos poses touchent
 * ({@code setRotX}...) garde donc sa marque jusqu'a l'image suivante, ou GeckoLib ne le remet pas au repos : un ajout
 * ({@code getRotX() + angle}) s'additionne alors d'image en image. C'est ce qui pliait la tete (regard) et faisait
 * tourner en boucle le buste, et la tete avec lui, d'un personnage accroupi.
 *
 * Effacer les marques de tous les os avant chaque tick d'animation rend chaque pose absolue. Fonction sans classe
 * cliente, pour que les GameTests la verifient avec le vrai processeur de GeckoLib.
 */
public final class BoneMarks {
    private BoneMarks() {}

    public static void release(AnimationProcessor<?> processor) {
        for (CoreGeoBone bone : processor.getRegisteredBones()) bone.resetStateChanges();
    }
}
