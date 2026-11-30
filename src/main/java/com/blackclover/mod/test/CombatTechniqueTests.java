package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.combat.Technique;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Socle de techniques : budgets, pose tenue, enchainement qui coupe la sortie, avancee integree. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatTechniqueTests {
    private CombatTechniqueTests() {}

    /** Les budgets du GUIDE_02 : leger 8 a 10 ticks, lourd jusqu'a 24 avec six ticks d'anticipation au moins. */
    @GameTest(template = "platform", batch = "technique_budgets", timeoutTicks = 20)
    public static void techniquesFollowTheGuideBudgets(GameTestHelper h) {
        for (CombatStyle style : CombatStyle.values()) {
            for (int step = 0; step < CombatStyle.COMBO_LENGTH; step++) {
                Technique strike = style.strike(step);
                h.assertTrue(strike.ticks() >= 8 && strike.duration() <= 24,
                        style.id() + "." + strike.animation() + " sort du budget : " + strike.duration());
                h.assertTrue(strike.impactTick() >= 3 && strike.impactTick() < strike.ticks(),
                        style.id() + "." + strike.animation() + " : contact au tick " + strike.impactTick());
            }
            Technique finisher = style.strike(CombatStyle.COMBO_LENGTH - 1);
            h.assertTrue(finisher.impactTick() >= 6 && finisher.hold() >= 2,
                    style.id() + " : le coup final doit s'annoncer et finir sur une pose tenue");
            Technique heavy = CombatAction.HEAVY.technique(style);
            h.assertTrue(heavy.impactTick() >= 6 && heavy.hold() >= 2, style.id() + " : HEAVY sans telegraphe");
        }
        h.succeed();
    }

    /**
     * Un coup seul va jusqu'au bout de sa pose tenue. Le meme coup suivi d'une pression enchaine deux ticks
     * apres son contact : sortie et pose tenue sont coupees.
     */
    @GameTest(template = "platform", batch = "technique_hold", timeoutTicks = 40)
    public static void loneStrikeHoldsItsPoseAndAChainCutsIt(GameTestHelper h) {
        Cow target = target(h, new BlockPos(4, 2, 4));
        Vec3 mark = target.position();
        ServerPlayer alone = player(h, mark, "TechniqueAlone");
        ServerPlayer chained = player(h, mark, "TechniqueChain");
        Technique jab = CombatStyle.FISTS.strike(0);
        Technique hook = CombatStyle.FISTS.strike(1);
        int cancel = BCConfig.COMBAT_RECOVERY_CANCEL.get();
        int lone = hook.duration();
        int chainAt = hook.impactTick() + cancel;
        long first = h.getTick() + 1;
        for (int t = 0; t <= jab.duration() + lone; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                target.invulnerableTime = 0;
                if (elapsed == 0) {
                    // Le crochet est le deuxieme coup : on prepare chaque combo jusqu'a son etape.
                    CombatEngine.press(alone);
                    CombatEngine.press(chained);
                }
                tick(alone);
                tick(chained);
                if (elapsed == jab.duration()) {
                    // Deux crochets partent ici, l'un seul, l'autre avec une pression qui attend.
                    CombatEngine.press(alone);
                    CombatEngine.press(chained);
                    CombatEngine.press(chained);
                }
                int sinceHook = elapsed - jab.duration();
                if (sinceHook == chainAt - 1) {
                    h.assertTrue(CombatEngine.hasActiveStrike(chained), "Le crochet doit encore etre en cours");
                }
                if (sinceHook == lone - 1) {
                    h.assertTrue(CombatEngine.hasActiveStrike(alone),
                            "Un coup seul dure son mouvement et sa pose tenue : " + lone + " ticks");
                }
                if (sinceHook == lone) {
                    h.assertTrue(!CombatEngine.hasActiveStrike(alone), "La pose tenue doit finir au tick " + lone);
                    h.assertTrue(CombatEngine.hasActiveStrike(chained),
                            "Le coup enchaine part au tick " + chainAt + " et dure encore");
                    h.succeed();
                }
            });
        }
    }

    /**
     * L'avancee integree pousse le corps quand rien n'est a portee, et s'arrete devant une cible deja proche :
     * on ne traverse jamais l'adversaire.
     */
    @GameTest(template = "platform", batch = "technique_advance", timeoutTicks = 20)
    public static void strikeAdvanceStopsBeforeTheTarget(GameTestHelper h) {
        var far = h.spawnWithNoFreeWill(ModEntities.SCOUT.get(), new BlockPos(1, 2, 1));
        var farEnemy = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 7));
        var near = h.spawnWithNoFreeWill(ModEntities.SCOUT.get(), new BlockPos(6, 2, 1));
        var nearEnemy = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 2, 2));
        for (var pair : new net.minecraft.world.entity.Mob[][]{{far, farEnemy}, {near, nearEnemy}}) {
            var npc = (com.blackclover.mod.entity.RpgNpcEntity) pair[0];
            npc.setTarget((net.minecraft.world.entity.LivingEntity) pair[1]);
            npc.setYRot(0);
            npc.setYHeadRot(0);
            npc.setOnGround(true);
            npc.setDeltaMovement(Vec3.ZERO);
        }
        h.assertTrue(CombatEngine.pressNpc(far) && CombatEngine.pressNpc(near), "Les deux coups doivent partir");
        double farStep = far.getDeltaMovement().horizontalDistance();
        double nearStep = near.getDeltaMovement().horizontalDistance();
        h.assertTrue(farStep > .1 && far.getDeltaMovement().z > 0,
                "Sans cible a portee, le coup avance vers l'avant : " + farStep);
        h.assertTrue(nearStep < .02, "Devant une cible au contact, le coup frappe sur place : " + nearStep);
        h.succeed();
    }

    private static Cow target(GameTestHelper h, BlockPos pos) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, pos);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.setHealth(200);
        target.setNoGravity(true);
        return target;
    }

    private static void tick(ServerPlayer player) {
        // Le FakePlayer n'est pas dans la liste de tick des joueurs du monde.
        CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 target, String name) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2, 2.55));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.add(0, 1.2, 0));
        return player;
    }
}
