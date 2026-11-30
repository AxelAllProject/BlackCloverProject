package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatTempo;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Grammaire de combat : jauge de Tempo, clash, parade parfaite et branches de combo. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatGrammarTests {
    private CombatGrammarTests() {}

    @GameTest(template = "platform", batch = "tempo_gauge", timeoutTicks = 150)
    public static void tempoRisesWithContactsThenResets(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.setHealth(200);
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        player.setOnGround(true);
        int decay = BCConfig.TEMPO_DECAY.get();
        int last = 30 + decay + 4;
        int[] peak = {0};
        double[] fastest = {1};
        long first = h.getTick() + 1;
        for (int t = 0; t <= last; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                if (elapsed <= 24 && elapsed % 6 == 0) CombatEngine.press(player);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                peak[0] = Math.max(peak[0], CombatTempo.tier(player));
                fastest[0] = Math.max(fastest[0], CombatTempo.speed(player));
                if (elapsed == 28) {
                    h.assertTrue(peak[0] >= 3, "Le Tempo doit monter avec les contacts confirmes : " + peak[0]);
                    h.assertTrue(peak[0] <= BCConfig.TEMPO_TIERS.get(),
                            "La jauge ne doit pas depasser son plafond : " + peak[0]);
                    h.assertTrue(fastest[0] > 1.001, "Chaque palier doit accelerer les coups : " + fastest[0]);
                    h.assertTrue(CombatTempo.dashCooldown(player, BCConfig.DASH_COOLDOWN.get())
                                    >= BCConfig.TEMPO_DASH_FLOOR.get(),
                            "La recharge de dash ne doit jamais passer sous son plancher");
                }
                if (elapsed == last) {
                    h.assertTrue(CombatTempo.tier(player) == 0,
                            "La jauge doit revenir a zero apres " + decay + " ticks sans contact");
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "combat_clash", timeoutTicks = 40)
    public static void comparableStrikesClashWithoutDamage(GameTestHelper h) {
        var fists = duellist(h, ModEntities.SCOUT.get(), new BlockPos(4, 2, 3), 0);
        var blade = duellist(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(4, 2, 5), 180);
        blade.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        fists.setTarget(blade);
        blade.setTarget(fists);
        float fistsHealth = fists.getHealth();
        float bladeHealth = blade.getHealth();
        h.assertTrue(CombatEngine.pressNpc(fists) && CombatEngine.pressNpc(blade),
                "Les deux combattants doivent engager leur premier coup");
        // Les PNJ avancent eux-memes le moteur de combat : seules les pressions viennent du test.
        h.runAfterDelay(8, () -> {
            h.assertTrue(fists.getHealth() == fistsHealth && blade.getHealth() == bladeHealth,
                    "Deux coups de poids comparable ne doivent infliger aucun degat : "
                            + fists.getHealth() + " / " + blade.getHealth());
            fists.discard();
            blade.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "combat_clash_weight", timeoutTicks = 80)
    public static void theHeavierStrikeWinsTheExchange(GameTestHelper h) {
        var heavy = duellist(h, ModEntities.SCOUT.get(), new BlockPos(4, 2, 3), 0);
        var light = duellist(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(4, 2, 5), 180);
        light.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        heavy.setTarget(light);
        light.setTarget(heavy);
        float heavyHealth = heavy.getHealth();
        float lightHealth = light.getHealth();
        // Les corps doivent d'abord se poser : une charge visible est abandonnee si son auteur quitte le sol.
        // L'attaque part au premier tick ou son auteur est pose, au plus tot au tick 5.
        int settle = 5;
        int deadline = settle + 10 + BCConfig.COMBAT_TELEGRAPH.get() + 20;
        // Le coup lourd porte apres sa charge et son anticipation. Le coup leger part deux ticks avant : son
        // contact, quatre ticks plus loin, tombe dans la fenetre de clash et doit donc etre annule.
        int windup = BCConfig.COMBAT_TELEGRAPH.get() + CombatAction.HEAVY.technique(CombatStyle.FISTS).impactTick();
        int[] started = {-1};
        int[] pressed = {-1};
        Vec3[] lightMark = {null};
        long first = h.getTick() + 1;
        for (int t = settle; t <= deadline; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                // Le porteur du coup leger reste a portee : sinon son coup manquerait au lieu d'etre annule.
                if (lightMark[0] == null) lightMark[0] = light.position();
                else {
                    light.setPos(lightMark[0]);
                    light.setDeltaMovement(Vec3.ZERO);
                }
                if (started[0] < 0 && heavy.onGround()) {
                    h.assertTrue(CombatEngine.startNpcAction(heavy, CombatAction.HEAVY),
                            "L'attaque lourde doit partir");
                    started[0] = elapsed;
                }
                if (elapsed == settle + 10) h.assertTrue(started[0] >= 0, "L'auteur de l'attaque lourde doit se poser");
                if (pressed[0] < 0 && started[0] >= 0 && elapsed == started[0] + windup - 2) {
                    h.assertTrue(CombatEngine.pressNpc(light), "Le coup leger doit s'engager");
                    pressed[0] = elapsed;
                }
                if (pressed[0] > 0 && elapsed == pressed[0] + 8) {
                    h.assertTrue(light.getHealth() < lightHealth, "Le coup lourd doit porter : " + light.getHealth());
                    h.assertTrue(heavy.getHealth() == heavyHealth,
                            "Le coup leger doit etre annule : " + heavy.getHealth() + " au lieu de " + heavyHealth);
                    heavy.discard();
                    light.discard();
                    h.succeed();
                }
                if (elapsed == deadline) {
                    h.assertTrue(light.getHealth() < lightHealth, "Le coup lourd doit porter : " + light.getHealth());
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "combat_parry", timeoutTicks = 40)
    public static void perfectParryCancelsTheHitAndOpensTheAttacker(GameTestHelper h) {
        var npc = duellist(h, ModEntities.SCOUT.get(), new BlockPos(4, 2, 4), 0);
        var enemy = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 6));
        npc.setTarget(enemy);
        h.assertTrue(CombatEngine.startNpcAction(npc, CombatAction.GUARD), "La garde doit partir au sol");
        h.runAfterDelay(2, () -> {
            float before = npc.getHealth();
            h.assertTrue(!npc.hurt(enemy.damageSources().mobAttack(enemy), 5),
                    "La parade parfaite doit annuler l'attaque avant qu'elle ne touche");
            h.assertTrue(npc.getHealth() == before, "Aucun degat ne doit passer pendant la fenetre de parade");
            h.assertTrue(CombatEngine.isStunned(enemy), "Un contact physique pare doit ouvrir son auteur");
            h.assertTrue(CombatTempo.tier(npc) > 0, "Une parade parfaite doit nourrir le Tempo");
            npc.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "combat_branch", timeoutTicks = 40)
    public static void backBranchStepsBackAndKeepsTheStepDamage(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        player.setOnGround(true);
        CombatEngine.press(player, -1, 0);
        h.assertTrue(player.getDeltaMovement().z < -.1,
                "La branche arriere doit reculer le lanceur : " + player.getDeltaMovement());
        long first = h.getTick() + 1;
        for (int t = 0; t <= 6; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                if (elapsed == 6) {
                    float lost = 100 - target.getHealth();
                    double expected = 3.5 * BCConfig.COMBAT_DAMAGE.get();
                    h.assertTrue(Math.abs(lost - expected) < .01,
                            "Une branche garde les degats de son etape : " + lost + " au lieu de " + expected);
                    h.succeed();
                }
            });
        }
    }

    private static RpgNpcEntity duellist(GameTestHelper h, EntityType<? extends RpgNpcEntity> type,
                                         BlockPos pos, float yaw) {
        RpgNpcEntity npc = h.spawnWithNoFreeWill(type, pos);
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.yBodyRot = yaw;
        npc.setOnGround(true);
        // Les attributs RPG ne sont pas appliques sans IA : on fixe la reference du calcul de degats.
        npc.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6);
        return npc;
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 target) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "GrammarTest"));
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2, 2.55));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.add(0, 1.2, 0));
        return player;
    }
}
