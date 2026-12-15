package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.LightEffectEntity;
import com.blackclover.mod.entity.PatryEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.light.JudgmentTimeline;
import com.blackclover.mod.magic.light.LightAllies;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.magic.light.LightForm;
import com.blackclover.mod.magic.light.LightForms;
import com.blackclover.mod.magic.light.LightSanctuary;
import com.blackclover.mod.network.CharacterClipPacket;
import com.blackclover.mod.network.FormKeyPacket;
import com.blackclover.mod.network.JudgmentPacket;
import com.blackclover.mod.network.LightFxPacket;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.StoryChapter;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Formes de Patry : elfe noir et protecteur d'Elysia, pour le joueur et pour le PNJ (docs/gameplay/PATRY.md). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class PatryFormTests {
    private PatryFormTests() {}

    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level, UUID id) {
            super(level, new GameProfile(id, "PatryTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }
    }

    private static Mage mage(GameTestHelper h, UUID id, StoryUnlock... unlocks) {
        Mage mage = new Mage(h.getLevel(), id);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The mage must be tracked");
        mage.data().setAttribute(MagicAttributes.LIGHT.id());
        mage.data().setLevel(10);
        mage.data().setMana(mage.data().maxMana());
        mage.getInventory().add(GrimoireItem.createBound(MagicAttributes.LIGHT, mage));
        for (StoryUnlock unlock : unlocks) mage.data().rpg().grant(unlock);
        return mage;
    }

    private static int command(Mage mage, String line) {
        return mage.server.getCommands().performPrefixedCommand(mage.createCommandSourceStack().withPermission(2), "blackclover " + line);
    }

    private static boolean near(double value, double expected, double margin) { return Math.abs(value - expected) <= margin; }

    // ------------------------------------------------------------------ joueur : entree, cout, sortie

    /** La touche refuse une forme fermee ; la commande l'ouvre, reset la reprend. */
    @GameTest(template = "platform", batch = "patry_forms", timeoutTicks = 60)
    public static void patryFormsWaitForTheirChapterThenCostMana(GameTestHelper h) {
        Mage mage = mage(h, UUID.randomUUID());
        Forms.toggle(mage, false);
        Forms.toggle(mage, true);
        h.assertTrue(Forms.active(mage) == null && mage.data().mana() == mage.data().maxMana(), "Both forms are locked, for free");
        h.assertTrue(command(mage, "unlock @s patry_dark_elf") == 1, "The command opens the dark elf");
        Forms.toggle(mage, true);
        h.assertTrue(Forms.active(mage) == null, "One unlock does not open the other form");
        Forms.toggle(mage, false);
        float max = mage.data().maxMana();
        h.assertTrue(LightForm.of(mage) == LightForm.DARK && near(mage.data().mana(), max * .8, 1), "The dark elf costs a fifth of the reserve");
        Forms.toggle(mage, false);
        h.assertTrue(Forms.active(mage) == null && mage.data().regenBlocked(h.getLevel().getGameTime() + LightForms.BACKLASH - 5)
                && mage.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Leaving it costs the backlash");
        Forms.toggle(mage, false);
        h.assertTrue(Forms.active(mage) == null && Forms.cooldown(mage, LightForms.DARK_ELF) == LightForms.DARK_ELF.cooldown(), "It recharges");
        h.assertTrue(command(mage, "unlock @s patry_protector") == 1, "The command opens the protector");
        Forms.toggle(mage, true);
        h.assertTrue(LightForm.of(mage) == LightForm.GUARDIAN, "Sneaking takes the second form");
        h.assertTrue(command(mage, "reset @s") == 1, "reset");
        h.runAfterDelay(22, () -> {
            h.assertTrue(Forms.active(mage) == null && !Forms.unlocked(mage, LightForms.DARK_ELF) && !Forms.unlocked(mage, LightForms.PROTECTOR),
                    "reset takes both forms back");
            mage.discard();
            h.succeed();
        });
    }

    /** Accroupi, on passe directement de l'elfe noir au protecteur ; a sec de mana, la forme tombe. */
    @GameTest(template = "platform", batch = "patry_forms", timeoutTicks = 80)
    public static void patryFormsDrainTheReserveUntilItIsEmpty(GameTestHelper h) {
        Mage mage = mage(h, UUID.randomUUID(), StoryUnlock.PATRY_DARK_ELF, StoryUnlock.PATRY_PROTECTOR);
        Forms.toggle(mage, false);
        Forms.toggle(mage, true);
        h.assertTrue(Forms.is(mage, LightForms.PROTECTOR) && Forms.cooldown(mage, LightForms.DARK_ELF) > 0, "The second form replaces the first");
        mage.data().blockRegenUntil(h.getLevel().getGameTime() + 200);
        float before = mage.data().mana(), second = mage.data().maxMana() * .01f;
        h.runAfterDelay(40, () -> {
            h.assertTrue(near(before - mage.data().mana(), second * 2, second * .1), "Two seconds of upkeep: " + (before - mage.data().mana()));
            mage.data().setMana(second * .5f);
        });
        h.runAfterDelay(64, () -> {
            h.assertTrue(Forms.active(mage) == null, "Without mana the form falls");
            mage.discard();
            h.succeed();
        });
    }

    /** Mort, changement de magie et reconnexion rendent le corps de Patry, sans effacer la recharge. */
    @GameTest(template = "platform", batch = "patry_forms", timeoutTicks = 60)
    public static void patryFormsEndWithDeathMagicAndReconnection(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        Mage mage = mage(h, id, StoryUnlock.PATRY_DARK_ELF, StoryUnlock.PATRY_PROTECTOR);
        h.assertTrue(Forms.enter(mage, LightForms.DARK_ELF), "Dark elf");
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(mage, mage.damageSources().generic()));
        h.assertTrue(LightForm.of(mage) == LightForm.BASE && !mage.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Death ends it without backlash");
        h.assertTrue(Forms.enter(mage, LightForms.PROTECTOR), "Protector");
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(mage));
        mage.discard();
        Mage back = mage(h, id, StoryUnlock.PATRY_DARK_ELF, StoryUnlock.PATRY_PROTECTOR);
        h.assertTrue(Forms.active(back) == null && Forms.cooldown(back, LightForms.PROTECTOR) > 0
                && !Forms.enter(back, LightForms.PROTECTOR), "Reconnected in the base body, still recharging");
        back.data().setAttribute(MagicAttributes.TIME.id());
        Forms.toggle(back, false);
        h.assertTrue(Forms.active(back) == null, "Another magic has no such form");
        back.discard();
        h.succeed();
    }

    @GameTest(template = "platform", batch = "patry_forms", timeoutTicks = 20)
    public static void patryFormDataAndPacketsAreConsistent(GameTestHelper h) {
        for (StoryUnlock unlock : List.of(StoryUnlock.PATRY_DARK_ELF, StoryUnlock.PATRY_PROTECTOR)) {
            h.assertTrue(unlock.concerns(MagicAttributes.LIGHT.id()) && !unlock.concerns(MagicAttributes.DARK.id()) && !unlock.concerns(null),
                    unlock + " only concerns light");
            List<StoryChapter> chapters = java.util.Arrays.stream(StoryChapter.values()).filter(c -> c.unlocks().contains(unlock)).toList();
            h.assertTrue(chapters.size() == 2 && chapters.get(0).camp() != chapters.get(1).camp() && chapters.stream().noneMatch(StoryChapter::open),
                    unlock + " waits in one closed chapter of each side: " + chapters);
        }
        for (Form form : List.of(LightForms.DARK_ELF, LightForms.PROTECTOR)) {
            h.assertTrue(Forms.get(form.id()) == form && form.keyed() && form.model() != null && form.grimoire() != null, form.id() + " is registered");
        }
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        for (LightForm look : LightForm.values()) {
            var fx = new LightFxPacket(LightFxPacket.Shape.RAY, new Vec3(1, 2, 3), new Vec3(4, 5, 6), 1.5f, look);
            fx.encode(buffer);
            h.assertTrue(new LightFxPacket(buffer).look() == look, "Light effects carry the form");
            var judgment = new JudgmentPacket(7, new Vec3(1, 2, 3), new Vec3(4, 5, 6), 80, 24, 15, 99, false, look);
            judgment.encode(buffer);
            h.assertTrue(new JudgmentPacket(buffer).look() == look, "The judgment carries the form");
        }
        var clip = new CharacterClipPacket(4, "bright_judgment_whip", 34, 1.42f, true);
        clip.encode(buffer);
        h.assertTrue(new CharacterClipPacket(buffer).equals(clip), "Clip packet round trip");
        new FormKeyPacket(true).encode(buffer);
        h.assertTrue(new FormKeyPacket(buffer).second() && buffer.readableBytes() == 0, "Key packet round trip");
        h.succeed();
    }

    // ------------------------------------------------------------------ variantes

    /** Plateau de pierre sur socle, en hauteur : les rayons et leurs crateres n'atteignent pas les tests voisins. */
    private static GameTestHelper arena(GameTestHelper test, int up) {
        var h = HighGround.at(test, up);
        for (int x = -1; x <= 9; x++) {
            for (int z = -1; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.BEDROCK);
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                // Le monde de test a du relief : a cette altitude, une colline peut remplir l'arene.
                for (int y = 2; y <= 10; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
        return h;
    }

    private static PatryEntity patry(GameTestHelper h, BlockPos at, Form form) {
        h.setBlock(at.below(), Blocks.STONE);
        var patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), at);
        equip(h, patry);
        patry.setHealth(patry.getMaxHealth());
        if (form != null) h.assertTrue(Forms.enter(patry, form), "An NPC needs no unlock");
        return patry;
    }

    private static RpgNpcEntity foe(GameTestHelper h, BlockPos at, PatryEntity caster) {
        h.setBlock(at.below(), Blocks.STONE);
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), at);
        equip(h, julius);
        // Ces tests portent sur les sorts : la cible n'a pas de reserve d'esquive.
        h.onEachTick(() -> CombatEvasion.exhaust(julius));
        CombatEvasion.exhaust(julius);
        if (caster != null) caster.lookAt(EntityAnchorArgument.Anchor.EYES, julius.getBoundingBox().getCenter());
        return julius;
    }

    private static void equip(GameTestHelper h, RpgNpcEntity npc) {
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
    }

    private static void cast(GameTestHelper h, RpgNpcEntity caster, RpgNpcEntity target, String id) {
        h.assertTrue(SpellCaster.castNpc(caster, target, id), "NPC failed to cast " + id + ": distance " + caster.distanceTo(target)
                + ", sight " + caster.hasLineOfSight(target) + " (" + obstacle(h, caster, target) + ")"
                + ", hostile " + caster.mayFight(target) + ", busy " + caster.isCommittedToSpell()
                + ", guard " + com.blackclover.mod.combat.CombatEngine.isGuardHeld(caster) + ", alive " + caster.isAlive() + "/" + target.isAlive()
                + ", frozen " + com.blackclover.mod.magic.time.TimeStop.isFrozen(caster)
                + ", pinned " + com.blackclover.mod.magic.gravity.DevilPresence.pinned(caster));
    }

    private static String obstacle(GameTestHelper h, RpgNpcEntity caster, RpgNpcEntity target) {
        var hit = h.getLevel().clip(new net.minecraft.world.level.ClipContext(caster.getEyePosition(), target.getEyePosition(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, caster));
        return h.getLevel().getBlockState(hit.getBlockPos()).getBlock() + " at " + h.relativePos(hit.getBlockPos());
    }

    private static List<LightEffectEntity> effects(GameTestHelper h, PatryEntity caster, double range) {
        return h.getLevel().getEntitiesOfClass(LightEffectEntity.class, caster.getBoundingBox().inflate(range));
    }

    private static void finish(GameTestHelper h, RpgNpcEntity... npcs) {
        for (RpgNpcEntity npc : npcs) {
            Forms.exit(npc);
            npc.discard();
        }
        h.succeed();
    }

    @GameTest(template = "platform", batch = "patry_dark_swords", timeoutTicks = 40)
    public static void darkSwordsStrikeTwiceAsSoonAndKeepTheirLook(GameTestHelper test) {
        var h = arena(test, 120);
        PatryEntity patry = patry(h, new BlockPos(1, 2, 4), LightForms.DARK_ELF);
        RpgNpcEntity foe = foe(h, new BlockPos(7, 2, 4), patry);
        float before = foe.getHealth();
        cast(h, patry, foe, "light_sword_of_judgment");
        h.runAfterDelay(3, () -> h.assertTrue(foe.getHealth() == before && patry.look() == LightForm.DARK
                && !effects(h, patry, 6).isEmpty() && effects(h, patry, 6).stream().allMatch(e -> e.look() == LightForm.DARK),
                "Dark blades gather first"));
        // La base ne tire qu'au tick 10.
        h.runAfterDelay(9, () -> h.assertTrue(foe.getHealth() < before, "Dark blades fire from tick 5"));
        h.runAfterDelay(20, () -> finish(h, patry, foe));
    }

    @GameTest(template = "platform", batch = "patry_dark_whip", timeoutTicks = 50)
    public static void darkWhipReelsItsCatchIn(GameTestHelper test) {
        var h = arena(test, 130);
        PatryEntity patry = patry(h, new BlockPos(0, 2, 4), LightForms.DARK_ELF);
        RpgNpcEntity foe = foe(h, new BlockPos(6, 2, 4), patry);
        float before = foe.getHealth();
        cast(h, patry, foe, "bright_judgment_whip");
        double[] distance = {0};
        h.runAfterDelay(LightForm.DARK.pace.whipCracks()[4] + 2, () -> {
            // Les premiers coups repoussent : la cible est remise a six blocs, sur la ligne, avant le dernier.
            Vec3 spot = patry.position().add(6, 0, 0);
            foe.teleportTo(spot.x, spot.y, spot.z);
            foe.setDeltaMovement(Vec3.ZERO);
            distance[0] = 6;
        });
        h.runAfterDelay(LightForm.DARK.pace.whipCracks()[5] + 5, () -> {
            h.assertTrue(foe.getHealth() < before && foe.distanceTo(patry) < distance[0] - .5, "The last crack brings the target back: "
                    + foe.distanceTo(patry));
            finish(h, patry, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_dark_flash", timeoutTicks = 40)
    public static void darkFlashBlindsForAnInstant(GameTestHelper test) {
        var h = arena(test, 140);
        PatryEntity patry = patry(h, new BlockPos(1, 2, 4), LightForms.DARK_ELF);
        RpgNpcEntity foe = foe(h, new BlockPos(7, 2, 4), patry);
        cast(h, patry, foe, "heaven_splitting_flash");
        h.runAfterDelay(12, () -> {
            var blind = foe.getEffect(MobEffects.BLINDNESS);
            h.assertTrue(blind != null && blind.getDuration() <= 30, "A short blindness, shorter on a stronger target: " + blind);
            finish(h, patry, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_dark_shaft", timeoutTicks = 60)
    public static void darkShaftChargesFasterAndBurstsTwice(GameTestHelper test) {
        var h = arena(test, 150);
        PatryEntity patry = patry(h, new BlockPos(0, 2, 0), LightForms.DARK_ELF);
        RpgNpcEntity foe = foe(h, new BlockPos(8, 2, 8), patry);
        float before = foe.getHealth();
        cast(h, patry, foe, "light_shaft_of_divine_punishment");
        float[] first = {0};
        h.runAfterDelay(LightForm.DARK.pace.shaftCharge() - 1, () -> h.assertTrue(foe.getHealth() == before, "Nothing lands during the charge"));
        // La base lache au tick 23 et touche au 27.
        h.runAfterDelay(22, () -> {
            first[0] = before - foe.getHealth();
            h.assertTrue(first[0] > 0, "The dark shaft lands at tick 19");
            // Remise sur la ligne percee, d'ou le souffle l'a chassee.
            Vec3 spot = h.absoluteVec(new Vec3(6.5, 2, 6.5));
            foe.teleportTo(spot.x, spot.y, spot.z);
            foe.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(34, () -> {
            float second = before - foe.getHealth() - first[0];
            h.assertTrue(second > 0 && second < first[0], "Then the line bursts for about half: " + first[0] + " then " + second);
            finish(h, patry, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_dark_heal", timeoutTicks = 60)
    public static void darkHealingFeedsOnEnemies(GameTestHelper test) {
        var h = arena(test, 160);
        PatryEntity patry = patry(h, new BlockPos(1, 2, 4), LightForms.DARK_ELF);
        RpgNpcEntity foe = foe(h, new BlockPos(7, 2, 4), patry);
        patry.setHealth(40);
        float before = foe.getHealth();
        cast(h, patry, foe, "healing_ray_of_light");
        h.runAfterDelay(40, () -> {
            h.assertTrue(patry.getHealth() > 45 && foe.getHealth() < before, "He heals by taking life: " + patry.getHealth() + ", " + foe.getHealth());
            finish(h, patry, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_guardian_circle", timeoutTicks = 130)
    public static void guardianSwordsShelterAlliesAndCutEnemies(GameTestHelper test) {
        var h = arena(test, 170);
        PatryEntity patry = patry(h, new BlockPos(4, 2, 4), LightForms.PROTECTOR);
        PatryEntity ally = patry(h, new BlockPos(4, 2, 7), null);
        RpgNpcEntity foe = foe(h, new BlockPos(8, 2, 4), patry);
        h.assertTrue(LightAllies.isAlly(patry, ally) && !LightAllies.isAlly(patry, foe), "Same faction: an ally");
        float open = lose(ally, 10);
        ally.setHealth(ally.getMaxHealth());
        cast(h, patry, foe, "light_sword_of_judgment");
        h.runAfterDelay(4, () -> {
            h.assertTrue(LightSanctuary.open(patry) && effects(h, patry, 8).size() >= 16, "Sixteen blades stand around him");
            float sheltered = lose(ally, 10);
            h.assertTrue(near(sheltered, open * LightSanctuary.DAMAGE_TAKEN, .05), "The circle takes three tenths: " + sheltered + " of " + open);
        });
        float[] before = {0};
        h.runAfterDelay(40, () -> {
            Vec3 spot = h.absoluteVec(new Vec3(7.5, 2, 4.5));
            foe.teleportTo(spot.x, spot.y, spot.z);
            before[0] = foe.getHealth();
            h.assertTrue(!LightCombat.committed(patry), "The circle does not hold its caster");
        });
        h.runAfterDelay(70, () -> h.assertTrue(foe.getHealth() < before[0], "An enemy inside is cut"));
        h.runAfterDelay(LightSanctuary.DURATION + 5, () -> {
            h.assertTrue(!LightSanctuary.open(patry), "The circle closes after five seconds");
            finish(h, patry, ally, foe);
        });
    }

    private static float lose(RpgNpcEntity npc, float damage) {
        float before = npc.getHealth();
        npc.invulnerableTime = 0;
        npc.hurt(npc.damageSources().magic(), damage);
        return before - npc.getHealth();
    }

    @GameTest(template = "platform", batch = "patry_guardian_whip", timeoutTicks = 50)
    public static void guardianWhipCleansesAlliesItTouches(GameTestHelper test) {
        var h = arena(test, 180);
        PatryEntity patry = patry(h, new BlockPos(0, 2, 4), LightForms.PROTECTOR);
        PatryEntity ally = patry(h, new BlockPos(4, 2, 4), null);
        RpgNpcEntity foe = foe(h, new BlockPos(8, 2, 4), patry);
        ally.setHealth(50);
        ally.addEffect(new MobEffectInstance(MobEffects.POISON, 400));
        float before = foe.getHealth();
        h.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);
        cast(h, patry, foe, "bright_judgment_whip");
        h.runAfterDelay(26, () -> {
            h.assertTrue(ally.getHealth() > 50 && !ally.hasEffect(MobEffects.POISON), "The ally is healed and cleansed: " + ally.getHealth());
            h.assertTrue(foe.getHealth() < before, "The enemy is struck");
            finish(h, patry, ally, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_guardian_flash", timeoutTicks = 50)
    public static void guardianFlashMarksAndWeakens(GameTestHelper test) {
        var h = arena(test, 120);
        PatryEntity patry = patry(h, new BlockPos(1, 2, 4), LightForms.PROTECTOR);
        RpgNpcEntity foe = foe(h, new BlockPos(7, 2, 4), patry);
        cast(h, patry, foe, "heaven_splitting_flash");
        h.runAfterDelay(20, () -> {
            h.assertTrue(foe.hasEffect(MobEffects.GLOWING) && foe.hasEffect(MobEffects.WEAKNESS), "Marked and weakened");
            finish(h, patry, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_guardian_shaft", timeoutTicks = 60)
    public static void guardianShaftMendsTheAlliesItCrosses(GameTestHelper test) {
        var h = arena(test, 130);
        PatryEntity patry = patry(h, new BlockPos(0, 2, 0), LightForms.PROTECTOR);
        PatryEntity ally = patry(h, new BlockPos(5, 2, 5), null);
        RpgNpcEntity foe = foe(h, new BlockPos(8, 2, 8), patry);
        ally.setHealth(50);
        float before = foe.getHealth();
        cast(h, patry, foe, "light_shaft_of_divine_punishment");
        h.runAfterDelay(32, () -> {
            h.assertTrue(ally.getHealth() > 55 && foe.getHealth() < before, "One beam, two effects: ally " + ally.getHealth()
                    + ", enemy " + foe.getHealth() + "/" + before);
            finish(h, patry, ally, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_guardian_heal", timeoutTicks = 60)
    public static void guardianHealsOthersEvenAtFullHealth(GameTestHelper test) {
        var h = arena(test, 140);
        PatryEntity patry = patry(h, new BlockPos(1, 2, 4), LightForms.PROTECTOR);
        PatryEntity ally = patry(h, new BlockPos(4, 2, 7), null);
        RpgNpcEntity foe = foe(h, new BlockPos(8, 2, 4), patry);
        h.assertTrue(!SpellCaster.castNpc(patry, foe, "healing_ray_of_light"), "Nobody is hurt: nothing to do");
        ally.setHealth(50);
        cast(h, patry, foe, "healing_ray_of_light");
        h.runAfterDelay(40, () -> {
            h.assertTrue(ally.getHealth() > 60, "The ally is healed: " + ally.getHealth());
            finish(h, patry, ally, foe);
        });
    }

    @GameTest(template = "platform", batch = "patry_dark_rain", timeoutTicks = 240)
    public static void darkJudgmentDragsSurvivorsBack(GameTestHelper test) {
        var h = arena(test, 300);
        judgment(h, LightForms.DARK_ELF, (patry, foe, ally) -> h.runAfterDelay(JudgmentTimeline.IMPACT + 12, () ->
                h.assertTrue(foe.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The undertow holds the survivors")));
    }

    @GameTest(template = "platform", batch = "patry_guardian_rain", timeoutTicks = 240)
    public static void guardianJudgmentCoversAllies(GameTestHelper test) {
        var h = arena(test, 315);
        judgment(h, LightForms.PROTECTOR, (patry, foe, ally) -> {
            ally.setHealth(50);
            h.runAfterDelay(JudgmentTimeline.IMPACT + 3, () -> h.assertTrue(ally.getHealth() > 55 && ally.hasEffect(MobEffects.ABSORPTION),
                    "Arrows mend allies, then shield them: " + ally.getHealth() + " at " + h.relativeVec(ally.position()) + ", foe at "
                    + h.relativeVec(foe.position()) + ", " + ally.getActiveEffects()));
        });
    }

    private interface Scene { void play(PatryEntity patry, RpgNpcEntity foe, PatryEntity ally); }

    /** Ultime confine a la plateforme, comme dans LightMagicTests : a l'echelle d'un royaume il blesserait les voisins. */
    private static void judgment(GameTestHelper h, Form form, Scene scene) {
        double radius = BCConfig.LIGHT_JUDGMENT_RADIUS.get(), crater = BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.get(),
                arrow = BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.get();
        // La fleche geante projette sa cible : sans parois, elle quitterait le cercle reduit avant l'onde de retour.
        for (int i = -1; i <= 9; i++) {
            for (int y = 2; y <= 8; y++) {
                for (var wall : List.of(new BlockPos(i, y, -1), new BlockPos(i, y, 9), new BlockPos(-1, y, i), new BlockPos(9, y, i))) {
                    h.setBlock(wall, Blocks.BARRIER);
                }
            }
        }
        PatryEntity patry = patry(h, new BlockPos(1, 2, 4), form);
        RpgNpcEntity foe = foe(h, new BlockPos(8, 2, 4), patry);
        PatryEntity ally = patry(h, new BlockPos(7, 2, 6), null);
        patry.setHealth(85);
        float before = foe.getHealth();
        // Les PNJ choisissent seuls leur cible : seul le lanceur peut toucher la sienne, et son allie ne se bat pas.
        ally.setNoAi(true);
        java.util.function.Consumer<net.minecraftforge.event.entity.living.LivingAttackEvent> shield = event -> {
            if (event.getEntity() == foe && event.getSource().getEntity() != patry
                    || event.getEntity() == ally || event.getEntity() == patry) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(shield);
        h.runAfterDelay(JudgmentTimeline.RELEASE + 1, () -> MinecraftForge.EVENT_BUS.unregister(shield));
        BCConfig.LIGHT_JUDGMENT_RADIUS.set(8.0);
        BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.set(0.0);
        BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.set(0.0);
        try {
            cast(h, patry, foe, "arrows_of_judgment");
            h.assertTrue(LightCombat.judgment(patry).form() == LightForm.of(form), "The ultimate belongs to the form");
            scene.play(patry, foe, ally);
        } finally {
            h.runAfterDelay(JudgmentTimeline.IMPACT + 1, () -> {
                BCConfig.LIGHT_JUDGMENT_RADIUS.set(radius);
                BCConfig.LIGHT_JUDGMENT_CRATER_RADIUS.set(crater);
                BCConfig.LIGHT_JUDGMENT_ARROW_CRATER.set(arrow);
            });
        }
        h.runAfterDelay(JudgmentTimeline.IMPACT + 4, () -> {
            float damage = before - foe.getHealth();
            h.assertTrue(damage > 0 && damage <= BCConfig.LIGHT_JUDGMENT_DAMAGE_CAP.get() * 1.2 + .01, "Within the cap: " + damage);
        });
        h.runAfterDelay(JudgmentTimeline.RELEASE + 2, () -> finish(h, patry, foe, ally));
    }

    // ------------------------------------------------------------------ PNJ

    /** Regle commune : sous la moitie de ses PV, une fois par combat, et la sauvegarde s'en souvient. */
    @GameTest(template = "platform", batch = "patry_npc", timeoutTicks = 60)
    public static void woundedPatryTurnsDarkElfOncePerFight(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        var patry = h.spawn(ModEntities.PATRY.get(), new BlockPos(2, 2, 4));
        equip(h, patry);
        RpgNpcEntity foe = foe(h, new BlockPos(6, 2, 4), null);
        patry.setTarget(foe);
        patry.setHealth(patry.getMaxHealth());
        h.runAfterDelay(4, () -> {
            h.assertTrue(Forms.active(patry) == null, "In good health he keeps his own light");
            patry.setHealth(patry.getMaxHealth() * .45f);
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(Forms.is(patry, LightForms.DARK_ELF), "Below half his health he turns dark elf");
            Forms.exit(patry);
            CompoundTag saved = new CompoundTag();
            patry.addAdditionalSaveData(saved);
            h.assertTrue(saved.getBoolean("BlackCloverFormSpent"), "The save remembers it");
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(Forms.active(patry) == null, "Only once per fight");
            finish(h, patry, foe);
        });
    }
}
