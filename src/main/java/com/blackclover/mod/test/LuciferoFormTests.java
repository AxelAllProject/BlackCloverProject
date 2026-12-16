package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.LuciferoEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.gravity.GravityForms;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.StoryChapter;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Pleine puissance du demi-corps de Lucifero (ch. 324, docs/gameplay/LUCIFERO.md, section 12). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class LuciferoFormTests {
    private LuciferoFormTests() {}

    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level, UUID id) {
            super(level, new GameProfile(id, "LuciferoTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }
    }

    private static Mage mage(GameTestHelper h, StoryUnlock... unlocks) {
        Mage mage = new Mage(h.getLevel(), UUID.randomUUID());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The mage must be tracked");
        mage.data().setAttribute(MagicAttributes.GRAVITY.id());
        mage.data().setLevel(10);
        mage.data().setMana(mage.data().maxMana());
        mage.getInventory().add(GrimoireItem.createBound(MagicAttributes.GRAVITY, mage));
        for (StoryUnlock unlock : unlocks) mage.data().rpg().grant(unlock);
        return mage;
    }

    private static int command(Mage mage, String line) {
        return mage.server.getCommands().performPrefixedCommand(mage.createCommandSourceStack().withPermission(2), "blackclover " + line);
    }

    private static <T extends RpgNpcEntity> T npc(GameTestHelper h, T npc) {
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        return npc;
    }

    private static void finish(GameTestHelper h, net.minecraft.world.entity.LivingEntity... beings) {
        for (var being : beings) {
            Forms.exit(being);
            being.discard();
        }
        h.succeed();
    }

    /** Fermee jusqu'au combat contre Lucifero ; la touche la prend contre un quart de la reserve, puis elle recharge. */
    @GameTest(template = "platform", batch = "lucifero_form", timeoutTicks = 40)
    public static void fullPowerWaitsForLuciferosChapterThenCostsMana(GameTestHelper h) {
        h.assertTrue(StoryChapter.QLIPHOTH.unlocks().contains(StoryUnlock.LUCIFERO_FULL_POWER)
                && StoryChapter.THRONE_OF_HELL.unlocks().contains(StoryUnlock.LUCIFERO_FULL_POWER),
                "Both camps open it with the fight against Lucifero");
        h.assertTrue(StoryUnlock.LUCIFERO_FULL_POWER.concerns(MagicAttributes.GRAVITY.id())
                && !StoryUnlock.LUCIFERO_FULL_POWER.concerns(MagicAttributes.LIGHT.id()), "Only the gravity magic sees it");
        Mage mage = mage(h);
        Forms.toggle(mage, false);
        h.assertTrue(Forms.active(mage) == null && mage.data().mana() == mage.data().maxMana(), "Locked, for free");
        h.assertTrue(command(mage, "unlock @s lucifero_full_power") == 1, "The command opens it");
        Forms.toggle(mage, false);
        float max = mage.data().maxMana();
        h.assertTrue(Forms.is(mage, GravityForms.FULL_POWER) && Math.abs(mage.data().mana() - max * .75f) <= 1,
                "The key takes it for a quarter of the reserve, mana " + mage.data().mana() + " / " + max);
        h.assertTrue(Forms.power(mage) == 1.25f, "Its spells and blows hit a quarter harder");
        Forms.toggle(mage, false);
        h.assertTrue(Forms.active(mage) == null && Forms.cooldown(mage, GravityForms.FULL_POWER) == GravityForms.FULL_POWER.cooldown(),
                "Leaving it starts the recharge");
        h.assertTrue(command(mage, "reset @s") == 1, "reset");
        h.runAfterDelay(22, () -> {
            h.assertTrue(!Forms.unlocked(mage, GravityForms.FULL_POWER), "reset takes it back");
            mage.discard();
            h.succeed();
        });
    }

    /** L'entree tord l'espace en sphere (ch. 325) : la Zone de mana de l'ennemi se dechire et ses bras sont broyes. */
    @GameTest(template = "platform", batch = "lucifero_form", timeoutTicks = 40)
    public static void fullPowerTearsTheManaZoneAndCrushesArms(GameTestHelper h) {
        h.setBlock(new BlockPos(6, 1, 4), Blocks.STONE);
        LuciferoEntity lucifero = npc(h, h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), new BlockPos(2, 2, 4)));
        lucifero.skipEntrance();
        RpgNpcEntity julius = npc(h, h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(6, 2, 4)));
        NpcEndurance.enableForTest(julius);
        CombatEvasion.exhaust(julius);
        h.assertTrue(ManaZone.open(julius), "Julius opens his Mana Zone");
        double before = julius.distanceTo(lucifero);
        h.assertTrue(Forms.enter(lucifero, GravityForms.FULL_POWER), "Lucifero takes his full power");
        h.assertTrue(!ManaZone.active(julius) && ManaZone.cooldown(julius) > 0, "The zone is torn and must recharge");
        h.assertTrue(julius.hasEffect(MobEffects.WEAKNESS) && julius.hasEffect(MobEffects.DIG_SLOWDOWN), "His arms are crushed");
        h.runAfterDelay(8, () -> {
            h.assertTrue(julius.distanceTo(lucifero) > before + 1, "He is thrown out of the sphere: "
                    + julius.distanceTo(lucifero) + " from " + before);
            finish(h, lucifero, julius);
        });
    }

    /** Regle commune des formes de PNJ : blesse sous la moitie de ses PV, il la prend une fois par combat (ch. 324). */
    @GameTest(template = "platform", batch = "lucifero_form_npc", timeoutTicks = 140)
    public static void woundedLuciferoUnleashesHisHalfBodyOnce(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        LuciferoEntity lucifero = npc(h, h.spawn(ModEntities.LUCIFERO.get(), new BlockPos(2, 2, 4)));
        lucifero.skipEntrance();
        RpgNpcEntity foe = npc(h, h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(6, 2, 4)));
        h.onEachTick(() -> {
            CombatEvasion.exhaust(foe);
            foe.setHealth(foe.getMaxHealth());
        });
        lucifero.setTarget(foe);
        boolean[] seen = new boolean[2];
        h.runAfterDelay(4, () -> {
            h.assertTrue(Forms.active(lucifero) == null, "Unhurt, he holds back");
            lucifero.setHealth(lucifero.getMaxHealth() * .45f);
        });
        h.onEachTick(() -> {
            if (Forms.is(lucifero, GravityForms.FULL_POWER)) seen[0] = true;
            if (lucifero.fullPower()) seen[1] = true;
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(seen[0] && seen[1], "Below half his health he unleashes his half body, look published " + seen[1]);
            Forms.exit(lucifero);
        });
        h.runAfterDelay(120, () -> {
            h.assertTrue(Forms.active(lucifero) == null && !lucifero.fullPower(), "Only once per fight");
            finish(h, lucifero, foe);
        });
    }
}
