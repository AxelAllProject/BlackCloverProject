package com.blackclover.mod.mobility;

import com.blackclover.mod.BlackClover;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationRegistryEvent;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Armatures;

import java.util.EnumMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = BlackClover.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EpicFightMobilityAnimations {
    private static final Map<DashDirection, AnimationAccessor<StaticAnimation>> CLIPS = new EnumMap<>(DashDirection.class);

    private EpicFightMobilityAnimations() {}

    @SubscribeEvent
    public static void register(AnimationRegistryEvent event) {
        event.newBuilder(BlackClover.MODID, builder -> {
            for (DashDirection direction : DashDirection.values()) {
                CLIPS.put(direction, builder.nextAccessor("biped/mobility/dash_" + direction.clip,
                        accessor -> new StaticAnimation(.025f, false, accessor, Armatures.BIPED)));
            }
        });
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
