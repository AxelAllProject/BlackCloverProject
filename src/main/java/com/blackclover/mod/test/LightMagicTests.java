package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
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
        // Le premier faisceau part au tick 14 : rien ne touche pendant l'armement et le deploiement.
        attack(h, "heaven_splitting_flash", 7, 12, 24);
    }

    @GameTest(template = "platform", batch = "light_shaft_npc", timeoutTicks = 50)
    public static void anNpcChargesThenFiresTheShaft(GameTestHelper h) {
        // Portee PNJ 9 a 44 blocs, plateau de 9 x 9 : lanceur et cible aux coins opposes (11,3 blocs), dans la
        // structure. Charge PNJ de 23 ticks, coup unique 4 ticks apres le lacher : rien pendant la charge, des PV
        // perdus apres.
        attack(h, "light_shaft_of_divine_punishment", opponents(h, new BlockPos(0, 2, 0), new BlockPos(8, 2, 8)), 24, 36);
    }

    @GameTest(template = "platform", batch = "light_swords_count", timeoutTicks = 50)
    public static void lightSwordsStayUnderTheirDamageCap(GameTestHelper h) {
        var pair = opponents(h, 7);
        float before = pair.target.getHealth();
        float[] last = {before};
        int[] drops = {0};
        h.onEachTick(() -> {
            if (pair.target.getHealth() < last[0] - 1e-3f) drops[0]++;
            last[0] = pair.target.getHealth();
        });
        cast(h, pair, "light_sword_of_judgment");
        h.runAfterDelay(34, () -> {
            float lost = before - pair.target.getHealth();
            BlackClover.LOGGER.info("[LightTest] epees : {} coups, {} PV retires", drops[0], lost);
            // Deux lames par tick : on compte les ticks ou la vie baisse, au plus une par paire de lames.
            int ticks = LightCombat.SWORD_COUNT / LightCombat.SWORDS_PER_TICK;
            h.assertTrue(drops[0] >= 2 && drops[0] <= ticks, "Blades hit over several ticks, at most " + ticks + ": " + drops[0]);
            h.assertTrue(lost > 0 && lost <= LightCombat.SWORD_DAMAGE_HITS * 6 + .5f,
                    "All the blades together deal at most 48, actual " + lost);
            finish(h, pair);
        });
    }

    @GameTest(template = "platform", batch = "light_swords_evasion", timeoutTicks = 50)
    public static void lightSwordsEvasionIsPerBlade(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 4), Blocks.STONE);
        h.setBlock(new BlockPos(7, 1, 4), Blocks.STONE);
        var patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), new BlockPos(1, 2, 4));
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(7, 2, 4));
        equip(h, patry);
        patry.lookAt(EntityAnchorArgument.Anchor.EYES, julius.getBoundingBox().getCenter());
        // Esquive certaine le temps du test : le premier coup est esquive a coup sur, sans tirage. Reglage propre a
        // Julius : la config est partagee avec les tests qui tournent en meme temps.
        CombatEvasion.ALWAYS_EVADES.add(julius);
        Runnable restore = () -> CombatEvasion.ALWAYS_EVADES.remove(julius);
        Vec3 spot = julius.position();
        float before = julius.getHealth();
        boolean[] evaded = {false};
        long[] evadedAt = {-1};
        h.onEachTick(() -> {
            if (!evaded[0] && CombatEvasion.reserve(julius) < CombatEvasion.maxReserve(julius) - 1e-6) evadedAt[0] = h.getTick();
            if (CombatEvasion.reserve(julius) < CombatEvasion.maxReserve(julius) - 1e-6) {
                // Une esquive a eu lieu : la reserve est videe pour que les lames suivantes puissent toucher,
                // et la cible revient a sa place (le saut d'esquive l'a ecartee de la visee figee).
                // Le delai de grace du GUIDE_03 est leve aussi : seule l'independance des coups est testee ici.
                if (!evaded[0]) CombatEvasion.clear(julius);
                evaded[0] = true;
                CombatEvasion.exhaust(julius);
                julius.teleportTo(spot.x, spot.y, spot.z);
                julius.setDeltaMovement(Vec3.ZERO);
            }
        });
        try {
            // Hors garde, on n'esquive plus (GUIDE_04, section 3) : Julius tient la garde d'esquive tout le test.
            julius.setTarget(patry);
            h.assertTrue(com.blackclover.mod.combat.CombatEngine.holdNpcGuard(julius, 400), "La garde d'esquive doit partir");
            cast(h, new Pair(patry, julius), "light_sword_of_judgment");
        } catch (RuntimeException e) {
            restore.run();
            throw e;
        }
        h.runAfterDelay(13, restore);
        h.runAfterDelay(34, () -> {
            h.assertTrue(evaded[0], "The first blade must be evaded");
            h.assertTrue(julius.getHealth() < before, "Blades after the evasion must still hit: evasion is per hit"
                    + " (evaded at test tick " + evadedAt[0] + ", target at " + julius.position() + ", spot " + spot + ")");
            finish(h, new Pair(patry, julius));
        });
    }

    @GameTest(template = "platform", batch = "light_whip_reach", timeoutTicks = 40)
    public static void whipReachesTwentyBlocksNotTwentyEight(GameTestHelper h) {
        // Couloir hors de la structure (9 x 9) : le test est seul dans son lot et remet l'air en partant.
        // Les troncons du couloir restent charges : le fouet ne se raccourcit pas sur un bord non charge.
        // Fouet de 24 blocs depuis la main : cible proche a 20 blocs, lointaine a 28 (hors de portee meme
        // avec la demi-largeur de 1,6 bloc).
        var chunks = new java.util.HashSet<net.minecraft.world.level.ChunkPos>();
        for (int x = 0; x <= 32; x += 4) chunks.add(new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(x, 2, 4))));
        chunks.forEach(chunk -> h.getLevel().setChunkForced(chunk.x, chunk.z, true));
        for (int x = 0; x <= 32; x++) {
            for (int z = 3; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
        var patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), new BlockPos(1, 2, 4));
        var near = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(21, 2, 4));
        var far = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(29, 2, 4));
        h.onEachTick(() -> {
            CombatEvasion.exhaust(near);
            CombatEvasion.exhaust(far);
        });
        CombatEvasion.exhaust(near);
        CombatEvasion.exhaust(far);
        equip(h, patry);
        patry.lookAt(EntityAnchorArgument.Anchor.EYES, near.getBoundingBox().getCenter());
        float nearHealth = near.getHealth(), farHealth = far.getHealth();
        double nearX = near.getX();
        cast(h, new Pair(patry, near), "bright_judgment_whip");
        h.runAfterDelay(9, () -> h.assertTrue(near.getHealth() < nearHealth && Math.abs(near.getX() - nearX) > .15,
                "The whip must reach and push a target twenty blocks away"));
        h.runAfterDelay(30, () -> {
            // Seule la vie compte : la cible proche, repoussee vers elle, peut la bousculer.
            h.assertTrue(far.getHealth() == farHealth, "A target twenty-eight blocks away is out of the whip's reach");
            far.discard();
            chunks.forEach(chunk -> h.getLevel().setChunkForced(chunk.x, chunk.z, false));
            for (int x = 9; x <= 32; x++) {
                for (int z = 3; z <= 5; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
            }
            finish(h, new Pair(patry, near));
        });
    }

    @GameTest(template = "platform", batch = "light_shaft_offset", timeoutTicks = 58)
    public static void shaftHitsATargetOffsetFromTheAxis(GameTestHelper h) {
        var player = lightPlayer(h);
        var data = ManaCapability.get(player).orElseThrow();
        // La visee se fixe sur une cible dans l'axe ; la seconde est decalee de 1,2 bloc sur le cote.
        var aimed = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(8, 2, 4));
        var offset = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new Vec3(6.5, 2, 5.7));
        h.setBlock(new BlockPos(8, 1, 4), Blocks.STONE);
        h.setBlock(new BlockPos(6, 1, 5), Blocks.STONE);
        h.onEachTick(() -> {
            CombatEvasion.exhaust(aimed);
            CombatEvasion.exhaust(offset);
        });
        CombatEvasion.exhaust(aimed);
        CombatEvasion.exhaust(offset);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, aimed.getBoundingBox().getCenter());
        float health = offset.getHealth();
        float mana = data.mana();
        SpellCaster.onCastPressed(player);
        h.runAfterDelay(30, () -> SpellCaster.onCastReleased(player));
        h.runAfterDelay(42, () -> {
            h.assertTrue(offset.getHealth() < health, "The 2.6-wide shaft must hit a target 1.2 blocks off its axis");
            h.assertTrue(data.mana() == mana - 85, "A full shaft costs 85 mana, paid " + (mana - data.mana()));
            player.discard();
            aimed.discard();
            offset.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "light_shaft_weak", timeoutTicks = 40)
    public static void aShaftBelowHalfChargeDoesNothing(GameTestHelper h) {
        var player = lightPlayer(h);
        var data = ManaCapability.get(player).orElseThrow();
        var target = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(7, 2, 4));
        h.setBlock(new BlockPos(7, 1, 4), Blocks.STONE);
        CombatEvasion.exhaust(target);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        float health = target.getHealth();
        float mana = data.mana();
        SpellCaster.onCastPressed(player);
        // 10 ticks sur 28 : 36 % de charge, sous le seuil de 45 %.
        h.runAfterDelay(10, () -> SpellCaster.onCastReleased(player));
        h.runAfterDelay(24, () -> {
            h.assertTrue(target.getHealth() == health, "A weak shaft must not fire");
            h.assertTrue(data.mana() == mana, "A weak shaft must not cost mana");
            h.assertTrue(data.cooldownRemaining(data.selectedSpell(), h.getLevel().getGameTime()) == 0,
                    "A weak shaft must not start its cooldown");
            player.discard();
            target.discard();
            h.succeed();
        });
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
        // Julius aussi : sinon il demarre a 300 PV sur 616 et se soigne avant le premier echange.
        equip(h, julius);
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
        attack(h, id, position, 0, delay);
    }

    /**
     * {@code quiet} : jusqu'a ce delai, le lanceur ne doit avoir rien inflige a la cible (telegraphe). Les degats
     * sont attribues par source : un sort a longue portee d'un GameTest voisin ne compte ni pour ni contre le sort.
     */
    private static void attack(GameTestHelper h, String id, int position, int quiet, int delay) {
        attack(h, id, opponents(h, position), quiet, delay);
    }

    private static void attack(GameTestHelper h, String id, Pair pair, int quiet, int delay) {
        float[] fromCaster = {0};
        java.util.function.Consumer<LivingDamageEvent> listener = event -> {
            if (event.getEntity() == pair.caster && event.getSource().getEntity() != pair.target) {
                // Un lanceur blesse par un tiers peut perdre sa charge : on le journalise pour lire un echec.
                BlackClover.LOGGER.info("[LightTest] {} : lanceur blesse de {} PV au tick {} par {} ({})", id,
                        event.getAmount(), h.getTick(), event.getSource().getEntity(), event.getSource().getMsgId());
            }
            if (event.getEntity() != pair.target) return;
            var attacker = event.getSource().getEntity();
            if (attacker == pair.caster) {
                fromCaster[0] += event.getAmount();
            } else {
                BlackClover.LOGGER.info("[LightTest] {} : {} PV infliges a la cible au tick {} par {} ({}), hors du lanceur",
                        id, event.getAmount(), h.getTick(), attacker, event.getSource().getMsgId());
            }
        };
        // Isolement : un tiers (sort a longue portee d'un GameTest voisin) ne peut ni blesser la cible ni interrompre
        // la charge du lanceur. Seuls le lanceur et la cible s'atteignent.
        java.util.function.Consumer<LivingAttackEvent> shield = event -> {
            var attacker = event.getSource().getEntity();
            if ((event.getEntity() == pair.caster || event.getEntity() == pair.target)
                    && attacker != null && attacker != pair.caster && attacker != pair.target) {
                BlackClover.LOGGER.info("[LightTest] {} : attaque d'un tiers ecartee au tick {} sur {} par {} ({})", id,
                        h.getTick(), event.getEntity().getName().getString(), attacker, event.getSource().getMsgId());
                event.setCanceled(true);
            }
        };
        // Meme isolement pour l'arret du temps d'un Julius voisin (Chrono Stasis) : un lanceur fige perd son sort. Le
        // gel pose par un tiers est leve en fin de tick du monde, avant LightCombat (priorite normale).
        java.util.function.Consumer<TickEvent.LevelTickEvent> thaw = event -> {
            if (event.phase != TickEvent.Phase.END || event.level != h.getLevel()) return;
            for (var fighter : java.util.List.of(pair.caster, pair.target)) {
                if (com.blackclover.mod.magic.time.TimeStop.isFrozen(fighter)) {
                    BlackClover.LOGGER.info("[LightTest] {} : gel d'un tiers leve au tick {} sur {}", id, h.getTick(),
                            fighter.getName().getString());
                    com.blackclover.mod.magic.time.TimeStop.release(fighter, false);
                }
            }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingAttackEvent.class, shield);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, TickEvent.LevelTickEvent.class, thaw);
        MinecraftForge.EVENT_BUS.addListener(listener);
        Runnable unregister = () -> {
            MinecraftForge.EVENT_BUS.unregister(listener);
            MinecraftForge.EVENT_BUS.unregister(shield);
            MinecraftForge.EVENT_BUS.unregister(thaw);
        };
        cast(h, pair, id);
        h.assertTrue(fromCaster[0] == 0, "The cast should telegraph before damage");
        if (quiet > 0) h.runAfterDelay(quiet, () -> {
            if (fromCaster[0] != 0) {
                unregister.run();
                h.fail("Nothing may hit before the formation is complete: " + fromCaster[0] + " by tick " + h.getTick());
            }
        });
        StringBuilder trace = new StringBuilder();
        h.onEachTick(() -> trace.append(String.format(" t%d:%s%s%s%s", h.getTick(),
                LightCombat.committed(pair.caster) ? "C" : "-",
                com.blackclover.mod.magic.time.TimeStop.isFrozen(pair.caster) ? "F" : "-",
                com.blackclover.mod.magic.time.TimeStop.isFrozen(pair.target) ? "f" : "-",
                pair.target.invulnerableTime > 0 ? "i" : "-")));
        h.runAfterDelay(delay, () -> {
            unregister.run();
            if (fromCaster[0] <= 0) {
                BlackClover.LOGGER.info("[LightTest] trace {} : lanceur {} cible {} vie {} ; {}", id, pair.caster.position(),
                        pair.target.position(), pair.target.getHealth(), trace);
            }
            h.assertTrue(fromCaster[0] > 0, "The spell must damage a hostile target");
            finish(h, pair);
        });
    }

    /** Joueur factice de lumiere, niveau 10, mana plein, Rayon du chatiment selectionne. */
    private static ServerPlayer lightPlayer(GameTestHelper h) {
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
        return player;
    }

    private static void shaft(GameTestHelper h, boolean interrupted, boolean wall) {
        var player = lightPlayer(h);
        var data = ManaCapability.get(player).orElseThrow();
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
        return opponents(h, new BlockPos(1, 2, 4), new BlockPos(targetPosition, 2, 4));
    }

    private static Pair opponents(GameTestHelper h, BlockPos casterAt, BlockPos targetAt) {
        h.setBlock(casterAt.below(), Blocks.STONE);
        h.setBlock(targetAt.below(), Blocks.STONE);
        var patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), casterAt);
        var target = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), targetAt);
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
