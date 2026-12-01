package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.light.JudgmentTimeline;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class LightMagicTests {
    private LightMagicTests() {}

    @GameTest(template = "platform", batch = "light_swords", timeoutTicks = 36)
    public static void lightSwordsDamageAndRespectCooldown(GameTestHelper h) {
        attack(h, "light_sword_of_judgment", 7, 23);
    }

    @GameTest(template = "platform", batch = "light_whip", timeoutTicks = 30)
    public static void curvedWhipHitsAndPushes(GameTestHelper h) {
        var pair = opponents(h, 5);
        float before = pair.target.getHealth();
        double start = pair.target.getX();
        cast(h, pair, "bright_judgment_whip");
        h.runAfterDelay(9, () -> {
            h.assertTrue(pair.target.getHealth() < before && Math.abs(pair.target.getX() - start) > .15,
                    "The curved whip must connect and push the opponent");
            finish(h, pair);
        });
    }

    @GameTest(template = "platform", batch = "light_flash", timeoutTicks = 40)
    public static void splitFlashFiresAfterTheFormation(GameTestHelper h) {
        attack(h, "heaven_splitting_flash", 7, 24);
    }

    @GameTest(template = "platform", batch = "light_shaft", timeoutTicks = 58)
    public static void chargedShaftConsumesManaAndHits(GameTestHelper h) {
        shaft(h, false, false);
    }

    @GameTest(template = "platform", batch = "light_shaft_interruption", timeoutTicks = 58)
    public static void playerDamageEventCancelsTheShaftCharge(GameTestHelper h) {
        shaft(h, true, false);
    }

    @GameTest(template = "platform", batch = "light_npc_interruption", timeoutTicks = 50)
    public static void damageInterruptsNpcHealing(GameTestHelper h) {
        var pair = opponents(h, 7);
        pair.caster.setHealth(90);
        cast(h, pair, "healing_ray_of_light");
        h.runAfterDelay(5, () -> {
            h.assertTrue(pair.caster.hurt(pair.target.damageSources().mobAttack(pair.target), 12),
                    "The interrupting hit must land against the NPC");
            h.assertTrue(!LightCombat.committed(pair.caster), "Damage must interrupt the channel");
        });
        h.runAfterDelay(39, () -> {
            h.assertTrue(pair.caster.getHealth() < 90, "An interrupted channel must not continue to heal");
            finish(h, pair);
        });
    }

    @GameTest(template = "platform", batch = "light_shaft_collision", timeoutTicks = 58)
    public static void anOpaqueWallStopsTheShaft(GameTestHelper h) {
        shaft(h, false, true);
    }

    @GameTest(template = "platform", batch = "light_healing", timeoutTicks = 50)
    public static void lightHealingTakesTimeAndCommitsTheCaster(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        var pair = opponents(h, 7);
        pair.caster.setHealth(60);
        cast(h, pair, "healing_ray_of_light");
        h.assertTrue(LightCombat.committed(pair.caster), "Healing must commit the caster");
        h.runAfterDelay(5, () -> h.assertTrue(pair.caster.getHealth() == 60, "Healing must have a windup"));
        h.runAfterDelay(39, () -> {
            h.assertTrue(pair.caster.getHealth() > 70 && !LightCombat.committed(pair.caster),
                    "Several healing pulses should finish and release the caster");
            finish(h, pair);
        });
    }

    @GameTest(template = "platform", batch = "light_rain", timeoutTicks = 240)
    public static void judgmentRisesResistsInterruptionAndCapsDamage(GameTestHelper h) {
        // Les GameTests tournent en parallele dans des structures voisines : a l'echelle d'un royaume,
        // l'ultime blesserait leurs PNJ et creuserait leurs plateformes. Le test le confine.
        double radius = BCConfig.LIGHT_JUDGMENT_RADIUS.get();
        double crater = BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.get();
        double arrowCrater = BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.get();
        BCConfig.LIGHT_JUDGMENT_RADIUS.set(8.0);
        BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.set(3.0);
        BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.set(0.0);
        Runnable restore = () -> {
            BCConfig.LIGHT_JUDGMENT_RADIUS.set(radius);
            BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.set(crater);
            BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.set(arrowCrater);
        };
        var pair = opponents(h, 7);
        pair.caster.setHealth(85);
        float health = pair.target.getHealth();
        double ground = pair.caster.getY();
        cast(h, pair, "arrows_of_judgment");
        h.runAfterDelay(14, () -> h.assertTrue(pair.caster.getY() > ground + 3, "The caster must rise first"));
        h.runAfterDelay(30, () -> {
            float before = pair.caster.getHealth();
            pair.caster.hurt(pair.caster.damageSources().mobAttack(pair.target), 10);
            h.assertTrue(LightCombat.committed(pair.caster), "The ultimate must not be interrupted by damage");
            h.assertTrue(before - pair.caster.getHealth() < 10 * BCConfig.LIGHT_JUDGMENT_DAMAGE_TAKEN.get() + .01,
                    "The caster must take reduced damage during the ultimate");
        });
        h.runAfterDelay(JudgmentTimeline.RAIN + 4, () -> h.assertTrue(pair.target.getHealth() == health,
                "The firmament must form before any arrow lands"));
        h.runAfterDelay(JudgmentTimeline.IMPACT + 3, () -> {
            float damage = health - pair.target.getHealth();
            h.assertTrue(damage > 0 && damage <= BCConfig.LIGHT_JUDGMENT_DAMAGE_CAP.get() + .01,
                    "The judgment must hit the target within its per-target cap, actual damage " + damage);
        });
        h.runAfterDelay(1, restore);
        h.runAfterDelay(JudgmentTimeline.RELEASE + 2, () -> {
            h.assertTrue(!LightCombat.committed(pair.caster), "The caster must be released after the judgment");
            finish(h, pair);
        });
    }

    @GameTest(template = "platform", batch = "light_duel_level", timeoutTicks = 245)
    public static void patryAndJuliusEngageOnLevelGround(GameTestHelper h) {
        duel(h, false);
    }

    @GameTest(template = "platform", batch = "light_duel_elevation", timeoutTicks = 245)
    public static void patryAndJuliusEngageAcrossAHeightDifference(GameTestHelper h) {
        duel(h, true);
    }

    private static void duel(GameTestHelper h, boolean elevated) {
        CombatTempoTests.encloseArena(h);
        var patry = h.spawn(ModEntities.PATRY.get(), new BlockPos(2, 2, 4));
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(6, elevated ? 3 : 2, 4));
        if (elevated) {
            h.setBlock(new BlockPos(6, 1, 4), Blocks.STONE);
            h.setBlock(new BlockPos(6, 2, 4), Blocks.STONE);
        }
        equip(h, patry);
        h.assertTrue(patry.getMainHandItem().is(ModItems.LIGHT_SWORD.get()), "Patry must spawn with a light sword");
        float patryHealth = patry.getHealth();
        float juliusHealth = julius.getHealth();
        boolean[] exchanged = new boolean[2];
        h.onEachTick(() -> {
            exchanged[0] |= patry.getHealth() < patryHealth;
            exchanged[1] |= julius.getHealth() < juliusHealth;
        });
        h.succeedWhen(() -> {
            h.assertTrue(exchanged[0] && exchanged[1], "Both autonomous combatants must take damage");
            BlackClover.LOGGER.info("Patry vs Julius (elevated={}) exchanged damage by tick {}", elevated, h.getTick());
            finish(h, new Pair(patry, julius));
        });
    }

    private static void attack(GameTestHelper h, String id, int position, int delay) {
        var pair = opponents(h, position);
        float before = pair.target.getHealth();
        cast(h, pair, id);
        h.assertTrue(pair.target.getHealth() == before, "The cast should telegraph before damage");
        h.runAfterDelay(delay, () -> {
            h.assertTrue(pair.target.getHealth() < before, "The spell must damage a hostile target");
            finish(h, pair);
        });
    }

    private static void shaft(GameTestHelper h, boolean interrupted, boolean wall) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "LightTest"));
        Vec3 start = h.absoluteVec(new Vec3(2.5, 2, 4.5));
        player.moveTo(start.x, start.y, start.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(player), "The light caster must be tracked");
        var data = ManaCapability.get(player).orElseThrow();
        data.setAttribute(MagicAttributes.LIGHT.id());
        data.setLevel(10);
        data.setMana(data.maxMana());
        data.cycle(3);
        player.getInventory().add(GrimoireItem.createBound(MagicAttributes.LIGHT, player));
        var target = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(7, 2, 4));
        // Ces tests portent sur le sort : la cible n'a pas de reserve d'esquive.
        h.onEachTick(() -> com.blackclover.mod.combat.CombatEvasion.exhaust(target));
        com.blackclover.mod.combat.CombatEvasion.exhaust(target);
        h.setBlock(new BlockPos(7, 1, 4), Blocks.STONE);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        if (wall) {
            for (int z = 2; z <= 6; z++) {
                for (int y = 1; y <= 5; y++) h.setBlock(new BlockPos(5, y, z), Blocks.OBSIDIAN);
            }
        }
        float health = target.getHealth();
        float mana = data.mana();
        SpellCaster.onCastPressed(player);
        h.assertTrue(data.isCharging(), "The player must enter charge through SpellCaster");
        if (interrupted) {
            h.runAfterDelay(8, () -> {
                MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(player, player.damageSources().mobAttack(target), 4));
                h.assertTrue(!data.isCharging(), "Taking damage must cancel the charge");
            });
        }
        h.runAfterDelay(18, () -> SpellCaster.onCastReleased(player));
        h.runAfterDelay(33, () -> {
            h.assertTrue((target.getHealth() < health) == (!interrupted && !wall), "Expected shaft collision result");
            h.assertTrue(interrupted ? data.mana() == mana : data.mana() == mana - data.selectedSpell().manaCost(),
                    "Only a released shaft must pay its mana cost");
            player.discard();
            target.discard();
            h.succeed();
        });
    }

    private static Pair opponents(GameTestHelper h, int targetPosition) {
        h.setBlock(new BlockPos(1, 1, 4), Blocks.STONE);
        h.setBlock(new BlockPos(targetPosition, 1, 4), Blocks.STONE);
        var patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), new BlockPos(1, 2, 4));
        var target = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(targetPosition, 2, 4));
        // Ces tests portent sur le sort : la cible n'a pas de reserve d'esquive.
        h.onEachTick(() -> com.blackclover.mod.combat.CombatEvasion.exhaust(target));
        com.blackclover.mod.combat.CombatEvasion.exhaust(target);
        equip(h, patry);
        patry.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        return new Pair(patry, target);
    }

    private static void equip(GameTestHelper h, RpgNpcEntity npc) {
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
    }

    private static void cast(GameTestHelper h, Pair pair, String id) {
        h.assertTrue(SpellCaster.castNpc(pair.caster, pair.target, id), "NPC failed to cast " + id);
        h.assertTrue(!SpellCaster.castNpc(pair.caster, pair.target, id), "Immediate recast must fail");
    }

    private static void finish(GameTestHelper h, Pair pair) {
        pair.caster.discard();
        pair.target.discard();
        h.succeed();
    }

    private record Pair(RpgNpcEntity caster, RpgNpcEntity target) {}
}
