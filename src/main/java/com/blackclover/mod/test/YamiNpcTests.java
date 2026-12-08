package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.YamiEntity;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.dark.DarkCombat;
import com.blackclover.mod.magic.dark.DimensionTimeline;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgRank;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * PNJ Yami Sukehiro (docs/gameplay/YAMI_PNJ.md) : chaque technique des tenebres lancee par l'IA sur une cible, la
 * recharge, l'ultime reserve au combat engage, le grade et l'equilibrage. Le kit joueur garde ses propres tests
 * ({@link DarkMagicTests}).
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class YamiNpcTests {
    private static final String SLASH = "dark_cloaked_slash", THRUST = "death_thrust", KI = "ki_perception",
            HOLE = "black_hole", MOON = "black_moon", DIMENSION = "dimension_slash";

    private YamiNpcTests() {}

    // ---------------------------------------------------------------- les techniques du PNJ

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 30)
    public static void yamiNpcSlashHitsItsTarget(GameTestHelper h) {
        arena(h);
        wall(h, 8);
        var yami = yami(h, 4.5, .5);
        var target = target(h, 4.5, 6.5);
        float before = target.getHealth();
        h.assertTrue(SpellCaster.castNpc(yami, target, SLASH), "Yami must cast the slash on his target");
        h.assertTrue(DarkCombat.committed(yami) && yami.isCommittedToSpell(), "The slash commits the NPC");
        h.runAfterDelay(4, () -> h.assertTrue(target.getHealth() == before, "No damage before tick 5"));
        h.runAfterDelay(12, () -> {
            h.assertTrue(target.getHealth() < before, "The wave must reach the target");
            finish(h, yami, target);
        });
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 30)
    public static void yamiNpcThrustRushesAndPierces(GameTestHelper h) {
        arena(h);
        wall(h, 8);
        var yami = yami(h, 4.5, 1.5);
        var target = target(h, 4.5, 6.5);
        float before = target.getHealth();
        h.assertTrue(SpellCaster.castNpc(yami, target, THRUST), "Yami must cast the death thrust at five blocks");
        h.runAfterDelay(8, () -> h.assertTrue(target.getHealth() == before, "No damage before tick 9"));
        h.runAfterDelay(12, () -> {
            h.assertTrue(target.getHealth() < before, "The thrust must land after the rush");
            finish(h, yami, target);
        });
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 30)
    public static void yamiNpcKiDodgesAndRipostes(GameTestHelper h) {
        arena(h);
        var yami = yami(h, 4.5, 4.5);
        var target = target(h, 4.5, 6.5);
        float before = target.getHealth();
        h.assertTrue(SpellCaster.castNpc(yami, target, KI), "Yami must take the ki stance when his target is close");
        h.assertTrue(DarkCombat.inStance(yami) && !DarkCombat.committed(yami), "The stance does not commit the NPC");
        float health = yami.getHealth();
        yami.invulnerableTime = 0;
        h.assertTrue(!yami.hurt(yami.damageSources().mobAttack(target), 4) && yami.getHealth() == health,
                "The first blow is dodged");
        Vec3 stood = yami.position();
        h.runAfterDelay(7, () -> {
            h.assertTrue(target.getHealth() < before, "The blade answers the close attacker: moved "
                    + yami.position().subtract(stood) + ", distance " + yami.distanceTo(target) + ", stance "
                    + DarkCombat.inStance(yami) + ", health " + target.getHealth() + "/" + before);
            finish(h, yami, target);
        });
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 110)
    public static void yamiNpcBlackHoleOpensOnItsTarget(GameTestHelper h) {
        arena(h);
        var yami = yami(h, 4.5, .5);
        var target = target(h, 4.5, 7.5);
        float before = target.getHealth();
        h.assertTrue(SpellCaster.castNpc(yami, target, HOLE), "Yami must open the black hole at seven blocks");
        h.assertTrue(DarkCombat.holeOpen(yami), "The hole is open");
        h.runAfterDelay(86, () -> h.assertTrue(target.getHealth() == before, "The implosion waits for tick 88"));
        h.runAfterDelay(92, () -> {
            h.assertTrue(target.getHealth() < before, "The implosion must hurt the target it opened on");
            finish(h, yami, target);
        });
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 40)
    public static void yamiNpcRaisesTheBlackMoon(GameTestHelper h) {
        arena(h);
        var yami = yami(h, 4.5, 2.5);
        var target = target(h, 4.5, 6.5);
        h.assertTrue(SpellCaster.castNpc(yami, target, MOON), "Yami must raise the Black Moon");
        h.runAfterDelay(20, () -> {
            h.assertTrue(DarkCombat.moonRisen(yami), "The Moon is up after its rise");
            finish(h, yami, target);
        });
    }

    @GameTest(template = "platform", batch = "yami_npc_ultimate", timeoutTicks = DimensionTimeline.RELEASE + 30)
    public static void yamiNpcKeepsHisUltimateForAnEngagedFight(GameTestHelper h) {
        arena(h);
        var yami = yami(h, 4.5, .5);
        var target = target(h, 4.5, 7.5);
        float before = target.getHealth();
        h.assertTrue(!SpellCaster.castNpc(yami, target, DIMENSION), "At full health the ultimate is kept back");
        yami.setHealth(yami.getMaxHealth() * .4f);
        h.assertTrue(SpellCaster.castNpc(yami, target, DIMENSION), "Below half health Yami releases the dimension slash");
        h.assertTrue(DarkCombat.slashing(yami) && yami.isCommittedToSpell(), "The cinematic commits the NPC");
        // Les lots tournent en parallele : un sort de zone voisin peut entamer la cible. On mesure donc la coupe
        // elle-meme, entre juste avant et juste apres l'impact, plutot qu'une vie strictement intacte jusque-la.
        float[] beforeImpact = {before};
        h.runAfterDelay(DimensionTimeline.IMPACT - 2, () -> beforeImpact[0] = target.getHealth());
        h.runAfterDelay(DimensionTimeline.IMPACT + 2, () -> h.assertTrue(target.getHealth() < beforeImpact[0] - 1,
                "The cut reaches the target at the impact"));
        h.runAfterDelay(DimensionTimeline.RELEASE + 3, () -> {
            h.assertTrue(!DarkCombat.committed(yami), "Yami is released at the end of the cinematic");
            finish(h, yami, target);
        });
    }

    // ---------------------------------------------------------------- recharge et regles

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 60)
    public static void yamiNpcCooldownBlocksAnImmediateRecast(GameTestHelper h) {
        arena(h);
        wall(h, 8);
        var yami = yami(h, 4.5, .5);
        var target = target(h, 4.5, 6.5);
        h.assertTrue(SpellCaster.castNpc(yami, target, SLASH), "The first slash is cast");
        h.assertTrue(!SpellCaster.castNpc(yami, target, SLASH), "An immediate recast is refused");
        h.runAfterDelay(10, () -> {
            h.assertTrue(!yami.isCommittedToSpell(), "The slash no longer commits the NPC");
            h.assertTrue(!SpellCaster.castNpc(yami, target, SLASH), "The cooldown still refuses the slash");
        });
        h.runAfterDelay(34, () -> {
            h.assertTrue(SpellCaster.castNpc(yami, target, SLASH), "Once the cooldown is over the slash comes back");
            finish(h, yami, target);
        });
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 20)
    public static void yamiNpcRespectsRangesAndSight(GameTestHelper h) {
        arena(h);
        var yami = yami(h, 4.5, .5);
        var near = target(h, 4.5, 2.5);
        h.assertTrue(!SpellCaster.castNpc(yami, near, HOLE), "The black hole needs six blocks");
        h.assertTrue(!SpellCaster.castNpc(yami, near, SLASH), "The slash is not used point-blank");
        var far = target(h, 4.5, 8.5);
        h.assertTrue(!SpellCaster.castNpc(yami, far, THRUST), "The thrust stops at seven blocks");
        wall(h, 5);
        h.assertTrue(!SpellCaster.castNpc(yami, far, HOLE), "No black hole without sight of the target");
        finish(h, yami, near, far);
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 10)
    public static void yamiIsACaptainBelowJuliusAndLucifero(GameTestHelper h) {
        arena(h);
        var definition = RpgNpcDefinition.YAMI;
        h.assertTrue(definition.rank() == RpgRank.CAPTAIN, "Yami is a captain");
        h.assertTrue(definition.rank().power() < RpgNpcDefinition.JULIUS.rank().power()
                && definition.rank().power() < RpgNpcDefinition.LUCIFERO.rank().power(), "His rank is below Julius and Lucifero");
        var yami = yami(h, 2.5, 2.5);
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(6, 2, 2));
        julius.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(julius.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        var lucifero = h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), new BlockPos(6, 2, 6));
        lucifero.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(lucifero.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        var captain = target(h, 2.5, 6.5);
        h.assertTrue(yami.getMaxHealth() < julius.getMaxHealth() * .8f, "Yami is clearly weaker than Julius: "
                + yami.getMaxHealth() + " / " + julius.getMaxHealth());
        h.assertTrue(yami.getMaxHealth() < lucifero.getMaxHealth(), "and than Lucifero: " + yami.getMaxHealth()
                + " / " + lucifero.getMaxHealth());
        h.assertTrue(yami.getMaxHealth() > captain.getMaxHealth() * 2, "but dreadful among captains: "
                + yami.getMaxHealth() + " / " + captain.getMaxHealth());
        finish(h, yami, julius, lucifero, captain);
    }

    @GameTest(template = "platform", batch = "yami_npc", timeoutTicks = 10)
    public static void yamiNpcKitEquipmentAndSpawnRules(GameTestHelper h) {
        arena(h);
        var definition = RpgNpcDefinition.YAMI;
        h.assertTrue("yami_sukehiro".equals(definition.id()) && MagicAttributes.DARK.id().equals(definition.magic()),
                "Yami casts the dark magic");
        h.assertTrue(definition.faction().equals(RpgNpcDefinition.JULIUS.faction()) && definition.style() == CombatStyle.SWORD,
                "A Clover magic knight with a sword");
        for (Spell spell : MagicAttributes.DARK.spells()) {
            h.assertTrue(definition.knowsSpell(spell.id()) && spell.npcUse() != null, "Yami knows " + spell.id());
        }
        var spawn = definition.spawn();
        h.assertTrue(spawn.unique().getDefault() && spawn.chance().getDefault() > 0 && spawn.chance().getDefault() < .01
                && spawn.minimumLevel().getDefault() == 30 && spawn.biomes().getDefault().contains("minecraft:plains"),
                "Rare unique natural spawn in the plains, level 30");
        var devil = RpgNpcDefinition.LUCIFERO.spawn();
        h.assertTrue(devil.unique().getDefault() && devil.chance().getDefault() > 0
                && devil.chance().getDefault() < spawn.chance().getDefault() && devil.minimumLevel().getDefault() == 50
                && devil.biomes().getDefault().contains("minecraft:dark_forest"), "Lucifero spawns very rarely in dark biomes");
        var yami = yami(h, 4.5, 4.5);
        h.assertTrue(yami.getMainHandItem().is(ModItems.YAMI_KATANA.get()), "Yami holds his katana");
        finish(h, yami);
    }

    // ---------------------------------------------------------------- confinement

    /*
     * L'ultime file au-dela de sa cible et le trou noir arrache le terrain : comme les lots de tenebres du joueur,
     * l'echelle de l'ultime est reduite au dixieme et la destruction des PNJ coupee le temps de ces lots, puis tout
     * est rendu.
     */
    private static double dimensionScale = -1;
    private static Boolean npcDestruction;

    private static void confine() {
        if (dimensionScale < 0) dimensionScale = BCConfig.DARK_DIMENSION_SCALE.get();
        if (npcDestruction == null) npcDestruction = BCConfig.NPC_DESTRUCTION.get();
        BCConfig.DARK_DIMENSION_SCALE.set(.1);
        BCConfig.NPC_DESTRUCTION.set(false);
    }

    private static void unconfine(ServerLevel level) {
        if (dimensionScale >= 0) BCConfig.DARK_DIMENSION_SCALE.set(dimensionScale);
        if (npcDestruction != null) BCConfig.NPC_DESTRUCTION.set(npcDestruction);
        dimensionScale = -1;
        npcDestruction = null;
        // Un test qui echoue n'appelle pas finish() : son Yami et sa cible resteraient dans le monde, sur la
        // trajectoire des lots suivants (une cible projetee par le Poing de Lucifero les percutait). Aucun autre lot
        // ne tourne pendant celui-ci : les capitaines de Spade restants sont les siens.
        for (var yami : level.getEntities(ModEntities.YAMI.get(), yami -> true)) {
            DarkCombat.clear(yami);
            yami.discard();
        }
        for (var captain : level.getEntities(ModEntities.CAPTAIN.get(), captain -> true)) captain.discard();
        com.blackclover.mod.magic.Destruction.clearJobs(level);
        BlockHistory.rewind(level, Vec3.ZERO, 1e7, Long.MAX_VALUE / 4);
    }

    @BeforeBatch(batch = "yami_npc")
    public static void confineSpells(ServerLevel level) { confine(); }

    @AfterBatch(batch = "yami_npc")
    public static void restoreSpells(ServerLevel level) { unconfine(level); }

    @BeforeBatch(batch = "yami_npc_ultimate")
    public static void confineUltimate(ServerLevel level) { confine(); }

    @AfterBatch(batch = "yami_npc_ultimate")
    public static void restoreUltimate(ServerLevel level) { unconfine(level); }

    // ---------------------------------------------------------------- outils

    /** Sol de bedrock ; les PNJ et monstres laisses par d'autres lots sont retires de la scene. */
    private static void arena(GameTestHelper h) {
        AABB scene = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(9, 8, 9)));
        h.getLevel().getEntitiesOfClass(Mob.class, scene).forEach(Mob::discard);
        fill(h, 0, Blocks.BEDROCK);
        fill(h, 1, Blocks.BEDROCK);
    }

    private static void fill(GameTestHelper h, int y, Block block) {
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) h.setBlock(new BlockPos(x, y, z), block);
    }

    private static void wall(GameTestHelper h, int z) {
        for (int x = 0; x <= 8; x++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.OBSIDIAN);
    }

    private static YamiEntity yami(GameTestHelper h, double x, double z) {
        return place(h, ModEntities.YAMI.get(), x, z);
    }

    /** Capitaine de Pique : hostile aux chevaliers de Clover. Ces tests portent sur les sorts, il n'esquive pas. */
    private static RpgNpcEntity target(GameTestHelper h, double x, double z) {
        return place(h, ModEntities.CAPTAIN.get(), x, z);
    }

    private static <T extends RpgNpcEntity> T place(GameTestHelper h, EntityType<T> type, double x, double z) {
        T npc = h.spawnWithNoFreeWill(type, new BlockPos((int) x, 2, (int) z));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        npc.moveTo(at.x, at.y, at.z, 0, 0);
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        CombatEvasion.exhaust(npc);
        h.onEachTick(() -> CombatEvasion.exhaust(npc));
        return npc;
    }

    private static void finish(GameTestHelper h, Entity... entities) {
        for (Entity entity : entities) {
            if (entity instanceof LivingEntity living) DarkCombat.clear(living);
            entity.discard();
        }
        h.succeed();
    }
}
