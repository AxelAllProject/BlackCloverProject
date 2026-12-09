package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.mojang.authlib.GameProfile;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgRank;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Endurance des PNJ et forme des crateres de combat (voir docs/gameplay/COMBATS_LONGS.md). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class NpcEnduranceTests {
    private NpcEnduranceTests() {}

    @GameTest(template = "platform", batch = "npc_endurance_rules", timeoutTicks = 20)
    public static void strongRivalsWearDownSlowlyAndTheStrongCrushTheWeak(GameTestHelper h) {
        RpgNpcEntity licht = npc(h, ModEntities.LICHT.get(), new BlockPos(1, 2, 1));
        RpgNpcEntity captain = npc(h, ModEntities.CAPTAIN.get(), new BlockPos(7, 2, 1));
        RpgNpcEntity bandit = npc(h, ModEntities.BANDIT.get(), new BlockPos(1, 2, 7));
        RpgNpcEntity julius = npc(h, ModEntities.JULIUS.get(), new BlockPos(7, 2, 7));
        try {
            double perRank = BCConfig.NPC_TOUGHNESS_PER_RANK.get();
            double lichtPower = RpgRank.LEGEND.power();
            // Capitaine (puissance 7) contre Licht (Legendaire, 7,5) : la resistance compte la puissance de Licht.
            float rival = NpcEndurance.endure(licht, magic(captain), 10);
            h.assertTrue(Math.abs(rival - 10 / (1 + perRank * Math.min(lichtPower, RpgRank.CAPTAIN.power() + 1))) < 1e-3,
                    "Rival hit must be divided by Licht's rank: " + rival);
            // Un bandit (puissance 1) ne profite pas de toute la resistance de Licht : seulement deux paliers.
            float weak = NpcEndurance.endure(licht, magic(bandit), 10);
            h.assertTrue(Math.abs(weak - 10 / (1 + perRank * 2)) < 1e-3, "A weak attacker must face little toughness: " + weak);
            // Un coup enorme d'un rival est plafonne a une part des PV.
            float huge = NpcEndurance.endure(licht, magic(captain), 10_000);
            h.assertTrue(huge <= licht.getMaxHealth() * BCConfig.NPC_MAX_HIT_FRACTION.get() + 1e-3,
                    "A rival's huge hit must be capped: " + huge + " / " + licht.getMaxHealth());
            // Julius ecrase un bandit : aucun plafond, presque aucune resistance.
            float crush = NpcEndurance.endure(bandit, magic(julius), 10_000);
            h.assertTrue(crush >= bandit.getMaxHealth(), "A far stronger attacker must still finish a weak NPC: " + crush);
            // PV minimum du grade, sans toucher le boss deja plus solide.
            h.assertTrue(captain.getMaxHealth() >= BCConfig.NPC_HEALTH_PER_RANK.get() * RpgRank.CAPTAIN.power() - 1e-3,
                    "A captain must get the minimum health of his rank: " + captain.getMaxHealth());
            // Julius suit la regle commune des PV des PNJ (multiplicateur compris) depuis son rework.
            h.assertTrue(julius.getMaxHealth() >= 600, "Julius gets the shared NPC health rule: " + julius.getMaxHealth());
            // Le joueur ou /kill ne sont pas filtres pour les degats qui contournent l'invulnerabilite.
            float kill = NpcEndurance.endure(licht, licht.damageSources().fellOutOfWorld(), 50);
            h.assertTrue(kill == 50, "Damage bypassing invulnerability must not be reduced: " + kill);
            h.succeed();
        } finally {
            for (RpgNpcEntity npc : new RpgNpcEntity[]{licht, captain, bandit, julius}) npc.discard();
        }
    }

    /**
     * Un joueur qui progresse frappe plus fort, jamais moins : face a Patry, un Civil garde la regle commune, un
     * Capitaine ne compte que le demi-grade qui lui manque, un Demon supreme frappe sans resistance d'endurance.
     */
    @GameTest(template = "platform", batch = "npc_endurance_rules", timeoutTicks = 20)
    public static void strongerPlayersHitBossesHarderNotSofter(GameTestHelper h) {
        RpgNpcEntity patry = npc(h, ModEntities.PATRY.get(), new BlockPos(4, 2, 4));
        try {
            double perRank = BCConfig.NPC_TOUGHNESS_PER_RANK.get();
            double patryPower = RpgRank.LEGEND.power();
            float civil = NpcEndurance.endure(patry, playerMagic(h, RpgRank.CIVIL), 10);
            h.assertTrue(Math.abs(civil - 10 / NpcEndurance.toughness(patryPower, 0)) < 1e-3,
                    "A Civil player keeps the shared rule: " + civil);
            float captain = NpcEndurance.endure(patry, playerMagic(h, RpgRank.CAPTAIN), 10);
            h.assertTrue(Math.abs(captain - 10 / (1 + perRank * (patryPower - RpgRank.CAPTAIN.power()))) < 1e-3,
                    "A Captain only counts the half rank he lacks: " + captain);
            float devil = NpcEndurance.endure(patry, playerMagic(h, RpgRank.SUPREME_DEVIL), 10);
            h.assertTrue(Math.abs(devil - 10) < 1e-3, "A Supreme Devil hits Patry at full strength: " + devil);
            h.assertTrue(devil > captain && captain > civil, "Progress must raise the damage dealt");
            h.succeed();
        } finally {
            patry.discard();
        }
    }

    private static DamageSource playerMagic(GameTestHelper h, RpgRank rank) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "rank_" + rank.id()));
        com.blackclover.mod.rpg.RpgProgression.forceRank(player,
                com.blackclover.mod.data.ManaCapability.get(player).orElseThrow(), rank);
        return player.damageSources().indirectMagic(player, player);
    }

    @GameTest(template = "platform", batch = "npc_endurance_regen", timeoutTicks = 120)
    public static void anNpcRecoversOnlyDuringALull(GameTestHelper h) {
        RpgNpcEntity licht = npc(h, ModEntities.LICHT.get(), new BlockPos(4, 2, 4));
        RpgNpcEntity captain = h.spawnWithNoFreeWill(ModEntities.CAPTAIN.get(), new BlockPos(7, 2, 7));
        NpcEndurance.enableForTest(captain);
        licht.setTarget(captain);
        CombatEvasion.exhaust(licht);
        licht.setHealth(licht.getMaxHealth() * .5f);
        licht.hurt(magic(captain), 4);
        float hurt = licht.getHealth();
        NpcEndurance.tick(licht);
        h.assertTrue(licht.getHealth() == hurt, "No regeneration right after a hit: " + licht.getHealth() + " vs " + hurt);
        h.runAfterDelay(BCConfig.NPC_RECOVERY_DELAY.get() + 5, () -> {
            float before = licht.getHealth();
            NpcEndurance.tick(licht);
            h.assertTrue(licht.getHealth() == before, "No regeneration with the target at hand: " + licht.getHealth());
            // Repli : la cible a 12 blocs ou plus, la regeneration de combat reprend.
            captain.teleportTo(licht.getX(), licht.getY(), licht.getZ() + NpcEndurance.RETREAT_DISTANCE + 2);
            NpcEndurance.tick(licht);
            h.assertTrue(licht.getHealth() > before, "The NPC must recover during a lull, once it has retreated: " + licht.getHealth());
            licht.discard();
            captain.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "npc_endurance_crater", timeoutTicks = 60)
    public static void repeatedCratersWidenInsteadOfSinking(GameTestHelper h) {
        // Reglages par defaut, aucun reglage global touche : les lots de GameTests tournent en parallele.
        var level = h.getLevel();
        Destruction.clearJobs(level);
        // Sol de terre de y = 0 a y = 2 ; pilier de terre en (5, z = 4) au-dessus du sol, a un bloc de l'impact.
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                for (int y = 0; y <= 5; y++) {
                    boolean ground = y <= 2 || (x == 5 && z == 4);
                    h.setBlock(new BlockPos(x, y, z), ground ? Blocks.DIRT : Blocks.AIR);
                }
            }
        }
        var caster = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "CraterDig"));
        var start = h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 3, 1.5));
        caster.moveTo(start.x, start.y, start.z, 0, 0);
        h.assertTrue(level.addFreshEntity(caster), "The crater caster must be tracked");
        Destruction.crater(level, caster, h.absolutePos(new BlockPos(4, 2, 4)), 4, 1, 10);
        h.runAfterDelay(10, () -> {
            // Le dome rase deux couches au-dessus de l'impact a un bloc du centre ; l'ancien cratere n'en rasait qu'une.
            h.assertTrue(h.getBlockState(new BlockPos(5, 4, 4)).isAir(),
                    "The dome must cut the pillar standing beside the impact");
            h.assertTrue(h.getBlockState(new BlockPos(4, 1, 4)).isAir(), "The first crater digs its own depth");
            // Second impact au fond du premier : il ne doit pas creuser plus bas.
            Destruction.crater(level, caster, h.absolutePos(new BlockPos(4, 1, 4)), 4, 1, 10);
        });
        h.runAfterDelay(20, () -> {
            boolean kept = !h.getBlockState(new BlockPos(4, 0, 4)).isAir();
            caster.discard();
            h.assertTrue(kept, "A second crater in the same spot must not sink below the first one");
            h.succeed();
        });
    }

    private static RpgNpcEntity npc(GameTestHelper h, net.minecraft.world.entity.EntityType<? extends RpgNpcEntity> type,
                                    BlockPos pos) {
        RpgNpcEntity npc = h.spawnWithNoFreeWill(type, pos);
        NpcEndurance.enableForTest(npc);
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
        return npc;
    }

    private static DamageSource magic(RpgNpcEntity attacker) {
        return attacker.damageSources().indirectMagic(attacker, attacker);
    }
}
