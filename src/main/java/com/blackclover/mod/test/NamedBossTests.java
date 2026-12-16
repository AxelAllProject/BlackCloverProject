package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.named.ChainSpells;
import com.blackclover.mod.magic.named.CrystalSpells;
import com.blackclover.mod.magic.named.IceSpells;
import com.blackclover.mod.magic.named.ManaSealEffect;
import com.blackclover.mod.magic.named.SmokeSpells;
import com.blackclover.mod.magic.named.NamedMagic;
import com.blackclover.mod.magic.named.NamedSpell;
import com.blackclover.mod.registry.ModEffects;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgIdentity;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgNpcSpawns;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRace;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.StoryChapter;
import com.blackclover.mod.rpg.StoryLine;
import com.blackclover.mod.rpg.StoryQuest;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Premiers boss de l'histoire : sorts, exploits, apparition, vieilles sauvegardes et duels (docs/gameplay/PREMIERS_BOSS.md). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class NamedBossTests {
    private NamedBossTests() {}

    /** Les PNJ de ce lot et l'exploit qui les demande. */
    private static final Map<RpgNpcDefinition, StoryQuest> BOSSES = Map.of(
            RpgNpcDefinition.REVCHI, StoryQuest.EXAM_REVCHI,
            RpgNpcDefinition.HEATH, StoryQuest.MISSION_HEATH,
            RpgNpcDefinition.LOTUS, StoryQuest.DUNGEON_LOTUS,
            RpgNpcDefinition.MARS, StoryQuest.DUNGEON_MARS);

    // ---------------------------------------------------------------- donnees

    /** Trois ou quatre sorts simples, un grimoire classique, et une magie que personne ne peut choisir. */
    @GameTest(template = "platform", batch = "boss_data", timeoutTicks = 20)
    public static void bossesStaySimpleAndUnplayable(GameTestHelper h) {
        for (RpgNpcDefinition boss : BOSSES.keySet()) assertSimple(h, boss);
        h.succeed();
    }

    /** Regle commune des PNJ nommes non jouables, reprise par les lots suivants. */
    static void assertSimple(GameTestHelper h, RpgNpcDefinition boss) {
        RpgNpcEntity npc = create(h, boss);
        MagicAttribute magic = npc.magic();
        h.assertTrue(npc instanceof NamedMageEntity && magic instanceof NamedMagic && !magic.offeredToPlayers(), boss + " has an NPC-only magic");
        h.assertTrue(magic.spells().size() >= 3 && magic.spells().size() <= 4 && magic.leaves() == 3
                && magic.grimoireModel().equals(NamedMagic.GRIMOIRE), boss + " keeps a classic grimoire and a few spells");
        for (Spell spell : magic.spells()) {
            h.assertTrue(!spell.isUltimate() && npc.knowsSpell(spell.id()) && spell instanceof NamedSpell, boss + " / " + spell.id());
        }
        h.assertTrue(RpgCharacters.all().stream().noneMatch(entry -> entry.magic() == magic), boss + " must not be playable");
        h.assertTrue(boss.spawn().unique().get() && !boss.nameless() && npc.element() == null, boss + " is one person");
        npc.discard();
    }

    // ---------------------------------------------------------------- Revchi

    /** Le crochet ramene la cible devant Revchi ; un mur l'arrete. */
    @GameTest(template = "platform", batch = "boss_revchi", timeoutTicks = 120)
    public static void hookedChainPullsItsTarget(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity revchi = boss(h, ModEntities.REVCHI.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_KNIGHT.get(), 4, 7);
        double far = target.distanceTo(revchi);
        h.runAtTickTime(2, () -> cast(h, revchi, target, ChainSpells.GRAB));
        h.runAtTickTime(10, () -> h.assertTrue(target.getHealth() == target.getMaxHealth() && revchi.isCommittedToSpell(), "The chain is still in his hand"));
        h.runAtTickTime(45, () -> {
            h.assertTrue(hurt(target) > 1 && hurt(target) < 8, "The hook hurts a little: " + hurt(target));
            h.assertTrue(target.distanceTo(revchi) < far - 2 && target.distanceTo(revchi) > .8, "Pulled to " + target.distanceTo(revchi));
            target.setHealth(target.getMaxHealth());
            target.setPos(h.absoluteVec(new Vec3(4.5, 2, 7.5)));
            h.assertTrue(com.blackclover.mod.entity.NamedBoltEntity.launch(revchi, target, com.blackclover.mod.entity.NamedBoltEntity.Kind.CHAIN, 4), "Thrown");
            for (int x = 2; x <= 6; x++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, 5), net.minecraft.world.level.block.Blocks.STONE);
        });
        h.runAtTickTime(85, () -> {
            h.assertTrue(hurt(target) == 0, "A wall stops the chain");
            finish(h, revchi, target);
        });
    }

    /** Le balayage touche autour de lui, pas dans son dos, et passe sous qui saute. */
    @GameTest(template = "platform", batch = "boss_revchi", timeoutTicks = 60)
    public static void sweepingChainPassesUnderAJump(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity revchi = boss(h, ModEntities.REVCHI.get(), 4, 4);
        RpgNpcEntity front = foe(h, ModEntities.CLOVER_KNIGHT.get(), 4, 7);
        RpgNpcEntity jumper = foe(h, ModEntities.CLOVER_KNIGHT.get(), 6, 6);
        RpgNpcEntity behind = foe(h, ModEntities.CLOVER_KNIGHT.get(), 4, 1);
        h.runAtTickTime(2, () -> {
            revchi.setYRot(0);
            cast(h, revchi, front, ChainSpells.SWEEP);
            jumper.setNoGravity(true);
            jumper.setDeltaMovement(Vec3.ZERO);
            jumper.setPos(jumper.position().add(0, 1.1, 0));
        });
        h.runAtTickTime(10, () -> h.assertTrue(hurt(front) == 0, "The sweep must warn first"));
        h.runAtTickTime(20, () -> {
            h.assertTrue(hurt(front) > 1, "The sweep reaches what stands in front");
            h.assertTrue(hurt(jumper) == 0, "The sweep passes under a jump: " + hurt(jumper) + " at " + (jumper.getY() - revchi.getY()));
            h.assertTrue(hurt(behind) == 0, "His back is open");
            finish(h, revchi, front, jumper, behind);
        });
    }

    /** Les chaines du sol retiennent et scellent la magie un instant ; en sortir suffit, et le sceau tombe. */
    @GameTest(template = "platform", batch = "boss_revchi", timeoutTicks = 130)
    public static void groundChainsHoldAndSealBriefly(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity revchi = boss(h, ModEntities.REVCHI.get(), 1, 4);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_KNIGHT.get(), 6, 4);
        int delay = NamedFieldEntity.Kind.CHAIN_SNARE.delay();
        h.runAtTickTime(2, () -> cast(h, revchi, target, ChainSpells.SNARE));
        h.runAtTickTime(delay, () -> h.assertTrue(hurt(target) == 0 && !ManaSealEffect.sealed(target), "Nothing before the chains rise"));
        h.runAtTickTime(delay + 4, () -> {
            h.assertTrue(hurt(target) > .5 && ManaSealEffect.sealed(target) && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Held and sealed");
            String bolt = com.blackclover.mod.magic.element.ElementMagic.boltId(target.element());
            h.assertTrue(!SpellCaster.castNpc(target, revchi, bolt), "No spell while sealed");
        });
        h.runAtTickTime(delay + ChainSpells.SEAL_TICKS + 6, () -> {
            h.assertTrue(!ManaSealEffect.sealed(target) && !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The seal is short");
            target.setHealth(target.getMaxHealth());
            NamedFieldEntity.under(revchi, target, NamedFieldEntity.Kind.CHAIN_SNARE, 3);
            target.setPos(target.position().add(0, 0, 3));
        });
        h.runAtTickTime(delay * 2 + ChainSpells.SEAL_TICKS + 12, () -> {
            h.assertTrue(hurt(target) == 0 && !ManaSealEffect.sealed(target), "Stepping out avoids the chains");
            finish(h, revchi, target);
        });
    }

    /** Un joueur scelle ne lance rien et garde son mana ; ses coups partent toujours. */
    @GameTest(template = "platform", batch = "boss_revchi", timeoutTicks = 20)
    public static void aSealedPlayerCannotCast(GameTestHelper h) {
        ServerPlayer player = player(h, 5);
        ManaData data = data(player);
        player.getInventory().selected = 8; // Mains nues : la creation a pose le grimoire dans la premiere case.
        data.setMana(data.maxMana());
        float mana = data.mana();
        player.addEffect(new MobEffectInstance(ModEffects.MANA_SEAL.get(), 40));
        SpellCaster.onCastPressed(player);
        h.assertTrue(data.mana() == mana && !data.isCharging() && !data.isHolding(), "A sealed player casts nothing");
        com.blackclover.mod.combat.CombatEngine.press(player);
        h.assertTrue(com.blackclover.mod.combat.CombatEngine.hasActiveStrike(player), "His fists still work");
        h.succeed();
    }

    // ---------------------------------------------------------------- Heath Grice

    /** Trois crocs, l'un apres l'autre, chacun peu dangereux ; la cible reste engourdie. */
    @GameTest(template = "platform", batch = "boss_heath", timeoutTicks = 80)
    public static void iceFangsLeaveOneByOne(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity heath = boss(h, ModEntities.HEATH.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        int[] hits = {0, 0};
        float[] last = {target.getMaxHealth()};
        h.runAtTickTime(2, () -> cast(h, heath, target, IceSpells.FANG));
        h.runAtTickTime(12, () -> h.assertTrue(hurt(target) == 0, "The fangs hang above him first"));
        for (int t = 3; t < 60; t++) h.runAtTickTime(t, () -> {
            if (target.getHealth() < last[0]) hits[0]++;
            last[0] = target.getHealth();
            target.invulnerableTime = 0;
            if (target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) hits[1]++;
        });
        h.runAtTickTime(60, () -> {
            h.assertTrue(hits[0] == IceSpells.FANGS && hits[1] > 10, "Three separate hits that numb: " + hits[0] + " / " + hits[1]);
            h.assertTrue(hurt(target) < 14, "Modest damage: " + hurt(target));
            finish(h, heath, target);
        });
    }

    /** Le rempart arrete l'essentiel des coups de face, pas ceux qui le contournent, et cede quand on insiste. */
    @GameTest(template = "platform", batch = "boss_heath", timeoutTicks = 140)
    public static void iceRampartCoversOneSideAndBreaks(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity heath = boss(h, ModEntities.HEATH.get(), 4, 4);
        RpgNpcEntity front = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7), behind = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 1);
        h.runAtTickTime(2, () -> {
            heath.setYRot(0);
            cast(h, heath, front, IceSpells.SHIELD);
        });
        h.runAtTickTime(8, () -> {
            float facing = blow(heath, front, 8), back = blow(heath, behind, 8);
            h.assertTrue(heath.ward() == NamedMageEntity.Ward.ICE && facing < back * .4, "Front " + facing + ", back " + back);
            for (int i = 0; i < 3; i++) blow(heath, front, 8);
            h.assertTrue(heath.ward() == NamedMageEntity.Ward.NONE, "Repeated blows break the ice");
        });
        h.runAtTickTime(12, () -> {
            h.assertTrue(h.getLevel().getEntitiesOfClass(NamedFieldEntity.class, heath.getBoundingBox().inflate(3)).isEmpty(), "The rampart falls with it");
            h.assertTrue(heath.raiseWard(NamedMageEntity.Ward.ICE, 20), "It can be raised again");
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(heath.ward() == NamedMageEntity.Ward.NONE, "It melts by itself");
            finish(h, heath, front, behind);
        });
    }

    static float blow(RpgNpcEntity target, RpgNpcEntity from, float amount) {
        target.invulnerableTime = 0;
        float before = target.getHealth();
        target.hurt(target.damageSources().mobAttack(from), amount);
        return before - target.getHealth();
    }

    /** La grande zone prend son temps : qui sort a temps n'a rien, qui reste est pris dans la glace, sans perdre sa magie. */
    @GameTest(template = "platform", batch = "boss_heath", timeoutTicks = 80)
    public static void iceBurialWarnsForLong(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity heath = boss(h, ModEntities.HEATH.get(), 1, 1);
        RpgNpcEntity slow = foe(h, ModEntities.CLOVER_SENIOR.get(), 6, 6), quick = foe(h, ModEntities.CLOVER_SENIOR.get(), 5, 6);
        int delay = NamedFieldEntity.Kind.ICE_BURIAL.delay();
        h.assertTrue(delay >= 24, "More than a second of warning");
        h.runAtTickTime(2, () -> cast(h, heath, slow, IceSpells.BURIAL));
        h.runAtTickTime(delay - 4, () -> {
            h.assertTrue(hurt(slow) == 0, "Nothing yet");
            quick.setPos(h.absoluteVec(new Vec3(1.5, 2, 6.5)));
        });
        h.runAtTickTime(delay + 5, () -> {
            h.assertTrue(hurt(slow) > 2 && hurt(slow) < 14 && slow.getEffect(MobEffects.MOVEMENT_SLOWDOWN) != null, "Buried: " + hurt(slow));
            h.assertTrue(hurt(quick) == 0 && !ManaSealEffect.sealed(slow), "The quick one is safe and the ice seals no mana");
            finish(h, heath, slow, quick);
        });
    }

    // ---------------------------------------------------------------- Lotus Whomalt

    /** Les volutes suivent une cible qui se deplace lentement, l'entravent et affaiblissent ses coups un instant. */
    @GameTest(template = "platform", batch = "boss_lotus", timeoutTicks = 130)
    public static void smokeFollowsAndHampers(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity lotus = boss(h, ModEntities.LOTUS.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 3, 7);
        h.runAtTickTime(2, () -> cast(h, lotus, target, SmokeSpells.BIND));
        // Un pas de cote apres le depart : une trajectoire droite passerait a cote.
        h.runAtTickTime(14, () -> target.setPos(h.absoluteVec(new Vec3(5.2, 2, 7.5))));
        h.runAtTickTime(40, () -> {
            h.assertTrue(hurt(target) > .5 && hurt(target) < 10, "The smoke caught up: " + hurt(target));
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.hasEffect(MobEffects.WEAKNESS), "Hampered");
        });
        h.runAtTickTime(40 + SmokeSpells.BIND_TICKS, () -> {
            h.assertTrue(!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !target.hasEffect(MobEffects.WEAKNESS), "Not for long");
            finish(h, lotus, target);
        });
    }

    /** Le nuage s'amasse d'abord, frappe une seule fois, cache la vue a qui reste, et la rend a qui sort. */
    @GameTest(template = "platform", batch = "boss_lotus", timeoutTicks = 140)
    public static void smokeCloudHidesTheViewOnlyInside(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity lotus = boss(h, ModEntities.LOTUS.get(), 1, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 6, 6);
        int delay = NamedFieldEntity.Kind.SMOKE_CLOUD.delay();
        float[] once = {0};
        h.runAtTickTime(2, () -> cast(h, lotus, target, SmokeSpells.CLOUD));
        h.runAtTickTime(delay - 2, () -> h.assertTrue(hurt(target) == 0 && !target.hasEffect(MobEffects.BLINDNESS), "It only gathers: " + hurt(target) + " " + target.getActiveEffects()));
        h.runAtTickTime(delay + 5, () -> {
            once[0] = hurt(target);
            h.assertTrue(once[0] > .5 && once[0] < 10 && target.hasEffect(MobEffects.BLINDNESS), "Caught inside: " + once[0]);
            h.assertTrue(!lotus.hasEffect(MobEffects.BLINDNESS), "His own smoke does not blind him");
        });
        h.runAtTickTime(delay + 45, () -> {
            h.assertTrue(target.hasEffect(MobEffects.BLINDNESS) && hurt(target) <= once[0], "Still hidden, no further damage");
            target.setPos(h.absoluteVec(new Vec3(1.5, 2, 1.5)));
        });
        h.runAtTickTime(delay + 47 + SmokeSpells.HAZE_TICKS, () -> {
            h.assertTrue(!target.hasEffect(MobEffects.BLINDNESS), "Leaving the cloud gives the view back");
            finish(h, lotus, target);
        });
    }

    /** Blesse, il se retire de lui-meme dans la fumee : plus loin, cache un instant, sans traverser les murs. */
    @GameTest(template = "platform", batch = "boss_lotus", timeoutTicks = 100)
    public static void woundedLotusSlipsAwayInSmoke(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity lotus = boss(h, ModEntities.LOTUS.get(), 4, 7);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 8);
        Vec3 before = lotus.position();
        h.assertTrue(lotus.magic().spells().stream().anyMatch(spell -> spell.id().equals(SmokeSpells.RETREAT)
                        && spell.npcUse().role() == com.blackclover.mod.magic.Spell.NpcRole.HEAL),
                "The shared AI only picks this role below half health");
        h.runAtTickTime(2, () -> cast(h, lotus, target, SmokeSpells.RETREAT));
        h.runAtTickTime(6, () -> {
            h.assertTrue(lotus.position().distanceTo(before) >= 4.5 && lotus.distanceTo(target) > 5 && lotus.isInvisible(), "Gone to " + lotus.distanceTo(target));
            h.assertTrue(h.getLevel().noCollision(lotus) && h.relativeVec(lotus.position()).z > 0, "On free ground, inside the arena");
            h.assertTrue(h.getLevel().getEntitiesOfClass(com.blackclover.mod.entity.FloatingGrimoireEntity.class,
                    lotus.getBoundingBox().inflate(8), book -> true).isEmpty(), "No book betrays him");
        });
        h.runAtTickTime(12 + SmokeSpells.HIDDEN_TICKS, () -> {
            h.assertTrue(!lotus.isInvisible(), "He shows himself again soon");
            finish(h, lotus, target);
        });
    }

    /** Deux adversaires du meme chapitre ne viennent pas ensemble. */
    @GameTest(template = "platform", batch = "boss_lotus", timeoutTicks = 20)
    public static void bossesComeOneAfterTheOther(GameTestHelper h) {
        BlockPos site = h.absolutePos(new BlockPos(4, 2, 4));
        NamedMageEntity lotus = boss(h, ModEntities.LOTUS.get(), 4, 4);
        h.assertTrue(com.blackclover.mod.rpg.RpgNpcSpawns.bossNearby(h.getLevel(), site.offset(60, 0, 0)), "One is already there");
        h.assertTrue(!com.blackclover.mod.rpg.RpgNpcSpawns.bossNearby(h.getLevel(), site.offset(0, 0, 100000)), "Far away the place is free");
        finish(h, lotus);
    }

    // ---------------------------------------------------------------- Mars

    /** Les pics suivent une ligne : qui s'ecarte d'un pas n'a rien, meme plus pres. */
    @GameTest(template = "platform", batch = "boss_mars", timeoutTicks = 60)
    public static void crystalSpikesRunInALine(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity mars = boss(h, ModEntities.MARS.get(), 2, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 2, 7), aside = foe(h, ModEntities.CLOVER_SENIOR.get(), 5, 4);
        int delay = NamedFieldEntity.Kind.CRYSTAL_SPIKES.delay();
        h.runAtTickTime(2, () -> cast(h, mars, target, CrystalSpells.SPIKES));
        h.runAtTickTime(delay - 1, () -> h.assertTrue(hurt(target) == 0, "Announced first"));
        h.runAtTickTime(delay + 5, () -> {
            h.assertTrue(hurt(target) > 1 && hurt(target) < 12, "The line reaches six blocks away: " + hurt(target));
            h.assertTrue(hurt(aside) == 0, "One step aside is enough");
            finish(h, mars, target, aside);
        });
    }

    /** La lame geante frappe fort, mais court et droit devant, apres une seconde d'annonce. */
    @GameTest(template = "platform", batch = "boss_mars", timeoutTicks = 60)
    public static void crystalBladeFallsStraightAhead(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity mars = boss(h, ModEntities.MARS.get(), 4, 3);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 6), behind = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 1);
        int delay = NamedFieldEntity.Kind.CRYSTAL_HARPE.delay();
        h.assertTrue(delay >= 20, "A full second of warning");
        h.runAtTickTime(2, () -> cast(h, mars, target, CrystalSpells.HARPE));
        h.runAtTickTime(delay - 1, () -> h.assertTrue(hurt(target) == 0 && mars.isCommittedToSpell(), "Raised, he cannot move"));
        h.runAtTickTime(delay + 5, () -> {
            h.assertTrue(hurt(target) > 4 && hurt(target) < 18, "A heavy blow: " + hurt(target));
            h.assertTrue(hurt(behind) == 0, "His back is safe");
            finish(h, mars, target, behind);
        });
    }

    /** L'armure amortit de tous les cotes, cede sous les coups, et ne dure pas. */
    @GameTest(template = "platform", batch = "boss_mars", timeoutTicks = 240)
    public static void crystalArmorSoftensThenBreaks(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity mars = boss(h, ModEntities.MARS.get(), 4, 4);
        RpgNpcEntity front = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7), behind = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 1);
        h.runAtTickTime(2, () -> {
            float bare = blow(mars, front, 10);
            cast(h, mars, front, CrystalSpells.ARMOR);
            float facing = blow(mars, front, 10), back = blow(mars, behind, 10);
            h.assertTrue(mars.ward() == NamedMageEntity.Ward.CRYSTAL && facing < bare * .7 && Math.abs(facing - back) < .1, bare + " bare, " + facing + " / " + back);
            for (int i = 0; i < 5; i++) blow(mars, front, 10);
            h.assertTrue(mars.ward() == NamedMageEntity.Ward.NONE, "Insisting breaks it");
            h.assertTrue(mars.raiseWard(NamedMageEntity.Ward.CRYSTAL, CrystalSpells.ARMOR_TICKS), "Again");
        });
        h.runAtTickTime(8 + CrystalSpells.ARMOR_TICKS, () -> {
            h.assertTrue(mars.ward() == NamedMageEntity.Ward.NONE, "It falls by itself");
            finish(h, mars, front, behind);
        });
    }

    /** La flamme rend un cinquieme des PV si on le laisse faire ; un seul coup l'interrompt. */
    @GameTest(template = "platform", batch = "boss_mars", timeoutTicks = 160)
    public static void phoenixFlameIsInterruptedByOneBlow(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity mars = boss(h, ModEntities.MARS.get(), 4, 4);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        int delay = NamedFieldEntity.Kind.PHOENIX_FLAME.delay();
        float low = mars.getMaxHealth() * .4f;
        mars.setHealth(low);
        h.runAtTickTime(2, () -> cast(h, mars, target, CrystalSpells.FLAME));
        h.runAtTickTime(delay - 2, () -> h.assertTrue(mars.getHealth() < low + 3, "Nothing before the end"));
        h.runAtTickTime(delay + 6, () -> {
            float gained = (mars.getHealth() - low) / mars.getMaxHealth();
            h.assertTrue(gained > .18 && gained < .26, "Healed: " + gained);
            mars.setHealth(low);
            NamedFieldEntity.around(mars, NamedFieldEntity.Kind.PHOENIX_FLAME, 0);
        });
        h.runAtTickTime(delay + 20, () -> h.assertTrue(blow(mars, target, 4) > 0, "Struck"));
        h.runAtTickTime(delay * 2 + 14, () -> {
            h.assertTrue(mars.getHealth() < low + 3, "Interrupted, nothing gained");
            finish(h, mars, target);
        });
    }

    // ---------------------------------------------------------------- histoire

    /** Le boss ne vient que pour son chapitre, a son niveau, et sa defaite donne l'exploit une seule fois. */
    @GameTest(template = "platform", batch = "boss_story", timeoutTicks = 20)
    public static void eachBossAnswersItsChapter(GameTestHelper h) {
        for (var entry : BOSSES.entrySet()) {
            RpgNpcDefinition boss = entry.getKey();
            StoryQuest quest = entry.getValue();
            ServerPlayer player = player(h, 1);
            ManaData data = data(player);
            h.assertTrue(quest.objective().key().equals(boss.id()) && boss.spawn().chance().get() == 0, boss + " comes for his quest only");
            while (StoryLine.current(data.rpg()) != quest.chapter()) {
                h.assertTrue(!StoryLine.hunted(data.rpg(), boss) && StoryLine.spawnChance(data.rpg(), boss) == 0, boss + " waits for " + quest.chapter());
                h.assertTrue(StoryLine.completeCurrent(player, data), "Reach " + quest.chapter());
            }
            int from = quest.objective().fromLevel();
            h.assertTrue(from > 1 && StoryLine.hunted(data.rpg(), boss) && !StoryLine.named(data.rpg(), from - 1, boss)
                    && StoryLine.named(data.rpg(), from, boss) && StoryLine.spawnChance(data.rpg(), boss) > 0, boss + " comes at level " + from);
            RpgNpcEntity npc = create(h, boss);
            npc.setPos(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
            h.assertTrue(RpgDiplomacy.between(npc, player) == RpgKingdom.Relation.HOSTILE, boss + " is an enemy");
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(npc, player.damageSources().playerAttack(player)));
            npc.discard();
            h.assertTrue(data.rpg().rewarded(quest.rewardId()) && !StoryLine.hunted(data.rpg(), boss)
                    && StoryLine.spawnChance(data.rpg(), boss) == 0, boss + " falls once and does not come back");
        }
        h.succeed();
    }

    /** Un boss laisse dans une region dechargee n'est pas perdu : sa place se libere, et l'ancien s'efface s'il reparait. */
    @GameTest(template = "platform", batch = "boss_story", timeoutTicks = 20)
    public static void aLostBossComesBack(GameTestHelper h) {
        var ledger = new RpgNpcSpawns.Ledger();
        UUID old = UUID.randomUUID();
        long lost = RpgNpcSpawns.Ledger.LOST_AFTER;
        h.assertTrue(ledger.reserve(RpgNpcDefinition.REVCHI, old) && !ledger.available(RpgNpcDefinition.REVCHI, 100), "One Revchi at a time");
        ledger.seen(RpgNpcDefinition.REVCHI, 100);
        h.assertTrue(!ledger.releaseLost(RpgNpcDefinition.REVCHI, 100 + lost - 1), "He is still around");
        var reloaded = RpgNpcSpawns.Ledger.load(ledger.save(new CompoundTag()));
        h.assertTrue(reloaded.releaseLost(RpgNpcDefinition.REVCHI, 100 + lost) && reloaded.available(RpgNpcDefinition.REVCHI, 100 + lost),
                "Nobody saw him for ten minutes: another may come");
        h.assertTrue(reloaded.reserve(RpgNpcDefinition.REVCHI, UUID.randomUUID()) && !reloaded.reserve(RpgNpcDefinition.REVCHI, old),
                "The old one must leave when his region loads again");
        h.succeed();
    }

    /**
     * Sauvegarde d'avant les boss, chapitres termines : rien ne se referme, la Peau de mana reste, et les boss manques
     * se rattrapent. Une sauvegarde en plein chapitre, elle, doit encore son boss.
     */
    @GameTest(template = "platform", batch = "boss_story", timeoutTicks = 20)
    public static void oldSavesKeepTheirChapters(GameTestHelper h) {
        ServerPlayer veteran = player(h, 20);
        ManaData data = data(veteran);
        while (StoryLine.completeCurrent(veteran, data));
        StoryChapter reached = StoryLine.current(data.rpg());
        ManaData loaded = new ManaData();
        loaded.load(before(data.save(), BOSSES.values().stream().map(StoryQuest::rewardId).toList()));
        h.assertTrue(StoryLine.current(loaded.rpg()) == reached && StoryLine.unlocked(loaded.rpg(), StoryUnlock.MANA_SKIN),
                "The veteran stays at " + reached + ", not " + StoryLine.current(loaded.rpg()));
        for (var entry : BOSSES.entrySet()) {
            h.assertTrue(!loaded.rpg().rewarded(entry.getValue().rewardId()) && StoryLine.completed(loaded.rpg(), entry.getValue().chapter())
                    && StoryLine.named(loaded.rpg(), 20, entry.getKey()), entry.getKey() + " can still be fought");
        }
        // Enregistree de nouveau, la regle tient sans avoir a deviner.
        ManaData again = new ManaData();
        again.load(loaded.save());
        h.assertTrue(StoryLine.current(again.rpg()) == reached && again.save().getCompound("Rpg").contains("FinishedChapters"), "Saved for good");

        data.load(loaded.save());
        RpgNpcEntity revchi = h.spawnWithNoFreeWill(ModEntities.REVCHI.get(), new BlockPos(4, 2, 4));
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(revchi, veteran.damageSources().playerAttack(veteran)));
        revchi.discard();
        h.assertTrue(data.rpg().rewarded(StoryQuest.EXAM_REVCHI.rewardId()) && StoryLine.current(data.rpg()) == reached, "The missed boss still pays");

        // En plein premier chapitre : un exploit manque en plus du boss, le chapitre n'est pas termine.
        ServerPlayer rookie = player(h, 4);
        ManaData fresh = new ManaData();
        fresh.load(before(data(rookie).save(), List.of(StoryQuest.EXAM_REVCHI.rewardId())));
        h.assertTrue(StoryLine.current(fresh.rpg()) == StoryChapter.ENTRANCE_EXAM && !StoryLine.completed(fresh.rpg(), StoryChapter.ENTRANCE_EXAM),
                "A chapter under way stays under way");
        h.succeed();
    }

    /** La sauvegarde telle que l'ecrivait le jeu avant ce lot. */
    static CompoundTag before(CompoundTag save, List<String> unknown) {
        CompoundTag rpg = save.getCompound("Rpg");
        h(rpg.contains("FinishedChapters"), "The new tag is written: " + rpg.getAllKeys());
        rpg.remove("FinishedChapters");
        for (String key : rpg.getAllKeys().toArray(String[]::new)) {
            if (!(rpg.get(key) instanceof ListTag list) || list.getElementType() != Tag.TAG_STRING) continue;
            list.removeIf(entry -> unknown.contains(entry.getAsString()));
        }
        return save;
    }

    private static void h(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }

    // ---------------------------------------------------------------- duels mesures

    /** Le serveur de tests est en facile, ou les coups d'un mob perdent pres de la moitie de leur force. */
    @BeforeBatch(batch = "boss_duels")
    public static void normalDifficulty(ServerLevel level) { level.getServer().setDifficulty(Difficulty.NORMAL, true); }

    @AfterBatch(batch = "boss_duels")
    public static void easyDifficulty(ServerLevel level) { level.getServer().setDifficulty(Difficulty.EASY, true); }

    /** Poings nus, sans armure : un joueur de niveau 4 qui regarde les annonces vient a bout de Revchi. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 6000)
    public static void revchiFallsToALevelFourPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.REVCHI.get(), new BossDuel.Challenger(4, RpgRank.APPRENTICE, 0, List.of(), null, true), 7,
                score -> h.assertTrue(score.wins() >= 2, "Level 4 must be able to beat Revchi: " + score));
    }

    /** Un joueur de niveau 1 qui fonce sans regarder perd une fois sur deux, et ne gagne pas indemne. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 6000)
    public static void revchiPunishesABeginner(GameTestHelper h) {
        BossDuel.series(h, ModEntities.REVCHI.get(), new BossDuel.Challenger(1, RpgRank.CIVIL, 0, List.of(), null, false), 7,
                score -> h.assertTrue(score.left() <= .65f, "A careless beginner must fear Revchi: " + score));
    }

    private static final List<Item> LEATHER = List.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS);

    /** Poings nus et cuir, premier chapitre termine : un joueur attentif de niveau 9 bat Heath. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 9000)
    public static void heathFallsToALevelNinePlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.HEATH.get(), new BossDuel.Challenger(9, RpgRank.JUNIOR, 1, LEATHER, null, true), 7,
                score -> h.assertTrue(score.wins() >= 2, "Level 9 must be able to beat Heath: " + score));
    }

    /** Celui qui vient de battre Revchi n'est pas encore pret. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 9000)
    public static void heathIsTooMuchForALevelFourPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.HEATH.get(), new BossDuel.Challenger(4, RpgRank.APPRENTICE, 0, List.of(), null, true), 7,
                score -> h.assertTrue(score.left() <= .65f, "Level 4 must struggle against Heath: " + score));
    }

    static final List<Item> IRON = List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);

    /** Armure et epee de fer, deux chapitres termines : un joueur attentif de niveau 15 bat Lotus. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 9000)
    public static void lotusFallsToALevelFifteenPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.LOTUS.get(), new BossDuel.Challenger(15, RpgRank.INTERMEDIATE, 2, IRON, Items.IRON_SWORD, true), 7,
                score -> h.assertTrue(score.wins() >= 2, "Level 15 must be able to beat Lotus: " + score));
    }

    /** Au niveau de Heath, il est encore trop fort. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 9000)
    public static void lotusIsTooMuchForALevelNinePlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.LOTUS.get(), new BossDuel.Challenger(9, RpgRank.JUNIOR, 1, LEATHER, null, true), 7,
                score -> h.assertTrue(score.left() <= .65f, "Level 9 must struggle against Lotus: " + score));
    }

    /** Meme equipement que pour Lotus ; Mars est le plus dur des deux : une manche sur deux, sans esquive ni sort ni garde. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 9000)
    public static void marsFallsToALevelFifteenPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.MARS.get(), new BossDuel.Challenger(15, RpgRank.INTERMEDIATE, 2, IRON, Items.IRON_SWORD, true), 7,
                score -> h.assertTrue(score.wins() >= 1, "Level 15 must be able to beat Mars: " + score));
    }

    /** Au niveau de Heath, il ne laisse aucune chance. */
    @GameTest(template = "platform", batch = "boss_duels", timeoutTicks = 9000)
    public static void marsIsTooMuchForALevelNinePlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.MARS.get(), new BossDuel.Challenger(9, RpgRank.JUNIOR, 1, LEATHER, null, true), 7,
                score -> h.assertTrue(score.left() <= .65f, "Level 9 must struggle against Mars: " + score));
    }

    // ---------------------------------------------------------------- aides

    static RpgNpcEntity create(GameTestHelper h, RpgNpcDefinition definition) {
        return (RpgNpcEntity) ForgeRegistries.ENTITY_TYPES.getValue(definition.character()).create(h.getLevel());
    }

    static NamedMageEntity boss(GameTestHelper h, EntityType<NamedMageEntity> type, int x, int z) {
        return ready(h, h.spawnWithNoFreeWill(type, new BlockPos(x, 2, z)));
    }

    static <T extends RpgNpcEntity> T ready(GameTestHelper h, T npc) {
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        return npc;
    }

    /** Cible en PNJ : elle a un grade, des points de vie et une faction, et ne bouge pas. */
    static RpgNpcEntity foe(GameTestHelper h, EntityType<RpgNpcEntity> type, int x, int z) {
        return ready(h, h.spawnWithNoFreeWill(type, new BlockPos(x, 2, z)));
    }

    static float hurt(RpgNpcEntity npc) { return npc.getMaxHealth() - npc.getHealth(); }

    static void cast(GameTestHelper h, NamedMageEntity boss, RpgNpcEntity target, String spell) {
        h.assertTrue(SpellCaster.castNpc(boss, target, spell), spell + " must leave");
        h.assertTrue(!SpellCaster.castNpc(boss, target, spell), spell + " must recharge");
    }

    static void finish(GameTestHelper h, RpgNpcEntity... npcs) {
        for (RpgNpcEntity npc : npcs) npc.discard();
        h.succeed();
    }

    static ManaData data(ServerPlayer player) { return ManaCapability.get(player).orElseThrow(); }

    static ServerPlayer player(GameTestHelper h, int level) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "boss_test"));
        h.assertTrue(RpgIdentity.create(player, data(player), RpgCharacters.JULIUS.id(), RpgRace.HUMAN, RpgKingdom.CLOVER, CombatStyle.FISTS), "Create");
        data(player).setLevel(level);
        RpgProgression.refresh(player, data(player));
        return player;
    }
}
