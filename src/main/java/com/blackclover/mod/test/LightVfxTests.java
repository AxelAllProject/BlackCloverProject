package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.LightVfxPhases;
import com.blackclover.mod.magic.light.LightForm;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La frise visuelle des techniques de lumiere ({@link LightVfxPhases}) reste calee sur la frise serveur
 * de {@code .maestro/lots/lumiere-refonte/11-competences.md}. Calcul pur : aucun monde n'est modifie.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class LightVfxTests {
    private LightVfxTests() {}

    @GameTest(template = "platform", batch = "light_vfx", timeoutTicks = 5)
    public static void lightVfxTimelineFollowsTheServerTicks(GameTestHelper h) {
        // Eclair : chaque orbe s'etire deux ticks avant son faisceau, et toutes s'eteignent avec le sort.
        int[][] beams = {{14, 17, 20, 23, 26}, {8, 10, 12, 14, 16}, {14, 17, 20, 23, 26}};
        for (LightForm form : LightForm.values()) {
            for (int k = 0; k < LightVfxPhases.FLASH_ORBS; k++) {
                int lifetime = form.pace.flashLife(k), spawn = form.pace.flashSpawnTick(k), beam = beams[form.ordinal()][k];
                h.assertTrue(LightVfxPhases.flashIndex(form, lifetime) == k, "Flash orb index must come from its lifetime");
                h.assertTrue(spawn + LightVfxPhases.flashBeamAge(form, k) == beam, form + ": flash beam must match the server tick");
                h.assertTrue(LightVfxPhases.flashDropAge(form, k) > 0 && spawn + LightVfxPhases.flashDropAge(form, k) == beam - 2,
                        form + ": flash drop must precede the beam by 2 ticks");
                h.assertTrue(spawn + lifetime == form.pace.flashEnd(), "Every flash orb must vanish at the end of the technique");
            }
        }
        h.assertTrue(LightVfxPhases.flashIndex(LightForm.BASE, 16) == -1 && LightVfxPhases.flashIndex(LightForm.BASE, 24) == -1,
                "An orb outside the timeline must not stretch into a drop");

        // Rayon : filet, plein au toucher (t - R = 4), filament a 12, rien apres 22.
        h.assertTrue(Math.abs(LightVfxPhases.shaftWidth(0) - .3f / 2.6f) < 1e-4, "The shaft must start as a thread");
        h.assertTrue(LightVfxPhases.shaftWidth(LightVfxPhases.shaftTime(4, 22)) == 1, "The shaft must be full at the hit");
        h.assertTrue(!LightVfxPhases.shaftFilament(11.9f) && LightVfxPhases.shaftFilament(12), "Filament starts at tick 12");
        h.assertTrue(LightVfxPhases.shaftAlpha(LightVfxPhases.shaftTime(22, 22)) <= 1e-4, "The shaft must be gone at tick 22");
        h.assertTrue(Math.abs(LightVfxPhases.shaftTime(5, 10) - 11) < 1e-4, "A shorter lifetime must scale the rhythm");

        // Soin : dispersion sur les 6 derniers ticks de l'effet (36 a 41 pour une vie de 42).
        h.assertTrue(LightVfxPhases.healRadius(35.9f, 42) < .5f, "Pearls must have converged before the last heal");
        h.assertTrue(LightVfxPhases.healRadius(42, 42) > 1.7f, "Pearls must spread out after the heal");
        h.assertTrue(LightVfxPhases.healAlpha(42, 42, 0, 24) <= 1e-4, "Pearls must be gone with the effect");
        h.assertTrue(LightVfxPhases.healAlpha(0, 42, 23, 24) == 0 && LightVfxPhases.healAlpha(10, 42, 23, 24) == 1,
                "Pearls must appear one after another over 8 ticks");
        h.succeed();
    }
}
