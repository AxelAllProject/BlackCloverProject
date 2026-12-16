package com.blackclover.mod.client.render;

import com.blackclover.mod.client.CombatClient;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Derniere pose dessinee de chaque entite, pour les rendus qui n'ont pas le tableau de pose du modele vanilla
 * ({@link CombatPlayerModel}) : rigs GeckoLib et main de premiere personne. Quand un coup en remplace un autre
 * encore visible, le rendu part de cette pose et rejoint le nouveau clip avec le poids
 * {@link CombatClient.Frame#originWeight()}, au lieu de sauter a la garde puis de s'y fondre.
 *
 * @param <P> pose propre au rendu, jamais modifiee apres {@link #remember}
 */
final class PoseFade<P> {
    private static final class Entry<P> {
        int serial = Integer.MIN_VALUE;
        P last;
        float lastTime = Float.NEGATIVE_INFINITY;
        P origin;
    }

    /** Une pose plus vieille que ce delai, en ticks, ne decrit plus l'entite (hors champ, autre rendu). */
    private static final float STALE_TICKS = 1.5f;
    private final Map<Entity, Entry<P>> entries = new WeakHashMap<>();

    /** Pose de depart du fondu pour ce coup, ou {@code null} : a melanger avec {@code frame.originWeight()}. */
    P origin(Entity entity, CombatClient.Frame frame, float now) {
        Entry<P> entry = entries.computeIfAbsent(entity, e -> new Entry<>());
        if (entry.serial != frame.serial()) {
            entry.serial = frame.serial();
            entry.origin = entry.last != null && now - entry.lastTime <= STALE_TICKS ? entry.last : null;
        }
        return frame.originWeight() > 0 ? entry.origin : null;
    }

    /** Pose memorisee a l'image precedente, ou {@code null} si elle est trop vieille. */
    P last(Entity entity, float now) {
        Entry<P> entry = entries.get(entity);
        return entry != null && now - entry.lastTime <= STALE_TICKS ? entry.last : null;
    }

    /** Memorise la pose finale de cette image. */
    void remember(Entity entity, P pose, float now) {
        Entry<P> entry = entries.computeIfAbsent(entity, e -> new Entry<>());
        entry.last = pose;
        entry.lastTime = now;
    }
}
