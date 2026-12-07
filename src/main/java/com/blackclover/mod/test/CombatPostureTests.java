package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatPosture;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Posture, brise-garde, parades enchainees et parade des sorts. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatPostureTests {
    private CombatPostureTests() {}

    /** Un coup remplit la posture de sa technique ; la meme frappe sur une garde protege les PV mais l'ebranle davantage. */
    @GameTest(template = "platform", batch = "posture_fill", timeoutTicks = 40)
    public static void hitsFillPostureAndGuardTakesMore(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var open = duellist(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(1, 2, 1), 0, true);
        var openTarget = duellist(h, ModEntities.SCOUT.get(), new BlockPos(1, 2, 3), 180, false);
        var guarded = duellist(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(6, 2, 1), 0, true);
        var guardTarget = duellist(h, ModEntities.SCOUT.get(), new BlockPos(6, 2, 3), 180, false);
        open.setTarget(openTarget);
        guarded.setTarget(guardTarget);
        guardTarget.setTarget(guarded);
        float openHealth = openTarget.getHealth();
        float guardHealth = guardTarget.getHealth();
        // La garde demarre deux ticks avant le coup : son contact tombe apres la fenetre de parade parfaite,
        // pendant la garde ordinaire.
        h.assertTrue(CombatEngine.startNpcAction(guardTarget, CombatAction.GUARD), "La garde doit partir");
        h.runAfterDelay(2, () -> h.assertTrue(CombatEngine.pressNpc(open) && CombatEngine.pressNpc(guarded),
                "Les deux coups doivent partir"));
        double posture = CombatStyle.SWORD.strike(0).posture();
        h.runAfterDelay(2 + CombatStyle.SWORD.strike(0).impactTick() + 2, () -> {
            double plain = CombatPosture.value(openTarget);
            double blocked = CombatPosture.value(guardTarget);
            h.assertTrue(Math.abs(plain - posture) < .01, "Un coup inflige la posture de sa technique : " + plain);
            h.assertTrue(Math.abs(blocked - posture * BCConfig.POSTURE_GUARD.get()) < .01,
                    "La garde encaisse plus de posture : " + blocked);
            float lostOpen = openHealth - openTarget.getHealth();
            float lostGuard = guardHealth - guardTarget.getHealth();
            h.assertTrue(lostOpen > 0 && lostGuard < lostOpen * .5f,
                    "La garde protege les PV : " + lostGuard + " contre " + lostOpen);
            h.succeed();
        });
    }

    /** Posture pleine : brise-garde, plus d'action, degats amplifies, puis retour a zero. */
    @GameTest(template = "platform", batch = "posture_break", timeoutTicks = 80)
    public static void fullPostureBreaksTheGuard(GameTestHelper h) {
        CombatEvasion.forcedRoll = null;
        var npc = duellist(h, ModEntities.SCOUT.get(), new BlockPos(4, 2, 4), 0, false);
        var enemy = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 6));
        npc.setTarget(enemy);
        // Coup de reference, sans armure : la meme frappe sur un combattant brise doit valoir 1,5 fois plus.
        float start = npc.getHealth();
        h.assertTrue(npc.hurt(enemy.damageSources().mobAttack(enemy), 4), "Le coup de reference doit toucher");
        float reference = start - npc.getHealth();
        npc.invulnerableTime = 0;
        h.assertTrue(CombatPosture.add(npc, CombatPosture.max(npc)), "Une posture pleine doit briser la garde");
        h.assertTrue(CombatPosture.isBroken(npc) && CombatEngine.isStunned(npc), "Le brise-garde ouvre le combattant");
        h.assertTrue(!CombatEngine.startNpcAction(npc, CombatAction.GUARD), "Pas de garde pendant un brise-garde");
        h.assertTrue(!CombatEngine.pressNpc(npc), "Pas d'attaque pendant un brise-garde");
        float before = npc.getHealth();
        h.assertTrue(npc.hurt(enemy.damageSources().mobAttack(enemy), 4), "Le coup de test doit toucher");
        float lost = before - npc.getHealth();
        h.assertTrue(Math.abs(lost / reference - BCConfig.POSTURE_BROKEN_DAMAGE.get()) < .05,
                "Les degats sont amplifies pendant le brise-garde : " + lost + " contre " + reference);
        h.runAfterDelay(BCConfig.POSTURE_BREAK_TICKS.get() + 2, () -> {
            h.assertTrue(!CombatPosture.isBroken(npc) && CombatPosture.value(npc) == 0,
                    "Le brise-garde finit et la posture repart de zero");
            h.assertTrue(!CombatEngine.isStunned(npc), "Le combattant reprend la main");
            h.succeed();
        });
    }

    /**
     * Une parade parfaite ebranle l'attaquant de la posture de son propre coup, rend la garde aussitot et elargit
     * la fenetre de la parade suivante : plus on pare, plus on pare.
     */
    @GameTest(template = "platform", batch = "posture_parry_streak", timeoutTicks = 40)
    public static void parriesChainAndShakeTheAttacker(GameTestHelper h) {
        CombatEvasion.forcedRoll = true;
        var attacker = duellist(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(4, 2, 2), 0, true);
        var defender = duellist(h, ModEntities.SCOUT.get(), new BlockPos(4, 2, 4), 180, false);
        attacker.setTarget(defender);
        defender.setTarget(attacker);
        h.assertTrue(CombatEngine.pressNpc(attacker), "Le coup doit partir");
        int contact = CombatStyle.SWORD.strike(0).impactTick();
        h.runAfterDelay(contact - 2, () -> h.assertTrue(CombatEngine.startNpcAction(defender, CombatAction.GUARD),
                "La garde doit partir"));
        h.runAfterDelay(contact + 1, () -> {
            h.assertTrue(CombatEngine.parryStreak(defender) == 1, "La parade parfaite ouvre une serie");
            h.assertTrue(Math.abs(CombatPosture.value(attacker) - CombatStyle.SWORD.strike(0).posture()
                    * BCConfig.POSTURE_PARRIED.get()) < .01, "L'attaquant pare encaisse sa propre posture");
            h.assertTrue(CombatEngine.startNpcAction(defender, CombatAction.GUARD),
                    "Apres une parade parfaite, la garde se reprend aussitot");
        });
        // Seconde parade, a la limite de la fenetre de base : elle ne passe que grace a la serie.
        int lateTick = BCConfig.PARRY_WINDOW.get();
        h.runAfterDelay(contact + 1 + lateTick, () -> {
            float before = defender.getHealth();
            h.assertTrue(!defender.hurt(attacker.damageSources().mobAttack(attacker), 4),
                    "La fenetre elargie par la serie doit parer ce coup tardif");
            h.assertTrue(defender.getHealth() == before && CombatEngine.parryStreak(defender) == 2,
                    "La serie passe a deux parades");
            h.succeed();
        });
    }

    /** Les sorts se parent : la parade parfaite les annule, la garde ordinaire en reduit les degats. */
    @GameTest(template = "platform", batch = "posture_spell_parry", timeoutTicks = 40)
    public static void spellsAreParriedAndGuarded(GameTestHelper h) {
        CombatEvasion.forcedRoll = true;
        var caster = duellist(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(4, 2, 1), 0, false);
        var defender = duellist(h, ModEntities.SCOUT.get(), new BlockPos(4, 2, 5), 180, false);
        defender.setTarget(caster);
        // La parade tire sa chance et puise dans la reserve : le tirage est impose reussi pour la parade, puis
        // rate pour la garde ordinaire, afin qu'aucune esquive ne s'en mele.
        h.assertTrue(CombatEngine.startNpcAction(defender, CombatAction.GUARD), "La garde doit partir");
        h.runAfterDelay(1, () -> {
            float before = defender.getHealth();
            h.assertTrue(!defender.hurt(caster.damageSources().indirectMagic(caster, caster), 6),
                    "Un sort venu de face doit etre pare");
            h.assertTrue(defender.getHealth() == before, "Le sort pare n'inflige rien");
            h.assertTrue(CombatPosture.value(caster) > 0, "Le lanceur pare perd l'equilibre");
            defender.setOnGround(true);
            h.assertTrue(CombatEngine.startNpcAction(defender, CombatAction.GUARD), "La garde se reprend");
        });
        // Garde ordinaire, apres la fenetre de parade (elargie par la serie) : le sort est attenue.
        int late = BCConfig.PARRY_WINDOW.get() + BCConfig.PARRY_STREAK_WINDOW.get() + 1;
        h.runAfterDelay(1 + late, () -> {
            CombatEvasion.forcedRoll = false;
            defender.invulnerableTime = 0;
            float before = defender.getHealth();
            h.assertTrue(defender.hurt(caster.damageSources().indirectMagic(caster, caster), 6),
                    "Le sort doit toucher la garde");
            float lost = before - defender.getHealth();
            h.assertTrue(lost > 0 && lost < 6 * .5f, "La garde attenue le sort : " + lost);
            h.succeed();
        });
    }

    private static RpgNpcEntity duellist(GameTestHelper h, EntityType<? extends RpgNpcEntity> type, BlockPos pos,
                                         float yaw, boolean sword) {
        RpgNpcEntity npc = h.spawnWithNoFreeWill(type, pos);
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.yBodyRot = yaw;
        npc.setOnGround(true);
        npc.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6);
        npc.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        npc.getAttribute(Attributes.ARMOR).setBaseValue(0);
        npc.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        npc.setHealth(100);
        if (sword) npc.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        return npc;
    }
}
