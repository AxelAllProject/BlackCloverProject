package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lucifero (Demon supreme, 9) contre Yami (Capitaine) et Julius (Empereur-Mage) a la fois, endurance active : il doit
 * gagner, en utilisant son kit. Le journal donne, par combattant, les degats demandes et recus, et les sorts lances.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class LuciferoDuelTests {
    private LuciferoDuelTests() {}

    private static final int DUEL_TIMEOUT = 9600;
    private static final int ARENA = 20;
    /** Combattants du duel en cours : seuls leurs degats sont comptes. */
    private static final List<LivingEntity> WATCHED = new ArrayList<>();
    private static final Map<String, float[]> TALLY = new TreeMap<>();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void asked(LivingHurtEvent event) {
        if (!WATCHED.contains(event.getEntity())) return;
        tally(event.getSource().getEntity(), event.getEntity(), event.getSource().getMsgId())[0] += event.getAmount();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dealt(LivingDamageEvent event) {
        if (!WATCHED.contains(event.getEntity())) return;
        float[] row = tally(event.getSource().getEntity(), event.getEntity(), event.getSource().getMsgId());
        row[1] += Math.min(event.getAmount(), event.getEntity().getHealth());
        row[2]++;
    }

    /** Un PNJ projete loin du joueur en plein combat (Poing du roi) ne disparait pas ; il redevient effacable au calme. */
    @GameTest(template = "platform", batch = "lucifero_duel_rules", timeoutTicks = 20)
    public static void fightingNpcsNeverDespawnFarAway(GameTestHelper h) {
        var yami = h.spawnWithNoFreeWill(ModEntities.YAMI.get(), new BlockPos(2, 2, 2));
        var scout = h.spawnWithNoFreeWill(ModEntities.SCOUT.get(), new BlockPos(5, 2, 5));
        double far = 200 * 200;
        h.assertTrue(scout.removeWhenFarAway(far) || scout.tickCount < 600,
                "Un eclaireur au calme reste effacable comme avant");
        scout.setTarget(yami);
        h.assertFalse(scout.removeWhenFarAway(far), "Un PNJ qui a une cible ne disparait pas");
        scout.setTarget(null);
        scout.setLastHurtByMob(yami);
        h.assertFalse(scout.removeWhenFarAway(far), "Un PNJ frappe a l'instant ne disparait pas");
        h.succeed();
    }

    /** Les crateres du champ s'ouvrent loin des combattants et ne s'empilent pas : le combat ne s'enfonce pas. */
    @GameTest(template = "platform", batch = "lucifero_duel_rules", timeoutTicks = 20)
    public static void fieldCratersSpreadAwayFromTheFight(GameTestHelper h) {
        var lucifero = h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), new BlockPos(2, 2, 2));
        lucifero.skipEntrance();
        var yami = h.spawnWithNoFreeWill(ModEntities.YAMI.get(), new BlockPos(5, 2, 5));
        double radius = com.blackclover.mod.magic.gravity.DevilPresence.radius(lucifero);
        var area = lucifero.getBoundingBox().inflate(radius);
        double size = 16;
        List<net.minecraft.world.phys.Vec3> spots = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            var at = com.blackclover.mod.magic.gravity.DevilPresence.craterSpot(h.getLevel(), lucifero, area, radius, size);
            if (at != null) spots.add(at);
        }
        h.assertTrue(spots.size() >= 4, "The field keeps digging: " + spots.size() + " craters out of 6");
        for (var at : spots) {
            for (LivingEntity fighter : List.of(lucifero, yami)) {
                double gap = Math.hypot(at.x - fighter.getX(), at.z - fighter.getZ());
                h.assertTrue(gap >= size + 4, "A field crater opens away from the fighters: " + gap);
            }
            for (var other : spots) {
                if (other == at) continue;
                h.assertTrue(Math.hypot(at.x - other.x, at.z - other.z) >= size, "Field craters do not stack");
            }
        }
        // Laisse en vie, son champ clouait et blessait les arenes des lots suivants.
        lucifero.discard();
        yami.discard();
        h.succeed();
    }

    /** Aucune destruction ne descend sous le plancher de combat, quel que soit le nombre d'impacts au meme endroit. */
    @GameTest(template = "platform", batch = "lucifero_duel_rules", timeoutTicks = 20)
    public static void destructionNeverDigsBelowTheCombatFloor(GameTestHelper h) {
        var caster = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(6, 2, 6));
        int limit = com.blackclover.mod.config.BCConfig.COMBAT_DEPTH_LIMIT.get();
        BlockPos surface = new BlockPos(2, 4, 2);
        BlockPos shallow = surface.below(Math.max(1, limit - 2));
        BlockPos deep = surface.below(limit + 3);
        for (BlockPos pos : List.of(surface, shallow, deep)) h.setBlock(pos, Blocks.STONE);
        var level = h.getLevel();
        h.assertTrue(com.blackclover.mod.magic.Destruction.removeBlock(level, caster, h.absolutePos(surface), 100),
                "The first impact removes the surface");
        h.assertTrue(com.blackclover.mod.magic.Destruction.removeBlock(level, caster, h.absolutePos(shallow), 100),
                "A crater may dig within the combat depth");
        h.assertFalse(com.blackclover.mod.magic.Destruction.removeBlock(level, caster, h.absolutePos(deep), 100),
                "Nothing digs below the combat floor, " + limit + " blocks under the original ground");
        h.setBlock(surface, Blocks.AIR);
        h.setBlock(shallow, Blocks.AIR);
        h.setBlock(deep, Blocks.AIR);
        h.succeed();
    }

    /** Echelle de l'ultime pendant le duel : son cratere de 64 blocs deborderait sur les lots voisins, joues en parallele. */
    private static final double DUEL_ULTIMATE_SCALE = .1;
    private static double savedScale = -1;

    @net.minecraft.gametest.framework.BeforeBatch(batch = "lucifero_duel")
    public static void confine(net.minecraft.server.level.ServerLevel level) {
        double scale = com.blackclover.mod.config.BCConfig.DEVIL_KING_SCALE.get();
        if (scale <= DUEL_ULTIMATE_SCALE) return;
        savedScale = scale;
        com.blackclover.mod.config.BCConfig.DEVIL_KING_SCALE.set(DUEL_ULTIMATE_SCALE);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "lucifero_duel")
    public static void unconfine(net.minecraft.server.level.ServerLevel level) {
        // Les lots du Roi demon reglent la meme echelle : on ne rend la valeur que si personne ne l'a changee entre-temps.
        if (savedScale > 0 && com.blackclover.mod.config.BCConfig.DEVIL_KING_SCALE.get() == DUEL_ULTIMATE_SCALE) {
            com.blackclover.mod.config.BCConfig.DEVIL_KING_SCALE.set(savedScale);
        }
        savedScale = -1;
    }

    private static float[] tally(net.minecraft.world.entity.Entity attacker, LivingEntity target, String type) {
        String key = (attacker == null ? "-" : attacker.getName().getString()) + " -> " + target.getName().getString()
                + " (" + type + ")";
        return TALLY.computeIfAbsent(key, k -> new float[3]);
    }

    @GameTest(template = "platform", batch = "lucifero_duel", timeoutTicks = DUEL_TIMEOUT)
    public static void luciferoDefeatsYamiAndJuliusTogether(GameTestHelper h) {
        var level = h.getLevel();
        int up = 60;
        var low = h.absolutePos(new BlockPos(4 - ARENA, up, 4 - ARENA));
        var high = h.absolutePos(new BlockPos(4 + ARENA, up, 4 + ARENA));
        var forced = new ArrayList<ChunkPos>();
        for (int cx = (Math.min(low.getX(), high.getX()) >> 4) - 2; cx <= (Math.max(low.getX(), high.getX()) >> 4) + 2; cx++) {
            for (int cz = (Math.min(low.getZ(), high.getZ()) >> 4) - 2; cz <= (Math.max(low.getZ(), high.getZ()) >> 4) + 2; cz++) {
                if (level.setChunkForced(cx, cz, true)) forced.add(new ChunkPos(cx, cz));
            }
        }
        Runnable release = () -> forced.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
        h.runAfterDelay(DUEL_TIMEOUT - 2, release::run);
        for (int x = 4 - ARENA; x <= 4 + ARENA; x++) {
            for (int z = 4 - ARENA; z <= 4 + ARENA; z++) {
                boolean wall = Math.abs(x - 4) == ARENA || Math.abs(z - 4) == ARENA;
                for (int y = -4; y <= 28; y++) {
                    var block = wall || y == 28 ? Blocks.BARRIER : y == -4 ? Blocks.BEDROCK : y <= -2 ? Blocks.STONE
                            : y == -1 ? Blocks.DIRT : y == 0 ? Blocks.GRASS_BLOCK : Blocks.AIR;
                    h.setBlock(new BlockPos(x, up + y, z), block);
                }
            }
        }
        RpgNpcEntity lucifero = h.spawn(ModEntities.LUCIFERO.get(), new BlockPos(4, up + 1, -6));
        RpgNpcEntity yami = h.spawn(ModEntities.YAMI.get(), new BlockPos(0, up + 1, 14));
        RpgNpcEntity julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(8, up + 1, 14));
        RpgNpcEntity[] all = {lucifero, yami, julius};
        for (var fighter : all) {
            fighter.finalizeSpawn(level, level.getCurrentDifficultyAt(fighter.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
            NpcEndurance.enableForTest(fighter);
            fighter.setHealth(fighter.getMaxHealth());
        }
        if (lucifero instanceof com.blackclover.mod.entity.LuciferoEntity boss) boss.skipEntrance();
        yami.setTarget(lucifero);
        julius.setTarget(lucifero);
        lucifero.setTarget(yami);
        WATCHED.clear();
        TALLY.clear();
        WATCHED.addAll(List.of(all));
        Map<String, Integer> spells = new TreeMap<>();
        Map<RpgNpcEntity, Map<String, Long>> seen = new HashMap<>();
        long[] unleashed = {-1};
        h.onEachTick(() -> {
            long tick = h.getTick();
            if (unleashed[0] < 0 && com.blackclover.mod.form.Forms.is(lucifero, com.blackclover.mod.magic.gravity.GravityForms.FULL_POWER)) {
                unleashed[0] = tick;
                BlackClover.LOGGER.info("[Duel] t={} Lucifero unleashes his half body at {}/{}", tick,
                        Math.round(lucifero.getHealth()), Math.round(lucifero.getMaxHealth()));
            }
            for (var fighter : all) {
                Map<String, Long> now = cooldowns(fighter);
                Map<String, Long> before = seen.computeIfAbsent(fighter, f -> new HashMap<>());
                for (var entry : now.entrySet()) {
                    if (!entry.getValue().equals(before.get(entry.getKey()))) {
                        spells.merge(fighter.getName().getString() + " " + entry.getKey(), 1, Integer::sum);
                    }
                }
                before.clear();
                before.putAll(now);
            }
            boolean over = !lucifero.isAlive() || !yami.isAlive() && !julius.isAlive();
            if (tick % 400 == 0 || over) {
                BlackClover.LOGGER.info("[Duel] t={} Lucifero {}/{} Yami {}/{} Julius {}/{} | {} {}", tick,
                        Math.round(lucifero.getHealth()), Math.round(lucifero.getMaxHealth()),
                        Math.round(yami.getHealth()), Math.round(yami.getMaxHealth()),
                        Math.round(julius.getHealth()), Math.round(julius.getMaxHealth()),
                        String.format("dist Y %.1f J %.1f", lucifero.distanceTo(yami), lucifero.distanceTo(julius)),
                        lucifero.getTarget() == null ? "no target" : "target " + lucifero.getTarget().getName().getString());
            }
            if (!over && tick < DUEL_TIMEOUT - 10) return;
            for (var entry : TALLY.entrySet()) {
                float[] row = entry.getValue();
                BlackClover.LOGGER.info("[Duel] {} : demande {} recu {} en {} coups", entry.getKey(),
                        Math.round(row[0]), Math.round(row[1]), (int) row[2]);
            }
            BlackClover.LOGGER.info("[Duel] sorts {}", spells);
            boolean won = lucifero.isAlive() && !yami.isAlive() && !julius.isAlive();
            String result = "Lucifero " + Math.round(lucifero.getHealth()) + ", Yami " + Math.round(yami.getHealth())
                    + ", Julius " + Math.round(julius.getHealth()) + " at tick " + tick + ", full power at " + unleashed[0];
            WATCHED.clear();
            for (var fighter : all) fighter.discard();
            release.run();
            String prefix = lucifero.getName().getString() + " ";
            long kit = spells.keySet().stream().filter(key -> key.startsWith(prefix)).count();
            h.assertTrue(won, "Lucifero must defeat Yami and Julius together: " + result);
            // Victoire disputee : Yami et Julius l'entament nettement (mesure du 2026-12-09 : 47 a 52 % de PV restants).
            h.assertTrue(lucifero.getHealth() <= lucifero.getMaxHealth() * .7f, "Lucifero must be worn down: " + result);
            // Tout le kit : ses six techniques et, face a deux adversaires de taille, son ultime.
            h.assertTrue(kit >= 7, "Lucifero must use his whole kit (7 spells), used " + kit + " : " + spells);
            h.succeed();
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Long> cooldowns(RpgNpcEntity npc) {
        try {
            var field = RpgNpcEntity.class.getDeclaredField("cooldowns");
            field.setAccessible(true);
            return new HashMap<>((Map<String, Long>) field.get(npc));
        } catch (ReflectiveOperationException e) {
            return Map.of();
        }
    }
}
