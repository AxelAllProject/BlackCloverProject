package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.CombatPosture;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.RpgStat;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Echelle de puissance des rangs : chevaliers-mages, Mage legendaire et demons (voir docs/gameplay/RPG.md). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class RankScaleTests {
    private RankScaleTests() {}

    /** Ordre des puissances, promotions des joueurs limitees a la piste des chevaliers, tables interpolees. */
    @GameTest(template = "platform", batch = "rank_scale", timeoutTicks = 20)
    public static void powerScaleOrdersKnightsLegendsAndDevils(GameTestHelper h) {
        h.assertTrue(RpgRank.GRAND.power() < RpgRank.VICE_CAPTAIN.power()
                && RpgRank.VICE_CAPTAIN.power() < RpgRank.CAPTAIN.power()
                && RpgRank.CAPTAIN.power() < RpgRank.LEGEND.power()
                && RpgRank.LEGEND.power() < RpgRank.WIZARD_KING.power()
                && RpgRank.WIZARD_KING.power() < RpgRank.SUPREME_DEVIL.power(),
                "Grand < Vice-capitaine < Capitaine < Legendaire < Empereur-Mage < Demon supreme");
        h.assertTrue(RpgRank.LOWER_DEVIL.power() < RpgRank.MID_DEVIL.power()
                && RpgRank.MID_DEVIL.power() < RpgRank.HIGH_DEVIL.power()
                && RpgRank.HIGH_DEVIL.power() < RpgRank.SUPREME_DEVIL.power(), "Les demons montent du rang inferieur au supreme");
        // Le Capitaine est juste sous l'Empereur-Mage dans la progression des joueurs.
        h.assertTrue(RpgRank.GRAND.next() == RpgRank.VICE_CAPTAIN && RpgRank.VICE_CAPTAIN.next() == RpgRank.CAPTAIN
                && RpgRank.CAPTAIN.next() == RpgRank.WIZARD_KING && RpgRank.WIZARD_KING.next() == null,
                "Promotions : Grand chevalier, Vice-capitaine, Capitaine, Empereur-Mage");
        h.assertTrue(RpgRank.LEGEND.next() == RpgRank.WIZARD_KING, "Un ancien Legendaire peut encore devenir Empereur-Mage");
        for (RpgRank rank : RpgRank.values()) {
            h.assertTrue(rank.next() == null || rank.next().promotable(), "Jamais de promotion vers un rang de PNJ : " + rank);
            h.assertTrue(RpgRank.fromId(rank.id()) == rank, "Identifiant relu : " + rank.id());
        }
        h.assertTrue(!RpgRank.LEGEND.promotable() && !RpgRank.SUPREME_DEVIL.promotable() && !RpgRank.LOWER_DEVIL.promotable(),
                "Mage legendaire et demons sont reserves aux PNJ");
        // Interpolation entre deux paliers, et derniere valeur au-dela de la table.
        List<Double> table = List.of(0.0, 10.0, 20.0);
        h.assertTrue(Math.abs(RpgRank.byPower(table, 1.5, -1) - 15) < 1e-9, "Demi-palier interpole");
        h.assertTrue(RpgRank.byPower(table, 9, -1) == 20 && RpgRank.byPower(List.of(), 3, -1) == -1,
                "Au-dela : derniere valeur ; table vide : valeur de repli");
        h.succeed();
    }

    /** Un joueur au rang de Legendaire (7,5) a les valeurs a mi-chemin du Capitaine et de l'Empereur-Mage ; les NBT gardent l'identifiant. */
    @GameTest(template = "platform", batch = "rank_scale_player", timeoutTicks = 20)
    public static void fractionalRanksInterpolateCombatScalesAndSurviveSaves(GameTestHelper h) {
        ServerPlayer captain = player(h, RpgRank.CAPTAIN);
        ServerPlayer legend = player(h, RpgRank.LEGEND);
        ServerPlayer king = player(h, RpgRank.WIZARD_KING);
        ServerPlayer devil = player(h, RpgRank.SUPREME_DEVIL);
        double low = CombatEvasion.maxReserve(captain), mid = CombatEvasion.maxReserve(legend), high = CombatEvasion.maxReserve(king);
        h.assertTrue(Math.abs(mid - (low + high) / 2) < 1e-6 && low < mid && mid < high,
                "Reserve d'esquive interpolee : " + low + " / " + mid + " / " + high);
        double postureMid = CombatPosture.max(legend);
        h.assertTrue(Math.abs(postureMid - (CombatPosture.max(captain) + CombatPosture.max(king)) / 2) < 1e-6,
                "Posture interpolee : " + postureMid);
        // Une config ecrite avant les demons n'a que 9 paliers : le palier 9 y vaut alors l'Empereur-Mage.
        boolean tenth = BCConfig.POSTURE_BY_RANK.get().size() > 9 && BCConfig.EVASION_RESERVE_BY_RANK.get().size() > 9;
        h.assertTrue(CombatPosture.max(devil) >= CombatPosture.max(king) && CombatEvasion.maxReserve(devil) >= high
                && (!tenth || CombatPosture.max(devil) > CombatPosture.max(king) && CombatEvasion.maxReserve(devil) > high),
                "Le Demon supreme egale ou depasse l'Empereur-Mage");
        h.assertTrue(RpgRank.SUPREME_DEVIL.bonus(RpgStat.VITALITY) > RpgRank.WIZARD_KING.bonus(RpgStat.VITALITY),
                "Les bonus lineaires du Demon supreme depassent ceux de l'Empereur-Mage");
        // Ecart fractionnaire : un demi-palier vaut la moitie des points d'ecart.
        double gap = CombatEvasion.chance(legend, captain) - RpgRank.byPower(BCConfig.EVASION_CHANCE_BY_RANK.get(),
                RpgRank.LEGEND.power(), 0) / 100;
        h.assertTrue(Math.abs(gap - BCConfig.EVASION_GAP_POINTS.get() * .5 / 100) < 1e-6, "Demi-palier d'ecart : " + gap);
        h.assertTrue(Math.abs(RpgRank.LEGEND.bonus(RpgStat.MAGIC) - 7.5 / 8 * RpgRank.WIZARD_KING.bonus(RpgStat.MAGIC)) < 1e-9,
                "Bonus de grade proportionnel a la puissance");
        ManaData data = ManaCapability.get(devil).orElseThrow();
        ManaData reloaded = new ManaData();
        reloaded.load(data.save());
        h.assertTrue(reloaded.rpg().rank() == RpgRank.SUPREME_DEVIL, "Un rang demon se relit depuis la sauvegarde");
        h.succeed();
    }

    private static ServerPlayer player(GameTestHelper h, RpgRank rank) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "rank_" + rank.id()));
        RpgProgression.forceRank(player, ManaCapability.get(player).orElseThrow(), rank);
        return player;
    }
}
