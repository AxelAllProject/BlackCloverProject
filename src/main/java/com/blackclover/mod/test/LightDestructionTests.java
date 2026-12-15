package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Destruction confinee des techniques de lumiere (lot lumiere-refonte) : rayon obtenu, absence de butin,
 * restauration par Anastasis ({@link BlockHistory#rewind}), regle desactivee, PNJ sans destruction, soin sans
 * destruction, et budget serveur par tick.
 *
 * <p>Chaque test est seul dans son lot : il pose une dalle de terre (resistance 0,5, voir 11-competences.md D4)
 * qui deborde de la structure, tire dessus le long de +X depuis x = 0,5, mesure, restaure, puis remet le terrain
 * d'origine bloc pour bloc. Les tests qui creusent se jouent en hauteur, chacun a son etage ({@link HighGround}) :
 * leurs dalles debordent sur les structures voisines, dont les tests tournent en meme temps.</p>
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class LightDestructionTests {
    private static final int MIN_X = -3, MAX_X = 19, MIN_Y = -5, TOP = 1, MAX_Y = 7, MIN_Z = -5, MAX_Z = 16;
    /** Ligne de tir : z = 4,5 (coordonnees de la structure). */
    private static final double LANE = 4.5;

    private LightDestructionTests() {}

    @GameTest(template = "platform", batch = "light_destruction_swords", timeoutTicks = 200)
    public static void lightSwordsPierceARestorableHole(GameTestHelper test) {
        var h = HighGround.at(test, 190);
        // 24 lames convergentes puis cratere 5,0 x 3,5 au premier impact (attendu 5,0 +- 1).
        confined(h, "light_sword_of_judgment", new Vec3(7.5, 2, LANE), 30, 0, 4.0, 6.0);
    }

    @GameTest(template = "platform", batch = "light_destruction_whip", timeoutTicks = 200)
    public static void lightWhipCutsAndCollapsesARestorableGash(GameTestHelper test) {
        var h = HighGround.at(test, 210);
        // Mur de terre en x = 8 : entailles de rayon 2 puis cratere final 7,0 (mesure 6 sur la grille, attendu 5 a 8).
        confined(h, "bright_judgment_whip", new Vec3(8.5, 3.5, LANE), 48, 8, 5.0, 8.0);
    }

    @GameTest(template = "platform", batch = "light_destruction_flash", timeoutTicks = 200)
    public static void lightFlashCratersAreRestorable(GameTestHelper test) {
        var h = HighGround.at(test, 230);
        // Cinq crateres 4,5 x 3,5 au meme point : rayon lateral 4 sur la grille (attendu 4,5 +- 1).
        confined(h, "heaven_splitting_flash", new Vec3(7.5, 2, LANE), 30, 0, 3.5, 5.5);
    }

    @GameTest(template = "platform", batch = "light_destruction_shaft", timeoutTicks = 200)
    public static void lightShaftTrenchAndCraterAreRestorable(GameTestHelper test) {
        var h = HighGround.at(test, 250);
        // Cratere final 9,0 x 6,0 : rayon lateral 8 sur la grille (attendu 7 a 10) ; tranchee verifiee a part.
        confined(h, "light_shaft_of_divine_punishment", new Vec3(13.5, 2, LANE), 22, 0, 7.0, 10.0);
    }

    @GameTest(template = "platform", batch = "light_destruction_rule", timeoutTicks = 120)
    public static void flashDamageIgnoresTheDestructionRule(GameTestHelper h) {
        // Meme tir, regle active puis desactivee : la cible perd autant, le decor ne change que la premiere fois.
        var level = h.getLevel();
        var rule = level.getGameRules().getRule(BCGameRules.SPELL_DESTRUCTION);
        boolean previous = rule.get();
        var player = player(h, new Vec3(0.5, 2, LANE));
        h.setBlock(new BlockPos(7, 1, 4), Blocks.OBSIDIAN);
        var target = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(7, 2, 4));
        h.onEachTick(() -> CombatEvasion.exhaust(target));
        CombatEvasion.exhaust(target);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        Vec3 spot = target.position();
        float[] health = {target.getHealth(), 0};
        rule.set(true, level.getServer());
        h.assertTrue(cast(player, "heaven_splitting_flash"), "The flash must start with destruction on");
        h.runAfterDelay(40, () -> {
            health[1] = health[0] - target.getHealth();
            target.setHealth(target.getMaxHealth());
            target.teleportTo(spot.x, spot.y, spot.z);
            health[0] = target.getHealth();
            rule.set(false, level.getServer());
            h.assertTrue(cast(player, "heaven_splitting_flash"), "The destruction rule must not block the spell");
        });
        h.runAfterDelay(80, () -> {
            rule.set(previous, level.getServer());
            float lost = health[0] - target.getHealth();
            BlackClover.LOGGER.info("[LightTest] eclair : {} PV avec destruction, {} sans", health[1], lost);
            h.assertTrue(health[1] > 0 && Math.abs(lost - health[1]) < .01f,
                    "Damage must not depend on the destruction rule: " + health[1] + " vs " + lost);
            player.discard();
            target.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "light_sword_hold", timeoutTicks = 120)
    public static void sneakingHoldKeepsTheSwordsGoingUntilRelease(GameTestHelper h) {
        // Accroupi, R enfoncee : la rafale part au-dela des 30 ticks d'un sort normal, et s'arrete au relachement.
        clearLane(h);
        var player = player(h, new Vec3(0.5, 2, LANE));
        sneak(player, true);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(13.5, 2, LANE)));
        h.assertTrue(player.isShiftKeyDown(), "The caster must be crouching");
        SpellCaster.onCastPressed(player);
        h.runAfterDelay(40, () -> h.assertTrue(LightCombat.barraging(player),
                "The hold must still be sending blades after a normal cast's 30 ticks"));
        h.runAfterDelay(50, () -> SpellCaster.onCastReleased(player));
        h.runAfterDelay(53, () -> {
            BlackClover.LOGGER.info("[LightTest] rafale tenue : relachee au tick 50, arret constate au tick 53");
            h.assertTrue(!LightCombat.barraging(player), "The release must stop the blades within a tick");
            sneak(player, false);
            player.discard();
            clearLane(h);
            h.succeed();
        });
    }

    /**
     * Entretien de la rafale tenue : chaque seconde preleve a nouveau le cout du sort, et la rafale s'arrete
     * des que le mana ne suit plus. La recharge part a cet instant, pas au lancement.
     *
     * <p>Le FakePlayer n'est pas dans la liste de tick des joueurs du monde : {@code SpellCaster.tickCharge}
     * est donc appele a la main, comme {@code CombatTechniqueTests.tick} le fait pour le moteur de combat.</p>
     */
    @GameTest(template = "platform", batch = "light_sword_upkeep", timeoutTicks = 140)
    public static void theHeldSwordsEatManaEachSecondAndStopWhenItRunsOut(GameTestHelper h) {
        clearLane(h);
        var player = player(h, new Vec3(0.5, 2, LANE));
        sneak(player, true);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(13.5, 2, LANE)));
        var data = ManaCapability.get(player).orElseThrow();
        Spell swords = data.selectedSpell();
        int cost = swords.manaCost();
        // De quoi payer le lancement et un seul palier : le deuxieme, au tick 40, doit manquer.
        data.setMana(cost * 2.5f);
        SpellCaster.onCastPressed(player);
        h.assertTrue(LightCombat.barraging(player), "La rafale doit partir accroupi");
        h.assertTrue(data.mana() <= cost * 1.5f + .01f, "Le lancement se paie une fois : " + data.mana());
        for (int t = 1; t <= 60; t++) h.runAfterDelay(t, () -> SpellCaster.tickCharge(player, data));
        h.runAfterDelay(25, () -> {
            h.assertTrue(LightCombat.barraging(player), "Un palier paye laisse la rafale partir");
            h.assertTrue(data.mana() <= cost * .5f + .01f,
                    "Le palier de la premiere seconde doit etre preleve : " + data.mana());
        });
        h.runAfterDelay(45, () -> {
            h.assertTrue(!LightCombat.barraging(player), "Le mana epuise doit arreter la rafale");
            h.assertTrue(data.cooldownRemaining(swords, h.getLevel().getGameTime()) > 0,
                    "La recharge part a la fin de la rafale");
            BlackClover.LOGGER.info("[LightTest] rafale tenue : entretien de {} mana par seconde, arret au tick 40", cost);
            sneak(player, false);
            player.discard();
            clearLane(h);
            h.succeed();
        });
    }

    /** Se relever arrete la rafale, meme touche enfoncee : la tenue demande de rester accroupi. */
    @GameTest(template = "platform", batch = "light_sword_standup", timeoutTicks = 120)
    public static void standingUpStopsTheHeldSwords(GameTestHelper h) {
        clearLane(h);
        var player = player(h, new Vec3(0.5, 2, LANE));
        sneak(player, true);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(13.5, 2, LANE)));
        var data = ManaCapability.get(player).orElseThrow();
        Spell swords = data.selectedSpell();
        SpellCaster.onCastPressed(player);
        h.assertTrue(LightCombat.barraging(player), "La rafale doit partir accroupi");
        for (int t = 1; t <= 40; t++) h.runAfterDelay(t, () -> SpellCaster.tickCharge(player, data));
        h.runAfterDelay(20, () -> sneak(player, false));
        h.runAfterDelay(25, () -> {
            h.assertTrue(!LightCombat.barraging(player), "Se relever doit arreter la rafale");
            h.assertTrue(data.cooldownRemaining(swords, h.getLevel().getGameTime()) > 0,
                    "La recharge part a la fin de la rafale");
            player.discard();
            clearLane(h);
            h.succeed();
        });
    }

    private static void clearLane(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) {
            for (int z = 1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
    }

    @GameTest(template = "platform", batch = "light_destruction_npc", timeoutTicks = 140)
    public static void npcLightAndHealingLeaveTheGroundIntact(GameTestHelper test) {
        var h = HighGround.at(test, 290);
        boolean boss = BCConfig.NPC_DESTRUCTION.get();
        BCConfig.NPC_DESTRUCTION.set(false);
        var original = snapshot(h);
        fill(h, 0);
        var slab = snapshot(h);
        var patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), new BlockPos(1, 2, 4));
        var healer = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), new BlockPos(1, 2, 10));
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(9, 2, 4));
        for (var npc : List.of(patry, healer)) {
            npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()),
                    MobSpawnType.SPAWN_EGG, null, null);
        }
        h.onEachTick(() -> CombatEvasion.exhaust(julius));
        patry.lookAt(EntityAnchorArgument.Anchor.EYES, julius.getBoundingBox().getCenter());
        Runnable cleanup = () -> {
            BCConfig.NPC_DESTRUCTION.set(boss);
            patry.discard();
            healer.discard();
            julius.discard();
            restore(h, original);
        };
        h.assertTrue(SpellCaster.castNpc(patry, julius, "heaven_splitting_flash"), "Patry must cast the flash");
        h.runAfterDelay(40, () -> {
            h.assertTrue(removed(h, slab).isEmpty(), "An NPC must not destroy blocks while npcDestruction is off");
            healer.setHealth(healer.getMaxHealth() * .5f);
            h.assertTrue(SpellCaster.castNpc(healer, julius, "healing_ray_of_light"), "Patry must start healing");
        });
        h.runAfterDelay(90, () -> {
            boolean intact = removed(h, slab).isEmpty();
            cleanup.run();
            h.assertTrue(intact, "Healing must not change any block");
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "light_destruction_budget", timeoutTicks = 160)
    public static void twoShaftsTheSameTickLoseNoCrater(GameTestHelper test) {
        var h = HighGround.at(test, 270);
        // Deux couloirs sur la meme dalle, symetriques autour de son milieu (z = 6) : z = -2,5 et z = 14,5. Leurs
        // crateres (rayon lateral 8) ne se touchent pas, et le bord de la dalle les rogne autant l'un que l'autre.
        double laneA = -2.5, laneB = 14.5;
        var original = snapshot(h);
        fill(h, 0);
        var slab = snapshot(h);
        double split = h.absoluteVec(new Vec3(0, 0, (laneA + laneB) / 2)).z;
        var first = player(h, new Vec3(0.5, 2, laneA));
        var second = player(h, new Vec3(0.5, 2, laneB));
        first.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(13.5, 2, laneA)));
        second.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(13.5, 2, laneB)));
        double limit = BCConfig.DESTRUCTION_MILLIS.get() + 1;
        // worst[0] : chantiers limites en temps (pitNow, burst) ; worst[1] : tout le travail de Destruction dans le
        // tick, crateres en vagues compris (cratere final 9,0 x 6,0 du rayon).
        double[] worst = {0, 0};
        h.onEachTick(() -> {
            worst[0] = Math.max(worst[0], Destruction.spentMillis(h.getLevel()));
            worst[1] = Math.max(worst[1], Destruction.workMillis(h.getLevel()));
        });
        int[] alone = {0};
        h.assertTrue(cast(first, "light_shaft_of_divine_punishment"), "The isolated shaft must fire");
        h.runAfterDelay(40, () -> {
            alone[0] = removed(h, slab).size();
            BlockHistory.rewind(h.getLevel(), h.absoluteVec(new Vec3(8, 0, 6)), 30, 42);
            h.assertTrue(removed(h, slab).isEmpty(), "Anastasis must restore the isolated shaft");
            h.assertTrue(cast(first, "light_shaft_of_divine_punishment") && cast(second, "light_shaft_of_divine_punishment"),
                    "Both shafts must fire in the same tick");
        });
        h.runAfterDelay(80, () -> {
            var gone = removed(h, slab);
            long a = gone.stream().filter(pos -> pos.getZ() + .5 < split).count();
            long b = gone.size() - a;
            BlackClover.LOGGER.info("[LightTest] rayons : isole {} blocs, simultanes {} et {} ; pire tick {} ms limite en temps,"
                    + " {} ms tout compris (plafond {})", alone[0], a, b, worst[0], worst[1], limit);
            BlockHistory.rewind(h.getLevel(), h.absoluteVec(new Vec3(8, 0, 6)), 30, 42);
            first.discard();
            second.discard();
            restore(h, original);
            h.assertTrue(alone[0] > 0, "The shaft must carve the slab");
            // Un cratere perdu couterait des centaines de blocs (le cratere final en compte plusieurs centaines).
            h.assertTrue(Math.abs(a - alone[0]) <= 10 && Math.abs(b - alone[0]) <= 10,
                    "No crater may be lost when two shafts land together: " + alone[0] + " vs " + a + " / " + b);
            h.assertTrue(worst[1] > 0, "The destruction work must be measured");
            h.assertTrue(worst[0] <= limit && worst[1] <= limit,
                    "Destruction must stay within its time budget: " + worst[0] + " ms timed, " + worst[1] + " ms in all");
            h.succeed();
        });
    }

    /**
     * Tir confine : dalle de terre (et mur en {@code wallX} si non nul), mesure du rayon lateral autour de la
     * ligne de tir, absence de butin, Anastasis, puis regle desactivee.
     */
    private static void confined(GameTestHelper h, String spell, Vec3 aim, int duration, int wallX,
                                 double minRadius, double maxRadius) {
        var level = h.getLevel();
        var rule = level.getGameRules().getRule(BCGameRules.SPELL_DESTRUCTION);
        boolean previousRule = rule.get();
        double scale = BCConfig.DESTRUCTION_SCALE.get();
        BCConfig.DESTRUCTION_SCALE.set(1.0);
        rule.set(true, level.getServer());
        var original = snapshot(h);
        fill(h, wallX);
        var slab = snapshot(h);
        var player = player(h, new Vec3(0.5, 2, LANE));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(aim));
        Vec3 impact = h.absoluteVec(aim);
        // Butin : seuls comptent les objets apparus apres le tir, dans l'emprise de la dalle, et portant un bloc de la
        // dalle. Les objets deja la, ou laches par un GameTest voisin hors de l'emprise, ne sont pas le fait du sort.
        AABB footprint = new AABB(h.absolutePos(new BlockPos(MIN_X, MIN_Y, MIN_Z)),
                h.absolutePos(new BlockPos(MAX_X, MAX_Y, MAX_Z))).expandTowards(1, 1, 1).inflate(1);
        var slabItems = new java.util.HashSet<net.minecraft.world.item.Item>();
        slab.values().forEach(state -> { if (!state.isAir()) slabItems.add(state.getBlock().asItem()); });
        var present = new java.util.HashSet<UUID>();
        level.getEntitiesOfClass(ItemEntity.class, footprint).forEach(item -> present.add(item.getUUID()));
        Runnable cleanup = () -> {
            rule.set(previousRule, level.getServer());
            BCConfig.DESTRUCTION_SCALE.set(scale);
            player.discard();
            restore(h, original);
        };
        h.assertTrue(cast(player, spell), "The spell must start: " + spell);
        if (spell.equals("bright_judgment_whip")) {
            // Premier claquement au tick 5, deuxieme au tick 11 : l'entaille seule se mesure entre les deux, dans le
            // mur. Cinq crateres de rayon 2 centres de -3 a +3 blocs le long du balayage (z) :
            // rayon d'une entaille = (etendue en z - 6) / 2 (attendu 2,0 +- 1, retour client du 2026-12-02).
            h.runAfterDelay(9, () -> {
                // Blocs du mur seul (x = wallX, y > TOP), en coordonnees absolues : la dalle n'entre pas dans la mesure.
                var wall = new java.util.HashSet<BlockPos>();
                for (int y = TOP + 1; y <= 5; y++) {
                    for (int z = MIN_Z; z <= MAX_Z; z++) wall.add(h.absolutePos(new BlockPos(wallX, y, z)));
                }
                List<BlockPos> gash = removed(h, slab).stream().filter(wall::contains).toList();
                int minZ = gash.stream().mapToInt(BlockPos::getZ).min().orElse(0);
                int maxZ = gash.stream().mapToInt(BlockPos::getZ).max().orElse(-1);
                double radius = (maxZ - minZ - 6) / 2.0;
                BlackClover.LOGGER.info("[LightTest] {} : entaille de {} blocs, etendue {} en z, rayon {}",
                        spell, gash.size(), maxZ - minZ + 1, radius);
                if (gash.isEmpty() || radius < 1.0 || radius > 3.0) {
                    cleanup.run();
                    h.fail("Whip gash radius " + radius + " over " + gash.size() + " blocks, expected 2.0 +- 1");
                }
            });
        }
        int measure = duration + 10, loot = duration + 20, after = loot + duration + 10;
        h.runAfterDelay(measure, () -> {
            List<BlockPos> gone = near(removed(h, slab), impact);
            double lateral = 0;
            double trench = 0;
            double ahead = 0;
            for (BlockPos pos : gone) {
                double side = Math.abs(pos.getZ() + .5 - impact.z);
                // Rayon du premier impact : les lames et faisceaux suivants passent par le trou et creusent plus loin
                // dans l'axe (perforation voulue), en s'ecartant apres le point de convergence.
                if (Math.abs(pos.getX() + .5 - impact.x) <= 1.5) lateral = Math.max(lateral, side);
                ahead = Math.max(ahead, pos.getX() + .5 - impact.x);
                if (pos.getX() + .5 < impact.x - 6) trench = Math.max(trench, side);
            }
            BlackClover.LOGGER.info("[LightTest] {} : {} blocs retires, rayon lateral {}, au-dela de l'impact {}, tranchee {}",
                    spell, gone.size(), lateral, ahead, trench);
            if (gone.isEmpty() || lateral < minRadius || lateral > maxRadius) {
                cleanup.run();
                h.fail(spell + " carved " + gone.size() + " blocks with lateral radius " + lateral
                        + ", expected " + minRadius + " to " + maxRadius);
            }
            // Tranchee de rayon 4 ; le cratere final de rayon 9 deborde jusque dans la zone mesuree (mesure 5).
            if (spell.equals("light_shaft_of_divine_punishment") && (trench < 3.0 || trench > 6.0 || ahead < 3)) {
                cleanup.run();
                h.fail("Shaft trench radius " + trench + " (expected 3 to 6), crater reach beyond impact " + ahead);
            }
        });
        h.runAfterDelay(loot, () -> {
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, footprint,
                    item -> !present.contains(item.getUUID()) && slabItems.contains(item.getItem().getItem()));
            boolean dropped = !drops.isEmpty();
            drops.forEach(item -> BlackClover.LOGGER.info("[LightTest] {} : butin {} en {}", spell,
                    item.getItem(), item.blockPosition()));
            // Age borne au lancer : l'historique d'un test precedent au meme endroit n'est pas rejoue.
            BlockHistory.rewind(level, impact, 30, loot + 2L);
            List<BlockPos> left = removed(h, slab);
            List<BlockPos> changed = near(changed(h, slab), impact);
            if (dropped || !left.isEmpty() || !changed.isEmpty()) {
                cleanup.run();
                String detail = changed.stream().limit(3).map(pos -> h.relativePos(pos) + " " + slab.get(pos)
                        + " -> " + level.getBlockState(pos)).collect(java.util.stream.Collectors.joining("; "));
                h.fail(spell + ": loot " + dropped + ", " + left.size() + " blocks not restored, "
                        + changed.size() + " blocks differ after Anastasis" + (detail.isEmpty() ? "" : " (" + detail + ")"));
            }
            rule.set(false, level.getServer());
            if (!cast(player, spell)) {
                cleanup.run();
                h.fail("The destruction rule must not block " + spell);
            }
        });
        h.runAfterDelay(after, () -> {
            // La destruction ne fait que retirer des blocs : on cherche des blocs devenus air. Un bloc pose par un
            // GameTest voisin (pierre, eau) pendant les 126 ticks du fouet n'est pas le fait du sort.
            List<BlockPos> changed = near(removed(h, slab), impact);
            String detail = changed.stream().limit(3)
                    .map(pos -> h.relativePos(pos) + " " + slab.get(pos) + " -> " + level.getBlockState(pos)).toList().toString();
            cleanup.run();
            h.assertTrue(changed.isEmpty(), spell + " removed " + changed.size() + " blocks with bcSpellDestruction false "
                    + detail);
            h.succeed();
        });
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 at) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "LightDig"));
        Vec3 start = h.absoluteVec(at);
        player.moveTo(start.x, start.y, start.z, -90, 0);
        h.assertTrue(h.getLevel().addFreshEntity(player), "The light caster must be tracked");
        var data = ManaCapability.get(player).orElseThrow();
        data.setAttribute(MagicAttributes.LIGHT.id());
        data.setLevel(10);
        data.setMana(data.maxMana());
        player.getInventory().add(GrimoireItem.createBound(MagicAttributes.LIGHT, player));
        return player;
    }

    /**
     * Maintient Shift cote serveur : c'est le bit 1 des drapeaux partages de l'entite (ce que lit
     * {@code isShiftKeyDown}), que le paquet de Shift du client renseigne. Protege, donc pose par reflexion.
     */
    private static void sneak(ServerPlayer player, boolean on) {
        try {
            var flag = net.minecraft.world.entity.Entity.class.getDeclaredMethod("setSharedFlag", int.class, boolean.class);
            flag.setAccessible(true);
            flag.invoke(player, 1, on);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot set the sneak flag", failure);
        }
    }

    /** Lance directement le sort (charge pleine), sans passer par le cout ni la recharge de SpellCaster. */
    private static boolean cast(ServerPlayer player, String id) {
        var data = ManaCapability.get(player).orElseThrow();
        Spell spell = MagicAttributes.LIGHT.spells().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
        return spell.cast(player, new SpellContext(data, 1f, data.level()));
    }

    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) { return snapshot(h, 0); }

    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h, int shiftZ) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(h.absolutePos(new BlockPos(MIN_X, MIN_Y, MIN_Z + shiftZ)),
                h.absolutePos(new BlockPos(MAX_X, MAX_Y, MAX_Z + shiftZ)))) {
            states.put(pos.immutable(), h.getLevel().getBlockState(pos));
        }
        return states;
    }

    /** Dalle de terre jusqu'a y = 1, air au-dessus ; mur de terre en x = {@code wallX} (y 2 a 5) si non nul. */
    private static void fill(GameTestHelper h, int wallX) { fill(h, wallX, 0); }

    private static void fill(GameTestHelper h, int wallX, int shiftZ) {
        for (int x = MIN_X; x <= MAX_X; x++) {
            for (int z = MIN_Z + shiftZ; z <= MAX_Z + shiftZ; z++) {
                for (int y = MIN_Y; y <= MAX_Y; y++) {
                    boolean solid = y <= TOP || wallX != 0 && x == wallX && y <= 5;
                    h.setBlock(new BlockPos(x, y, z), solid ? Blocks.DIRT : Blocks.AIR);
                }
            }
        }
    }

    private static List<BlockPos> removed(GameTestHelper h, Map<BlockPos, BlockState> before) {
        List<BlockPos> gone = new ArrayList<>();
        before.forEach((pos, state) -> {
            if (!state.isAir() && h.getLevel().getBlockState(pos).isAir()) gone.add(pos);
        });
        return gone;
    }

    /**
     * Ne garde que les blocs a moins de 8 blocs de la ligne de tir (le cratere final du rayon, de rayon 9, mesure 8
     * sur la grille) : les structures voisines d'autres GameTests (eau, lave, pierre formee) peuvent deborder sur
     * les bords de la dalle, au-dela.
     */
    private static List<BlockPos> near(List<BlockPos> positions, Vec3 impact) {
        return positions.stream().filter(pos -> Math.abs(pos.getZ() + .5 - impact.z) <= 8).toList();
    }

    private static List<BlockPos> changed(GameTestHelper h, Map<BlockPos, BlockState> before) {
        List<BlockPos> differ = new ArrayList<>();
        before.forEach((pos, state) -> {
            BlockState now = h.getLevel().getBlockState(pos);
            // L'eau qui coule depuis une structure voisine n'est pas le fait du sort (la destruction ne pose pas de
            // fluide hors des blocs gorges d'eau, qu'elle ne retire pas).
            // Le bouton de depart d'un GameTest voisin peut tomber dans l'emprise mesuree (vu le 7 decembre 2026 : un
            // bouton de pierre en z = -2 a la place de la terre) : il n'est pas non plus le fait du sort.
            if (now != state && now.getFluidState().isEmpty() && !now.is(net.minecraft.tags.BlockTags.BUTTONS)) differ.add(pos);
        });
        return differ;
    }

    private static void restore(GameTestHelper h, Map<BlockPos, BlockState> states) {
        states.forEach((pos, state) -> {
            if (h.getLevel().getBlockState(pos) != state) {
                h.getLevel().setBlock(pos, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        });
    }
}
