package com.blackclover.mod.mobility;

import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Armatures;

import java.util.EnumMap;
import java.util.Map;

public final class EpicFightMobilityAnimations {
    private static final Map<DashDirection, AnimationAccessor<StaticAnimation>> CLIPS = new EnumMap<>(DashDirection.class);

    private EpicFightMobilityAnimations() {}

    /** Enregistre les clips de ruée sur le builder commun ouvert par {@code EpicFightAnimationRegistry}. */
    public static void register(AnimationBuilder builder) {
        for (DashDirection direction : DashDirection.values()) {
            CLIPS.put(direction, builder.nextAccessor("biped/mobility/dash_" + direction.clip,
                    accessor -> new StaticAnimation(.025f, false, accessor, Armatures.BIPED)));
        }
    }

    static AnimationAccessor<StaticAnimation> clip(DashDirection direction) {
        return CLIPS.get(direction);
    }

    public static boolean isPlaying(Animator animator) {
        for (var clip : CLIPS.values()) {
            if (animator.getPlayer(clip).filter(animation -> !animation.isEnd()).isPresent()) return true;
        }
        return false;
    }
}
