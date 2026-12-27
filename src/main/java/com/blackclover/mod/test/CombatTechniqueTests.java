package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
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

    /**
     * Les durees du GUIDE_04 : coups de base de 8 a 12 ticks, Assaut en quatre contacts dont le dernier projette,
     * Projection qui s'annonce six ticks au moins avant son contact.
     */
    @GameTest(template = "platform", batch = "technique_budgets", timeoutTicks = 20)
    public static void techniquesFollowTheGuideBudgets(GameTestHelper h) {
        for (CombatStyle style : CombatStyle.values()) {
            // Combo au clic : quatre coups legers ou moyens (GUIDE_02, 8 a 14 ticks) qui ne projettent pas, puis le
            // coup final, lourd (24 ticks au plus), qui projette.
            for (int step = 0; step < CombatStyle.COMBO_LENGTH; step++) {
                Technique strike = style.strike(step);
                boolean last = step == CombatStyle.COMBO_LENGTH - 1;
                h.assertTrue(strike.ticks() >= 8 && strike.duration() <= (last ? 24 : 14) && strike.lift() == 0
                                && (last ? strike.knockback() >= 1 : strike.knockback() < 1),
                        style.id() + "." + strike.animation() + " : coup du combo hors budget, ou projection mal placee");
                h.assertTrue(strike.impactTick() >= 3 && strike.impactTick() < strike.ticks(),
                        style.id() + "." + strike.animation() + " : contact au tick " + strike.impactTick());
            }
            Technique assault = CombatAction.ASSAULT.technique(style);
            h.assertTrue(assault.contactCount() == 4 && assault.duration() <= 42,
                    style.id() + " : l'Assaut fait trois coups et un coup final en un peu plus de 2 s");
            Technique projection = CombatAction.PROJECTION.technique(style);
            h.assertTrue(projection.impactTick() >= 6 && projection.lift() > 0
                            && projection.knockback() >= BCConfig.PROJECTION_MIN_KNOCKBACK.get(),
                    style.id() + " : la Projection s'annonce, projette et casse le mur percute");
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
        int opening = CombatEngine.paced(jab.ticks()) + CombatEngine.paced(jab.hold());
        int lone = CombatEngine.paced(hook.ticks()) + CombatEngine.paced(hook.hold());
        int chainAt = CombatEngine.paced(hook.impactTick()) + cancel;
        long first = h.getTick() + 1;
        for (int t = 0; t <= opening + lone; t++) {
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
                if (elapsed == opening) {
                    // Deux crochets partent ici, l'un seul, l'autre avec une pression qui attend.
                    CombatEngine.press(alone);
                    CombatEngine.press(chained);
                    CombatEngine.press(chained);
                }
                int sinceHook = elapsed - opening;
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
        // L'avancee se repartit jusqu'au contact (tick 6) : le premier pas en porte une petite part.
        h.assertTrue(farStep > .05 && far.getDeltaMovement().z > 0,
                "Sans cible a portee, le coup avance vers l'avant : " + farStep);
        h.assertTrue(nearStep < .02, "Devant une cible au contact, le coup frappe sur place : " + nearStep);
        h.succeed();
    }

    /**
     * Une parade parfaite contre un coup au corps a corps teleporte le pareur dans le dos de l'attaquant, et
     * son premier coup sur lui pendant la fenetre est une riposte aux degats multiplies.
     */
    @GameTest(template = "platform", batch = "technique_counter", timeoutTicks = 60)
    public static void perfectParryBlinksBehindAndOpensARiposte(GameTestHelper h) {
        CombatEvasion.forcedRoll = true;
        var npc = h.spawnWithNoFreeWill(ModEntities.SCOUT.get(), new BlockPos(4, 2, 2));
        var enemy = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        npc.setYRot(0);
        npc.setYHeadRot(0);
        npc.yBodyRot = 0;
        npc.setOnGround(true);
        npc.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6);
        enemy.setYRot(180);
        enemy.setYBodyRot(180);
        enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        enemy.setHealth(100);
        npc.setTarget(enemy);
        h.assertTrue(CombatEngine.startNpcAction(npc, CombatAction.GUARD), "La garde doit partir au sol");
        float[] riposte = {0};
        Vec3[] enemyMark = {null};
        h.runAfterDelay(2, () -> {
            enemyMark[0] = enemy.position();
            h.assertTrue(!npc.hurt(enemy.damageSources().mobAttack(enemy), 5), "L'attaque doit etre paree");
            Vec3 facing = Vec3.directionFromRotation(0, enemy.getYRot());
            // La parade est une teleportation : dans le dos de l'attaquant si parryCounterTeleport, sinon de cote.
            boolean behind = npc.position().subtract(enemy.position()).dot(facing) < -.5;
            h.assertTrue(behind == BCConfig.PARRY_COUNTER.get(), "La parade suit parryCounterTeleport : " + behind);
            if (!behind) h.assertTrue(com.blackclover.mod.combat.FlashStep.blinkBehind(npc, enemy, .55),
                    "La contre-teleportation reste disponible");
            Vec3 back = npc.position().subtract(enemy.position());
            h.assertTrue(back.dot(facing) < -.5, "Le pareur doit reapparaitre dans le dos de l'attaquant : " + back);
            h.assertTrue(CombatEngine.hasCounterOn(npc, enemy), "La parade doit ouvrir une riposte");
            Vec3 look = enemy.position().subtract(npc.position());
            float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(npc.getYRot() - yaw)) < 5,
                    "Le pareur doit faire face a son attaquant");
            h.assertTrue(CombatEngine.pressNpc(npc), "La garde s'acheve : le pareur frappe aussitot");
        });
        int jab = CombatStyle.FISTS.strike(0).impactTick();
        h.runAfterDelay(3 + jab, () -> {
            riposte[0] = 100 - enemy.getHealth();
            h.assertTrue(riposte[0] > 0, "La riposte doit toucher");
            h.assertTrue(!CombatEngine.hasCounterOn(npc, enemy), "La riposte se consomme au premier coup");
        });
        // Combo echu et invulnerabilite passee : un direct ordinaire sert de reference.
        h.runAfterDelay(30, () -> {
            enemy.setPos(enemyMark[0]);
            // Le recul de la riposte glisse encore : sans l'arreter, la cible sort de portee du direct.
            enemy.setDeltaMovement(Vec3.ZERO);
            enemy.setHealth(100);
            enemy.invulnerableTime = 0;
            h.assertTrue(CombatEngine.pressNpc(npc), "Le direct de reference doit partir");
        });
        h.runAfterDelay(31 + jab, () -> {
            float plain = 100 - enemy.getHealth();
            h.assertTrue(plain > 0, "Le direct de reference doit toucher");
            double ratio = riposte[0] / plain;
            h.assertTrue(Math.abs(ratio - BCConfig.COUNTER_DAMAGE.get()) < .05,
                    "La riposte doit valoir " + BCConfig.COUNTER_DAMAGE.get() + " fois un coup ordinaire : " + ratio);
            h.succeed();
        });
    }

    /**
     * X en l'air : le Plongeon. Le corps arrive au contact, touche une fois, et la chute ne blesse pas ; au sol, la
     * meme touche garde l'Assaut.
     */
    @GameTest(template = "platform", batch = "technique_plunge", timeoutTicks = 60)
    public static void techniqueInTheAirPlungesOnTheTarget(GameTestHelper h) {
        Cow target = target(h, new BlockPos(4, 2, 6));
        ServerPlayer player = player(h, target.position(), "TechniquePlunge");
        player.moveTo(player.getX(), player.getY() + 4, player.getZ() - 1);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.position().add(0, 1, 0));
        player.setOnGround(false);
        player.fallDistance = 9;
        float health = target.getHealth();
        double gap = player.distanceTo(target);
        double[] closest = {gap};
        CombatEngine.technique(player);
        h.assertTrue(CombatEngine.hasActiveStrike(player), "Le Plongeon doit partir en l'air");
        for (int t = 1; t <= 16; t++) {
            int now = t;
            h.runAfterDelay(t, () -> {
                // Le deplacement d'un joueur est fait par son client : le test l'applique a sa place.
                tick(player);
                player.move(net.minecraft.world.entity.MoverType.SELF, player.getDeltaMovement());
                player.setDeltaMovement(Vec3.ZERO);
                // Le coup repousse ensuite la cible : c'est la distance la plus courte qui compte.
                closest[0] = Math.min(closest[0], player.distanceTo(target));
                if (now < 16) return;
                h.assertTrue(target.getHealth() < health, "Le Plongeon doit toucher la cible");
                h.assertTrue(closest[0] < gap - 2 && closest[0] < 3.4, "Il doit arriver sur sa cible : " + closest[0]);
                h.assertTrue(player.fallDistance < 3, "Sa chute ne doit pas le blesser : " + player.fallDistance);
                h.succeed();
            });
        }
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
