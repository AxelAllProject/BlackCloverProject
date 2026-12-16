package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.ElementBoltEntity;
import com.blackclover.mod.entity.ElementFieldEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.element.Element;
import com.blackclover.mod.magic.element.ElementMagic;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgIdentity;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgNpcSpawns;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRace;
import com.blackclover.mod.rpg.StoryCamp;
import com.blackclover.mod.rpg.StoryLine;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

/** Mages sans nom : magie elementaire, element de chaque individu, groupes et escarmouches (PROGRESSION.md, section 7). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class ElementMageTests {
    private ElementMageTests() {}

    // ---------------------------------------------------------------- sorts

    /** Les six projectiles partent par le chemin commun des PNJ, touchent un ennemi et laissent leur marque. */
    @GameTest(template = "platform", batch = "element_spells", timeoutTicks = 330)
    public static void everyElementBoltHitsAndMarks(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        RpgNpcEntity caster = still(h, ModEntities.CLOVER_SENIOR.get(), 4, 1);
        RpgNpcEntity target = still(h, ModEntities.CAPTAIN.get(), 4, 7);
        Vec3 mark = target.position();
        Element[] all = Element.values();
        for (Element element : all) {
            long start = 2 + element.ordinal() * 50L;
            h.runAtTickTime(start, () -> {
                reset(target, mark);
                caster.setElement(element);
                h.assertTrue(SpellCaster.castNpc(caster, target, ElementMagic.boltId(element)), element + " bolt must leave");
                h.assertTrue(!SpellCaster.castNpc(caster, target, ElementMagic.boltId(element)), element + " bolt must recharge");
            });
            boolean[] marked = new boolean[1];
            for (int t = 1; t < 46; t++) h.runAtTickTime(start + t, () -> marked[0] |= marked(element, target, mark));
            h.runAtTickTime(start + 46, () -> {
                float lost = target.getMaxHealth() - target.getHealth();
                h.assertTrue(lost > .5f && lost < 12, element + " bolt must hurt a little: " + lost);
                h.assertTrue(marked[0], element + " bolt must leave its mark");
            });
        }
        h.runAtTickTime(310, () -> finish(h, caster, target));
    }

    /** Les six zones s'annoncent : rien avant leur delai, une seule frappe ensuite, et un allie dedans est epargne. */
    @GameTest(template = "platform", batch = "element_spells", timeoutTicks = 330)
    public static void everyElementFieldWarnsThenStrikesOnce(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        RpgNpcEntity caster = still(h, ModEntities.CLOVER_SENIOR.get(), 4, 1);
        RpgNpcEntity target = still(h, ModEntities.CAPTAIN.get(), 4, 6);
        RpgNpcEntity friend = still(h, ModEntities.CLOVER_KNIGHT.get(), 5, 6);
        Vec3 mark = target.position();
        for (Element element : Element.values()) {
            long start = 2 + element.ordinal() * 50L;
            boolean[] marked = new boolean[1];
            h.runAtTickTime(start, () -> {
                reset(target, mark);
                caster.setElement(element);
                h.assertTrue(SpellCaster.castNpc(caster, target, ElementMagic.fieldId(element)), element + " field must open");
            });
            h.runAtTickTime(start + element.fieldDelay() - 3, () -> h.assertTrue(
                    target.getHealth() == target.getMaxHealth(), element + " field must warn before it strikes"));
            for (int t = 1; t < 46; t++) h.runAtTickTime(start + t, () -> marked[0] |= marked(element, target, mark));
            h.runAtTickTime(start + 46, () -> {
                float lost = target.getMaxHealth() - target.getHealth();
                h.assertTrue(lost > 1 && lost < 16 && marked[0], element + " field must strike once and mark: " + lost + " / " + marked[0]);
                h.assertTrue(friend.getHealth() == friend.getMaxHealth(), element + " field must spare allies");
                h.assertTrue(h.getLevel().getEntitiesOfClass(ElementFieldEntity.class, target.getBoundingBox().inflate(3)).isEmpty(),
                        element + " field must fade");
            });
        }
        h.runAtTickTime(310, () -> finish(h, caster, target, friend));
    }

    /** Un pas de cote suffit contre la zone ; un mur arrete le projectile sans s'abimer. */
    @GameTest(template = "platform", batch = "element_spells", timeoutTicks = 80)
    public static void steppingOutOrTakingCoverWorks(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        RpgNpcEntity caster = still(h, ModEntities.CLOVER_SENIOR.get(), 1, 1);
        RpgNpcEntity target = still(h, ModEntities.SCOUT.get(), 1, 4);
        Vec3 aside = h.absoluteVec(new Vec3(6.5, 2, 6.5));
        BlockPos wall = new BlockPos(6, 3, 4);
        h.runAtTickTime(2, () -> {
            caster.setElement(Element.EARTH);
            h.assertTrue(SpellCaster.castNpc(caster, target, ElementMagic.fieldId(Element.EARTH)), "The field must open");
        });
        h.runAtTickTime(12, () -> target.setPos(aside));
        h.runAtTickTime(40, () -> {
            h.assertTrue(target.getHealth() == target.getMaxHealth(), "Leaving the ring must avoid the strike");
            for (int y = 2; y <= 4; y++) for (int x = 5; x <= 7; x++) h.setBlock(new BlockPos(x, y, 4), net.minecraft.world.level.block.Blocks.DIRT);
            caster.setPos(h.absoluteVec(new Vec3(6.5, 2, 1.5)));
            h.assertTrue(!SpellCaster.castNpc(caster, target, ElementMagic.boltId(Element.EARTH)), "No shot without a line of sight");
            ElementBoltEntity.launch(caster, target, Element.EARTH, 5);
        });
        h.runAtTickTime(75, () -> {
            h.assertTrue(target.getHealth() == target.getMaxHealth(), "The wall must stop the bolt");
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.DIRT, wall);
            finish(h, caster, target);
        });
    }

    /** Un bandit n'a que son projectile ; les mages gradees ont aussi la zone. Aucun joueur ne peut choisir ces magies. */
    @GameTest(template = "platform", batch = "element_data", timeoutTicks = 20)
    public static void elementsBelongToNamelessMagesOnly(GameTestHelper h) {
        for (Element element : Element.values()) {
            h.assertTrue(MagicAttributes.get(element.magicId()) == MagicAttributes.of(element), element + " is registered");
            h.assertTrue(RpgCharacters.all().stream().noneMatch(character -> character.magic() == MagicAttributes.of(element)),
                    element + " must not be playable");
        }
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "element_test"));
        ManaData data = ManaCapability.get(player).orElseThrow();
        h.assertTrue(!RpgIdentity.create(player, data, Element.FIRE.magicId(), RpgRace.HUMAN, RpgKingdom.CLOVER, CombatStyle.FISTS)
                && data.attribute() == null, "The server must refuse an NPC magic");
        for (RpgNpcDefinition definition : RpgNpcDefinition.values()) {
            if (definition.retired()) continue;
            RpgNpcEntity npc = create(h, definition);
            Element element = npc.element();
            // Les morts-vivants de Rades sont sans nom mais sans magie.
            h.assertTrue((definition.nameless() && !definition.elements().isEmpty()) == (element != null), definition + " element: " + element);
            if (element == null) continue;
            h.assertTrue(npc.knowsSpell(ElementMagic.boltId(element)), definition + " must know its bolt");
            h.assertTrue(npc.knowsSpell(ElementMagic.fieldId(element)) == (definition != RpgNpcDefinition.BANDIT),
                    definition + ": only the bandit lacks the field");
            for (Element other : Element.values()) {
                h.assertTrue(other == element || !npc.knowsSpell(ElementMagic.boltId(other)), definition + " must know one element only");
            }
        }
        h.succeed();
    }

    /** L'element vient de la fiche, varie d'un individu a l'autre, et survit a la sauvegarde avec la tenue et le groupe. */
    @GameTest(template = "platform", batch = "element_data", timeoutTicks = 20)
    public static void elementIsDrawnOnceAndSaved(GameTestHelper h) {
        for (RpgNpcDefinition definition : RpgNpcDefinition.values()) {
            if (!definition.nameless() || definition.elements().isEmpty()) continue;
            var drawn = java.util.EnumSet.noneOf(Element.class);
            for (int i = 0; i < 60; i++) drawn.add(create(h, definition).element());
            h.assertTrue(drawn.equals(java.util.EnumSet.copyOf(definition.elements())), definition + " drew " + drawn);
        }
        for (Element element : Element.values()) {
            for (int outfit = 0; outfit < RpgNpcEntity.OUTFITS; outfit++) {
                CompoundTag edited = new CompoundTag();
                create(h, RpgNpcDefinition.CLOVER_KNIGHT).saveWithoutId(edited);
                UUID squad = UUID.randomUUID();
                edited.putString("BlackCloverElement", element.id());
                edited.putByte("BlackCloverOutfit", (byte) outfit);
                edited.putUUID("BlackCloverSquad", squad);
                RpgNpcEntity loaded = create(h, RpgNpcDefinition.CLOVER_KNIGHT);
                loaded.load(edited);
                CompoundTag saved = new CompoundTag();
                loaded.saveWithoutId(saved);
                h.assertTrue(loaded.element() == element && loaded.outfit() == outfit && squad.equals(loaded.squad()),
                        "Loaded " + loaded.element() + " / " + loaded.outfit());
                h.assertTrue(saved.getString("BlackCloverElement").equals(element.id()) && saved.getByte("BlackCloverOutfit") == outfit
                        && saved.getUUID("BlackCloverSquad").equals(squad), "Saved again: " + saved);
            }
        }
        // Un PNJ d'avant ce lot n'a ni element ni tenue en memoire : il en tire un de sa fiche.
        CompoundTag old = new CompoundTag();
        create(h, RpgNpcDefinition.GUARD).saveWithoutId(old);
        for (String key : List.of("BlackCloverElement", "BlackCloverOutfit", "BlackCloverSquad")) old.remove(key);
        RpgNpcEntity guard = create(h, RpgNpcDefinition.GUARD);
        guard.load(old);
        h.assertTrue(RpgNpcDefinition.GUARD.elements().contains(guard.element()) && guard.squad() == null, "Old guard: " + guard.element());
        h.succeed();
    }

    // ---------------------------------------------------------------- histoire

    /** Les humains de l'Oeil ne sont pas des elfes : le demon vaincu, seuls les elfes font la paix. */
    @GameTest(template = "platform", batch = "element_data", timeoutTicks = 20)
    public static void humansOfTheEyeAreNotElves(GameTestHelper h) {
        for (RpgNpcDefinition human : List.of(RpgNpcDefinition.ICE_DISCIPLE, RpgNpcDefinition.HOODED_MAGE)) {
            h.assertTrue(StoryLine.elvenCause(human) && !StoryLine.elf(human), human + " serves the elves without being one");
            for (boolean slain : new boolean[]{false, true}) {
                h.assertTrue(StoryLine.elvenRelation(human, StoryCamp.KNIGHTS, RpgRace.HUMAN, slain) == RpgKingdom.Relation.HOSTILE,
                        human + " stays hostile to knights, demon slain: " + slain);
                h.assertTrue(StoryLine.elvenRelation(human, StoryCamp.KNIGHTS, RpgRace.ELF, slain) == RpgKingdom.Relation.NEUTRAL,
                        human + " never attacks an elf");
                h.assertTrue(StoryLine.elvenRelation(human, StoryCamp.ABYSS, RpgRace.DEVIL, slain) == RpgKingdom.Relation.HOSTILE,
                        human + " fights the devil's host");
            }
            h.assertTrue(RpgDiplomacy.between(human, RpgNpcDefinition.CLOVER_KNIGHT) == RpgKingdom.Relation.HOSTILE
                    && RpgDiplomacy.between(human, RpgNpcDefinition.PATRY) == RpgKingdom.Relation.ALLIED, human + " fights Clover beside Patry");
            h.assertTrue(human.spawn().minimumLevel().get() > 1, human + " must not meet a beginner");
        }
        h.assertTrue(StoryLine.elf(RpgNpcDefinition.PATRY)
                && StoryLine.elvenRelation(RpgNpcDefinition.PATRY, StoryCamp.KNIGHTS, RpgRace.HUMAN, true) == RpgKingdom.Relation.ALLIED
                && StoryLine.elvenRelation(RpgNpcDefinition.PATRY, StoryCamp.KNIGHTS, RpgRace.HUMAN, false) == RpgKingdom.Relation.HOSTILE,
                "Patry makes peace once the demon is slain");
        ServerPlayer knight = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "eye_test"));
        ManaData data = ManaCapability.get(knight).orElseThrow();
        RpgIdentity.create(knight, data, RpgCharacters.JULIUS.id(), RpgRace.HUMAN, RpgKingdom.CLOVER, CombatStyle.FISTS);
        h.assertTrue(StoryLine.relation(data.rpg(), RpgNpcDefinition.HOODED_MAGE) == RpgKingdom.Relation.HOSTILE,
                "A Clover knight is their enemy from the start");
        h.succeed();
    }

    // ---------------------------------------------------------------- groupes

    /** Deux a quatre mages d'une meme faction, menes par le plus grade ; le groupe et son chef se retrouvent. */
    @GameTest(template = "platform", batch = "element_squads", timeoutTicks = 200)
    public static void squadsAreLedByTheHighestRank(GameTestHelper h) {
        RandomSource random = RandomSource.create(7);
        for (int i = 0; i < 200; i++) {
            int size = RpgNpcSpawns.squadSize(random, 20);
            h.assertTrue(size >= 2 && size <= 4, "Squad of " + size);
            for (int level = 1; level < RpgNpcSpawns.NOVICE_LEVEL; level++) {
                int small = RpgNpcSpawns.squadSize(random, level);
                h.assertTrue(small == (level < RpgNpcSpawns.BEGINNER_LEVEL ? 1 : 2), "Near a level " + level + " player: " + small);
            }
        }
        clearArena(h);
        // Un joueur d'un test voisin peut interdire une apparition : on reessaie jusqu'a reussir.
        h.succeedWhen(() -> {
            var active = new EnumMap<RpgNpcDefinition, Integer>(RpgNpcDefinition.class);
            List<RpgNpcEntity> squad = RpgNpcSpawns.spawnSquad(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 4)),
                    RpgNpcDefinition.CLOVER_SENIOR, 4, 20, active);
            try {
                h.assertTrue(squad.size() == 4, "Squad size " + squad.size());
                RpgNpcEntity chief = squad.get(0);
                for (RpgNpcEntity member : squad) {
                    h.assertTrue(member.squad() != null && member.squad().equals(chief.squad()) && member.squadLeader() == chief,
                            member.definition() + " must follow the senior");
                    h.assertTrue(member.definition().faction().equals("clover_magic_knights") && member.definition().nameless(),
                            "No stranger and no captain Yami in a squad: " + member.definition());
                    h.assertTrue(member == chief || member.definition().rank().power() < chief.definition().rank().power(),
                            "The chief outranks his squad");
                }
                h.assertTrue(active.values().stream().mapToInt(Integer::intValue).sum() == 4, "Every member counts against the caps");
                // Chef tombe : le suivant en grade prend sa place.
                chief.discard();
                double best = squad.stream().skip(1).mapToDouble(npc -> npc.definition().rank().power()).max().orElseThrow();
                h.assertTrue(squad.get(1).squadLeader().definition().rank().power() == best
                        && squad.get(1).squadLeader() == squad.get(2).squadLeader(), "The next in rank takes over");
            } finally {
                squad.forEach(RpgNpcEntity::discard);
            }
        });
    }

    /** Un debutant ne recoit ni gradee ni mage de l'Oeil dans un groupe, et les plafonds tiennent. */
    @GameTest(template = "platform", batch = "element_squads", timeoutTicks = 200)
    public static void squadsRespectLevelsAndCaps(GameTestHelper h) {
        clearArena(h);
        h.succeedWhen(() -> {
            List<RpgNpcEntity> squad = RpgNpcSpawns.spawnSquad(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 4)),
                    RpgNpcDefinition.BANDIT, 4, 1, new EnumMap<>(RpgNpcDefinition.class));
            squad.forEach(RpgNpcEntity::discard);
            h.assertTrue(squad.size() == 4 && squad.stream().allMatch(npc -> npc.definition() == RpgNpcDefinition.BANDIT), "Four bandits: " + squad.size());
            var full = new EnumMap<RpgNpcDefinition, Integer>(RpgNpcDefinition.class);
            full.put(RpgNpcDefinition.BANDIT, RpgNpcDefinition.BANDIT.spawn().cap().get() - 1);
            List<RpgNpcEntity> none = RpgNpcSpawns.spawnSquad(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 4)),
                    RpgNpcDefinition.BANDIT, 3, 1, full);
            none.forEach(RpgNpcEntity::discard);
            h.assertTrue(none.isEmpty() && full.get(RpgNpcDefinition.BANDIT) == RpgNpcDefinition.BANDIT.spawn().cap().get() - 1,
                    "A lone survivor of the cap is not a squad");
        });
    }

    /** Pres d'un debutant, un bandit apparait seul, et un deuxieme ne vient pas se poser a cote de lui. */
    @GameTest(template = "platform", batch = "element_squads", timeoutTicks = 200)
    public static void aBeginnerMeetsOneBanditAtATime(GameTestHelper h) {
        clearArena(h);
        h.succeedWhen(() -> {
            BlockPos site = h.absolutePos(new BlockPos(4, 2, 4));
            var active = new EnumMap<RpgNpcDefinition, Integer>(RpgNpcDefinition.class);
            List<RpgNpcEntity> alone = RpgNpcSpawns.spawnSquad(h.getLevel(), site, RpgNpcDefinition.BANDIT,
                    RpgNpcSpawns.squadSize(h.getLevel().random, 1), 1, active);
            try {
                h.assertTrue(alone.size() == 1 && active.get(RpgNpcDefinition.BANDIT) == 1, "One bandit, not " + alone.size());
                h.assertTrue(alone.get(0).squadLeader() == alone.get(0), "He leads himself");
                h.assertTrue(RpgNpcSpawns.accompanied(h.getLevel(), site.offset(12, 0, 0), RpgNpcDefinition.BANDIT),
                        "A second lone bandit must look for another place");
            } finally {
                alone.forEach(RpgNpcEntity::discard);
            }
        });
    }

    /** Deux groupes ennemis se battent sans joueur : les deux camps blessent, et chacun lance sa magie. */
    @GameTest(template = "platform", batch = "element_war", timeoutTicks = 600)
    public static void factionsFightWithoutAPlayer(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        List<RpgNpcEntity> knights = squad(h, ModEntities.CLOVER_KNIGHT.get(), new BlockPos(2, 2, 2), new BlockPos(6, 2, 2));
        List<RpgNpcEntity> scouts = squad(h, ModEntities.SCOUT.get(), new BlockPos(2, 2, 6), new BlockPos(6, 2, 6));
        int[] bolts = new int[2];
        var seen = new java.util.HashSet<Integer>();
        h.onEachTick(() -> {
            for (ElementBoltEntity bolt : h.getLevel().getEntitiesOfClass(ElementBoltEntity.class,
                    new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(4, 3, 4))).inflate(6))) {
                if (bolt.getOwner() instanceof RpgNpcEntity npc && seen.add(bolt.getId())) bolts[knights.contains(npc) ? 0 : 1]++;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(bolts[0] > 0 && bolts[1] > 0, "Both sides must cast: " + bolts[0] + " / " + bolts[1]);
            h.assertTrue(wounded(knights) && wounded(scouts), "Both sides must bleed");
            knights.forEach(RpgNpcEntity::discard);
            scouts.forEach(RpgNpcEntity::discard);
        });
    }

    // ---------------------------------------------------------------- un debutant

    /** Le serveur de tests est en facile, ou les coups d'un mob perdent pres de la moitie de leur force. */
    @BeforeBatch(batch = "element_beginner")
    public static void normalDifficulty(ServerLevel level) { level.getServer().setDifficulty(Difficulty.NORMAL, true); }

    @AfterBatch(batch = "element_beginner")
    public static void easyDifficulty(ServerLevel level) { level.getServer().setDifficulty(Difficulty.EASY, true); }

    @GameTest(template = "platform", batch = "element_beginner", timeoutTicks = 1600)
    public static void beginnerBeatsOneBandit(GameTestHelper h) { brawl(h, 1, true); }

    @GameTest(template = "platform", batch = "element_beginner", timeoutTicks = 1600)
    public static void beginnerLosesToThreeBandits(GameTestHelper h) { brawl(h, 3, false); }

    /**
     * Un joueur niveau 1 aux poings, sans armure, sans sort, sans esquive et sans regeneration : il marche vers le
     * bandit le plus proche et frappe. Les bandits ont leur IA, leur endurance et leur magie du jeu. Deux manches
     * gagnantes : un duel garde sa part de hasard.
     */
    private static void brawl(GameTestHelper h, int count, boolean shouldWin) {
        CombatTempoTests.encloseArena(h);
        Brawl[] round = {new Brawl(h, count)};
        int[] score = new int[2];
        h.onEachTick(() -> {
            if (score[0] > 1 || score[1] > 1) return;
            Boolean won = round[0].tick();
            if (won == null) return;
            score[won ? 0 : 1]++;
            if (score[0] < 2 && score[1] < 2) round[0] = new Brawl(h, count);
        });
        h.succeedWhen(() -> {
            h.assertTrue(score[0] > 1 || score[1] > 1, "Still fighting: " + score[0] + " won, " + score[1] + " lost");
            h.assertTrue(score[0] > 1 == shouldWin, "A beginner must " + (shouldWin ? "beat one bandit" : "lose to three bandits")
                    + ": " + score[0] + " won, " + score[1] + " lost");
        });
    }

    /** Une manche. */
    private static final class Brawl {
        private final GameTestHelper h;
        private final Rookie rookie;
        private final List<RpgNpcEntity> bandits = new ArrayList<>();
        private final long start;

        Brawl(GameTestHelper h, int count) {
            this.h = h;
            start = h.getTick();
            rookie = new Rookie(h.getLevel());
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 1.5));
            rookie.moveTo(at.x, at.y, at.z, 0, 0);
            ManaData data = ManaCapability.get(rookie).orElseThrow();
            h.assertTrue(RpgIdentity.create(rookie, data, RpgCharacters.JULIUS.id(), RpgRace.HUMAN, RpgKingdom.CLOVER, CombatStyle.FISTS), "Create");
            RpgProgression.refresh(rookie, data);
            rookie.setHealth(rookie.getMaxHealth());
            rookie.getInventory().selected = 8; // Mains nues : la creation a pose le grimoire dans la premiere case.
            h.getLevel().addFreshEntity(rookie);
            UUID gang = UUID.randomUUID();
            for (int i = 0; i < count; i++) {
                RpgNpcEntity bandit = ready(h, h.spawn(ModEntities.BANDIT.get(), new BlockPos(2 + i * 2 + (count == 1 ? 2 : 0), 2, 7)));
                NpcEndurance.enableForTest(bandit);
                bandit.setHealth(bandit.getMaxHealth());
                bandit.joinSquad(gang);
                bandits.add(bandit);
            }
        }

        /** Vrai si le joueur gagne, faux s'il tombe, null tant que le combat dure. */
        Boolean tick() {
            rookie.fight(bandits);
            boolean won = bandits.stream().noneMatch(RpgNpcEntity::isAlive);
            if (!won && rookie.isAlive()) return null;
            BlackClover.LOGGER.info("Beginner against {} bandit(s): {} after {} ticks, player {}/{}, bandits {}", bandits.size(),
                    won ? "won" : "lost", h.getTick() - start, rookie.getHealth(), rookie.getMaxHealth(),
                    bandits.stream().map(RpgNpcEntity::getHealth).toList());
            bandits.forEach(RpgNpcEntity::discard);
            rookie.discard();
            return won;
        }
    }

    /** Joueur vulnerable pilote par le test : le FakePlayer de Forge n'encaisse rien et ne bouge pas. */
    private static final class Rookie extends FakePlayer {
        private int clicks;

        Rookie(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "Rookie"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }
        @Override public void tick() {}

        void fight(List<RpgNpcEntity> foes) {
            if (!isAlive()) return;
            baseTick();
            if (invulnerableTime > 0) invulnerableTime--;
            RpgNpcEntity foe = foes.stream().filter(RpgNpcEntity::isAlive).min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            Vec3 drift = getDeltaMovement(), step = Vec3.ZERO;
            if (foe != null && !CombatEngine.isStunned(this)) {
                lookAt(EntityAnchorArgument.Anchor.EYES, foe.getBoundingBox().getCenter());
                Vec3 way = foe.position().subtract(position()).multiply(1, 0, 1);
                // Vitesse de course d'un joueur : 2,8 fois son attribut, entraves comprises.
                if (way.length() > 2) step = way.normalize().scale(getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.8);
                if (way.length() < 3.2 && clicks++ % 5 == 0) CombatEngine.press(this);
            }
            move(MoverType.SELF, drift.add(step));
            setDeltaMovement(drift.x * .6, onGround() ? -.08 : (drift.y - .08) * .98, drift.z * .6);
            CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, this));
        }
    }

    // ---------------------------------------------------------------- aides

    private static RpgNpcEntity create(GameTestHelper h, RpgNpcDefinition definition) {
        return (RpgNpcEntity) ForgeRegistries.ENTITY_TYPES.getValue(definition.character()).create(h.getLevel());
    }

    /** Retire les murs et le toit laisses par une arene d'un lot precedent. */
    private static void clearArena(GameTestHelper h) {
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) for (int y = 2; y <= 9; y++) {
            h.setBlock(new BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR);
        }
    }

    private static RpgNpcEntity ready(GameTestHelper h, RpgNpcEntity npc) {
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        return npc;
    }

    private static RpgNpcEntity still(GameTestHelper h, EntityType<RpgNpcEntity> type, int x, int z) {
        return ready(h, h.spawnWithNoFreeWill(type, new BlockPos(x, 2, z)));
    }

    private static List<RpgNpcEntity> squad(GameTestHelper h, EntityType<RpgNpcEntity> type, BlockPos... at) {
        UUID id = UUID.randomUUID();
        List<RpgNpcEntity> squad = new ArrayList<>();
        for (BlockPos pos : at) {
            RpgNpcEntity npc = ready(h, h.spawn(type, pos));
            npc.joinSquad(id);
            squad.add(npc);
        }
        return squad;
    }

    private static boolean wounded(List<RpgNpcEntity> squad) {
        return squad.stream().anyMatch(npc -> npc.getHealth() < npc.getMaxHealth());
    }

    private static void reset(RpgNpcEntity target, Vec3 mark) {
        target.removeAllEffects();
        target.clearFire();
        target.setTicksFrozen(0);
        target.invulnerableTime = 0;
        target.setDeltaMovement(Vec3.ZERO);
        target.setPos(mark);
        target.setHealth(target.getMaxHealth());
    }

    /** Marque propre a chaque element : feu, entrave, ou poussee. */
    private static boolean marked(Element element, RpgNpcEntity target, Vec3 mark) {
        return switch (element) {
            case FIRE -> target.isOnFire();
            case EARTH, ICE, LIGHTNING -> target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
            case WATER, WIND -> target.position().distanceTo(mark) > .15;
        };
    }

    private static void finish(GameTestHelper h, RpgNpcEntity... npcs) {
        for (RpgNpcEntity npc : npcs) npc.discard();
        h.succeed();
    }
}
