package com.blackclover.mod.client;

/** Etat des effets d'ecran (tremblement, flash, arret sur image). Sans dependance client : appele depuis le paquet. */
public final class ScreenFx {
    static float shake;
    static int shakeTicks;
    static int shakeTotal;
    static float flash;
    static int flashColor = 0xC7EFFF;
    static int hitstopTicks;
    static int hitstopTotal;

    private ScreenFx() {}

    public static void trigger(float intensity, int ticks, float flashAlpha, int hitstop, int color) {
        if (intensity > 0 && ticks > 0 && (intensity >= shake * shakeTicks / Math.max(1f, shakeTotal))) {
            shake = intensity;
            shakeTicks = ticks;
            shakeTotal = ticks;
        }
        if (flashAlpha > flash) {
            flash = Math.min(1f, flashAlpha);
            flashColor = color & 0xFFFFFF;
        }
        if (hitstop > hitstopTicks) {
            hitstopTicks = hitstop;
            hitstopTotal = hitstop;
        }
    }

    static void tick() {
        if (shakeTicks > 0) shakeTicks--;
        flash = Math.max(0, flash - 0.06f);
        if (hitstopTicks > 0) hitstopTicks--;
    }

    static void clear() {
        shakeTicks = 0;
        flash = 0;
        hitstopTicks = 0;
    }
}
