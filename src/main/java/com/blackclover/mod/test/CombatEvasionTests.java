package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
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

/** Esquive par teleportation depuis la garde d'esquive : chance, reserve, exclusions et deplacement. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatEvasionTests {
    private CombatEvasionTests() {}

    /**
     * Sur 300 coups legers, la part esquivee suit la chance annoncee : environ 82 % pour Julius (8) contre Licht
     * (Legendaire, 7,5), le demi-palier d'ecart valant la moitie des points d'ecart.
     */
    @GameTest(template = "platform", batch = "evasion_chance", timeoutTicks = 20)
    public static void dodgeRateFollowsRankAndGap(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        guard(h, julius, licht);
        h.runAfterDelay(PARRY_CLOSED, () -> dodgeRate(h, julius, licht));
    }

    private static void dodgeRate(GameTestHelper h, RpgNpcEntity julius, RpgNpcEntity licht) {
        double up = CombatEvasion.chance(julius, licht);
        double down = CombatEvasion.chance(licht, julius);
        h.assertTrue(up >= .824 && up <= .9, "Julius contre Licht : " + up);
        h.assertTrue(down >= .724 && down <= .83, "Licht contre Julius : " + down);
        h.assertTrue(up > down, "Le grade superieur esquive mieux");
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
        CombatEvasion.forcedRoll = null;
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        guard(h, julius, licht);
        h.runAfterDelay(PARRY_CLOSED, () -> reserve(h, julius, licht));
    }

    private static void reserve(GameTestHelper h, RpgNpcEntity julius, RpgNpcEntity licht) {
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

    /**
     * Hors de la garde d'esquive, rien ne s'esquive. En garde, ni un mal contracte ni un combattant brise ;
     * un civil n'a pas de reserve.
     */
    @GameTest(template = "platform", batch = "evasion_exclusions", timeoutTicks = 30)
    public static void nothingIsDodgedOutsideTheGuard(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        for (int i = 0; i < 25; i++) {
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            h.assertTrue(julius.hurt(licht.damageSources().mobAttack(licht), 2), "Hors garde, un coup touche");
            julius.setHealth(julius.getMaxHealth());
            julius.invulnerableTime = 0;
            h.assertTrue(spell(julius, licht, 2), "Hors garde, un sort touche");
            CombatPosture.clear(julius);
        }
        guard(h, julius, licht);
        h.runAfterDelay(PARRY_CLOSED, () -> {
            for (int i = 0; i < 25; i++) {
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
        });
    }

    /** En garde, un coup de melee s'esquive comme un sort. */
    @GameTest(template = "platform", batch = "evasion_melee", timeoutTicks = 30)
    public static void theGuardDodgesBlowsToo(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        guard(h, julius, licht);
        h.runAfterDelay(PARRY_CLOSED, () -> {
            int dodged = 0;
            for (int i = 0; i < 40; i++) {
                CombatEvasion.clear(julius);
                julius.setHealth(julius.getMaxHealth());
                julius.invulnerableTime = 0;
                if (!julius.hurt(licht.damageSources().mobAttack(licht), 1)) dodged++;
                CombatPosture.clear(julius);
            }
            h.assertTrue(dodged >= 20, "Julius en garde doit esquiver la plupart des coups : " + dodged + "/40");
            h.succeed();
        });
    }

    /** Le premier sort esquive fait sauter de cote, hors de la ligne, sans degats ; l'Agilite aide, plafonnee. */
    @GameTest(template = "platform", batch = "evasion_jump", timeoutTicks = 20)
    public static void dodgeJumpsAsideAndSparesTheGrace(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(4, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(4, 2, 6));
        guard(h, julius, licht);
        h.runAfterDelay(PARRY_CLOSED, () -> jump(h, julius, licht));
    }

    private static void jump(GameTestHelper h, RpgNpcEntity julius, RpgNpcEntity licht) {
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
        CombatEvasion.forcedRoll = null;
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

    /**
     * La parade parfaite suit le grade comme l'esquive (GUIDE_04, section 3.2) : sa chance est celle de l'esquive
     * plus le bonus de timing, sous le meme plafond, et un civil sans reserve ne pare jamais.
     */
    @GameTest(template = "platform", batch = "evasion_parry_rank", timeoutTicks = 20)
    public static void parryChanceFollowsRank(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var julius = fighter(h, ModEntities.JULIUS.get(), new BlockPos(2, 2, 2));
        var licht = fighter(h, ModEntities.LICHT.get(), new BlockPos(5, 2, 5));
        var scout = fighter(h, ModEntities.SCOUT.get(), new BlockPos(2, 2, 5));
        double bonus = BCConfig.PARRY_CHANCE_BONUS.get() / 100;
        double max = BCConfig.EVASION_CHANCE_MAX.get() / 100;
        double top = CombatEvasion.parryChance(julius, licht);
        double low = CombatEvasion.parryChance(scout, licht);
        h.assertTrue(Math.abs(top - Math.min(max, CombatEvasion.chance(julius, licht) + bonus)) < 1e-6,
                "Julius contre Licht : " + top);
        h.assertTrue(Math.abs(low - Math.min(max, CombatEvasion.chance(scout, licht) + bonus)) < 1e-6,
                "Junior contre Licht : " + low);
        h.assertTrue(low < .5 && top > low + .4, "Le grade doit separer les pareurs : " + low + " / " + top);
        int parried = 0;
        for (int i = 0; i < 300; i++) {
            CombatEvasion.clear(scout);
            if (CombatEvasion.tryParry(scout, licht, 1)) parried++;
        }
        h.assertTrue(Math.abs(parried / 300.0 - low) < .09, "Taux de parade du junior " + parried / 300.0 + " pour " + low);
        var civil = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(
                java.util.UUID.randomUUID(), "civil"));
        CombatEvasion.forcedRoll = true;
        h.assertTrue(!CombatEvasion.tryParry(civil, licht, 1), "Un civil, sans reserve, ne pare jamais");
        CombatEvasion.forcedRoll = null;
        h.succeed();
    }

    /** Au-dela de la fenetre de parade parfaite ouverte par la prise de garde. */
    private static final int PARRY_CLOSED = 12;

    /** {@code defender} tient la garde d'esquive face a {@code attacker} pour toute la duree du test. */
    private static void guard(GameTestHelper h, RpgNpcEntity defender, RpgNpcEntity attacker) {
        defender.setTarget(attacker);
        h.assertTrue(CombatEngine.holdNpcGuard(defender, 400), "La garde d'esquive doit partir");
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
