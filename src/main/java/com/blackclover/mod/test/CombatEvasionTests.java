package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.CombatPosture;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgConfig;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Esquive des competences par teleportation : chance, reserve, exclusions et deplacement. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatEvasionTests {
    private CombatEvasionTests() {}

    /** Sur 300 coups legers, la part esquivee suit la chance annoncee, proche de 85 % pour Julius contre Licht. */
    @GameTest(template = "platform", batch = "evasion_chance", timeoutTicks = 20)
    public static void dodgeRateFollowsRankAndGap(GameTestHelper h) {
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        double up = CombatEvasion.chance(julius, licht);
        double down = CombatEvasion.chance(licht, julius);
        h.assertTrue(up >= .849 && up <= .9, "Julius contre Licht : " + up);
        h.assertTrue(down >= .649 && down <= .75, "Licht contre Julius : " + down);
        int dodged = 0;
        for (int i = 0; i < 300; i++) {
            CombatEvasion.clear(julius);
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            if (!spell(julius, licht, 1)) dodged++;
            CombatPosture.clear(julius);
        }
        double rate = dodged / 300.0;
        h.assertTrue(Math.abs(rate - up) < .09, "Taux observe " + rate + " pour " + up);
        h.succeed();
    }

    /** La reserve se vide, un coup trop cher touche toujours, et elle remonte avec le temps. */
    @GameTest(template = "platform", batch = "evasion_reserve", timeoutTicks = 80)
    public static void reserveLimitsDodgesAndRefills(GameTestHelper h) {
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        double max = CombatEvasion.maxReserve(julius);
        h.assertTrue(max >= 140 && max <= 175, "Reserve d'un Empereur-Mage : " + max);
        float heavy = (float) (max / .9 + 5);
        for (int i = 0; i < 20; i++) {
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            h.assertTrue(CombatEvasion.cost(julius, licht, heavy) > max, "Ce coup depasse la reserve");
            h.assertTrue(spell(julius, licht, heavy), "Un coup plus cher que la reserve ne s'esquive pas");
            CombatPosture.clear(julius);
        }
        CombatEvasion.exhaust(julius);
        for (int i = 0; i < 20; i++) {
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            h.assertTrue(spell(julius, licht, 2), "Reserve vide : plus d'esquive");
            CombatPosture.clear(julius);
        }
        h.runAfterDelay(40, () -> {
            double expected = max * 40 / BCConfig.EVASION_RECHARGE.get();
            double value = CombatEvasion.reserve(julius);
            h.assertTrue(Math.abs(value - expected) < max * .02, "Recharge : " + value + " pour " + expected);
            h.succeed();
        });
    }

    /** Ni la melee, ni un mal contracte, ni un combattant brise ; un civil n'a pas de reserve. */
    @GameTest(template = "platform", batch = "evasion_exclusions", timeoutTicks = 20)
    public static void onlySpellsOnAnAbleFighterAreDodged(GameTestHelper h) {
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        for (int i = 0; i < 25; i++) {
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            h.assertTrue(julius.hurt(licht.damageSources().mobAttack(licht), 2), "La melee ne s'esquive pas");
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            boolean[] hit = {false};
            CombatEvasion.unavoidable(() -> hit[0] = spell(julius, licht, 2));
            h.assertTrue(hit[0], "Un mal deja contracte ne s'esquive pas");
            CombatPosture.clear(julius);
        }
        h.assertTrue(CombatPosture.add(julius, CombatPosture.max(julius)), "La posture doit se briser");
        for (int i = 0; i < 25; i++) {
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            h.assertTrue(spell(julius, licht, 2), "Pas d'esquive pendant un brise-garde");
        }
        var civilian = FakePlayerFactory.getMinecraft(h.getLevel());
        h.assertTrue(CombatEvasion.maxReserve(civilian) == 0 && CombatEvasion.chance(civilian, licht) == 0,
                "Un civil ne peut pas esquiver Licht");
        h.succeed();
    }

    /** Le premier sort esquive fait sauter de cote, hors de la ligne, sans degats ; l'Agilite aide, plafonnee. */
    @GameTest(template = "platform", batch = "evasion_jump", timeoutTicks = 20)
    public static void dodgeJumpsAsideAndSparesTheGrace(GameTestHelper h) {
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(4, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(4, 2, 6));
        var start = julius.position();
        boolean dodged = false;
        for (int i = 0; i < 40 && !dodged; i++) {
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            CombatPosture.clear(julius);
            dodged = !spell(julius, licht, 2);
        }
        h.assertTrue(dodged, "Quarante coups sans esquive a 85 %");
        double moved = julius.position().distanceTo(start);
        h.assertTrue(moved > 1.2 && moved < 4, "Saut d'esquive de cote : " + moved);
        h.assertTrue(h.getLevel().noCollision(julius), "La place d'arrivee est libre");
        double left = CombatEvasion.reserve(julius);
        for (int i = 0; i < 5; i++) {
            julius.invulnerableTime = 0;
            h.assertTrue(!spell(julius, licht, 2), "Le meme coup ne revient pas pendant le delai de grace");
        }
        h.assertTrue(CombatEvasion.reserve(julius) == left, "Le delai de grace ne coute rien");
        h.succeed();
    }

    /** Un point d'Agilite ajoute 0,2 point et 1 % de reserve par point, sans jamais depasser les plafonds. */
    @GameTest(template = "platform", batch = "evasion_agility", timeoutTicks = 20)
    public static void agilityHelpsWithinItsCaps(GameTestHelper h) {
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(4, 2, 4));
        var player = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(
                java.util.UUID.randomUUID(), "agility"));
        var data = ManaCapability.get(player).orElseThrow(IllegalStateException::new);
        for (int tick = 0; tick < 2000; tick++) {
            data.rpg().train(RpgStat.AGILITY, (long) tick * RpgConfig.TRAIN_INTERVAL.get());
        }
        double points = com.blackclover.mod.rpg.RpgStats.personalPoints(player, RpgStat.AGILITY);
        h.assertTrue(data.rpg().trained(RpgStat.AGILITY) > 0 && points > 0, "L'entrainement doit donner de l'Agilite");
        double expected = Math.min(BCConfig.EVASION_AGILITY_CHANCE_MAX.get(), points * BCConfig.EVASION_AGILITY_CHANCE.get());
        // Contre soi-meme, aucun ecart de grade : un civil part de 0 %, il ne reste que l'Agilite.
        double chance = CombatEvasion.chance(player, player) * 100;
        h.assertTrue(Math.abs(chance - expected) < .01, "Chance par l'Agilite : " + chance + " pour " + expected);
        h.assertTrue(CombatEvasion.maxReserve(player) == 0, "L'Agilite seule ne donne pas de reserve a un civil");
        h.assertTrue(CombatEvasion.chance(licht, player) <= BCConfig.EVASION_CHANCE_MAX.get() / 100,
                "Personne n'est intouchable");
        h.succeed();
    }

    private static boolean spell(RpgNpcEntity target, RpgNpcEntity caster, float damage) {
        return target.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
    }

    private static RpgNpcEntity fighter(GameTestHelper h, EntityType<? extends RpgNpcEntity> type, BlockPos pos) {
        RpgNpcEntity npc = h.spawnWithNoFreeWill(type, pos);
        npc.setOnGround(true);
        npc.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        npc.setHealth(npc.getMaxHealth());
        return npc;
    }
}
