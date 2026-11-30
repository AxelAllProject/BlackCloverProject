package com.blackclover.mod.anim;

import com.blackclover.mod.combat.CombatStyle;
import net.minecraft.world.entity.LivingEntity;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Déclenchement d'un clip de la bibliothèque depuis le serveur.
 *
 * <p>Le lecteur d'Epic Fight synchronise lui-même l'animation vers les clients qui observent
 * l'entité, comme le fait déjà le dash au sol. Aucun état de combat, d'endurance ou de progression
 * d'Epic Fight n'est lu ni écrit : la fonction se limite à poser un clip sur une armature.
 *
 * <p>Seules les entités disposant d'un patch Epic Fight sont concernées : les joueurs et les mobs
 * que ce mod équipe. Nos PNJ GeckoLib n'en ont pas et restent sur le chemin Bedrock existant.
 */
public final class PhysicalAnimations {
    private PhysicalAnimations() {}

    /** Joue le clip lié à cet emplacement. Retourne {@code false} si rien n'est lié ou jouable. */
    public static boolean play(LivingEntity entity, CombatStyle style, int slot) {
        if (entity == null || entity.level().isClientSide()) return false;
        AnimationAccessor<StaticAnimation> clip = PhysicalAnimationLibrary.accessor(style, slot);
        if (clip == null) return false;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
        if (patch == null) return false;
        patch.playAnimationSynchronized(clip, 0);
        return true;
    }

    /** Un emplacement de la bibliothèque est disponible pour ce style. */
    public static boolean bound(CombatStyle style, int slot) {
        return PhysicalAnimationLibrary.accessor(style, slot) != null;
    }
}
