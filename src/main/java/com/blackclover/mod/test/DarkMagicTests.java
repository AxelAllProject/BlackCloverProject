package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.DarkCue;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.DarkEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.event.AppearanceEvents;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.dark.DarkCombat;
import com.blackclover.mod.magic.light.LightBeamEvent;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.AppearancePacket;
import com.blackclover.mod.network.DarkFxPacket;
import com.blackclover.mod.network.KiSensePacket;
import com.blackclover.mod.rpg.RpgCharacters;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Un sort lance depuis un test voit son tick 0 au tick serveur suivant : apres un delai n, les ticks
 * 0 a n-1 sont resolus.
 *
 * <p>Peu de lots, de huit scenes au plus : chaque lot decale la suite vers l'est, et les scenes placees trop
 * loin deviennent instables. Huit tient sur une rangee, donc aucune onde n'atteint une scene voisine.</p>
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class DarkMagicTests {
    private static final String SLASH = "dark_cloaked_slash", THRUST = "death_thrust", KI = "ki_perception",
            HOLE = "black_hole", MOON = "black_moon", DIMENSION = "dimension_slash";

    private DarkMagicTests() {}

    /** Faux joueur vulnerable et mobile : le FakePlayer de Forge n'encaisse rien et ne bouge pas. */
    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "DarkTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        @Override
        public void tick() {
            if (invulnerableTime > 0) invulnerableTime--;
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(0, onGround() ? -.08 : getDeltaMovement().y - .08, 0);
        }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }

        void look(Vec3 at) { lookAt(EntityAnchorArgument.Anchor.EYES, at); }

        void look(LivingEntity at) { look(at.getBoundingBox().getCenter()); }
    }

    // ---------------------------------------------------------------- les six sorts

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 40)
    public static void darkSlashPiercesTwoTargets(GameTestHelper h) {
        Mage mage = arena(h, 4.5, .5);
        var near = target(h, 4.5, 4.5);
        var far = target(h, 4.5, 6.5);
        mage.look(h.absoluteVec(new Vec3(4.5, 2.9, 8)));
        cast(h, mage, SLASH);
        h.runAfterDelay(5, () -> h.assertTrue(full(near) && full(far), "No damage before tick 5"));
        float[] after = new float[1];
        h.runAfterDelay(10, () -> {
            h.assertTrue(!full(near) && !full(far), "The wave must pierce both targets");
            after[0] = near.getHealth();
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(near.getHealth() == after[0], "One wave hits a target once");
            finish(h, mage, near, far);
        });
    }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 40)
    public static void aWallStopsTheDarkSlash(GameTestHelper h) { blocked(h, SLASH, 4.5); }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 40)
    public static void aWallStopsTheDeathThrust(GameTestHelper h) { blocked(h, THRUST, 4.5); }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 40)
    public static void deathThrustWaitsForContactThenHitsAndPushes(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 1.5);
        var target = target(h, 4.5, 6.5);
        mage.look(target);
        double from = mage.getZ(), stood = target.getZ();
        cast(h, mage, THRUST);
        h.runAfterDelay(9, () -> h.assertTrue(full(target), "No damage before tick 9"));
        h.runAfterDelay(10, () -> {
            h.assertTrue(!full(target), "The thrust must land on tick 9");
            h.assertTrue(mage.getZ() > from + 1, "The caster must rush, moved " + (mage.getZ() - from));
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(target.getZ() > stood + .5, "The thrust must push the target away");
            finish(h, mage, target);
        });
    }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 40)
    public static void aMissedThrustExposesTheCasterLonger(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 1.5);
        mage.look(h.absoluteVec(new Vec3(4.5, 3.6, 8)));
        cast(h, mage, THRUST);
        h.runAfterDelay(16, () -> h.assertTrue(DarkCombat.committed(mage), "A miss stays committed until tick 17"));
        h.runAfterDelay(19, () -> {
            h.assertTrue(!DarkCombat.committed(mage), "The recovery must end");
            finish(h, mage);
        });
    }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 60)
    public static void kiPerceptionDodgesTwoHitsThenLetsTheThirdThrough(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 4.5);
        var attacker = target(h, 4.5, 6.5);
        Vec3 stood = mage.position();
        cast(h, mage, KI);
        h.assertTrue(!DarkCombat.committed(mage), "The stance does not commit its caster");
        h.assertTrue(!strike(mage, attacker) && full(mage), "The first hit is dodged");
        h.assertTrue(mage.getDeltaMovement().horizontalDistance() > 1, "The dodge steps aside");
        h.runAfterDelay(3, () -> {
            h.assertTrue(full(attacker), "The riposte waits four ticks");
            mage.invulnerableTime = 0;
            mage.hurt(mage.damageSources().fall(), 2);
            h.assertTrue(!full(mage), "A fall still hurts");
            heal(mage);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(mage.position().distanceTo(stood) > 1, "The dodge moves the caster, " + mage.position().subtract(stood));
            h.assertTrue(!full(attacker), "The blade answers a close attacker");
        });
        h.runAfterDelay(14, () -> h.assertTrue(!strike(mage, attacker) && full(mage), "The second hit is dodged"));
        h.runAfterDelay(28, () -> {
            h.assertTrue(strike(mage, attacker) && !full(mage), "The third hit lands");
            h.assertTrue(!DarkCombat.inStance(mage), "Two dodges end the stance");
            finish(h, mage, attacker);
        });
    }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 110)
    public static void kiPerceptionLastsEightyTicks(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 4.5);
        cast(h, mage, KI);
        h.runAfterDelay(78, () -> h.assertTrue(DarkCombat.inStance(mage), "The stance lasts eighty ticks"));
        h.runAfterDelay(82, () -> {
            h.assertTrue(!DarkCombat.inStance(mage), "The stance must end");
            finish(h, mage);
        });
    }

    @GameTest(template = "platform", batch = "dark_spells", timeoutTicks = 100)
    public static void blackHolePullsThenImplodes(GameTestHelper h) {
        Mage mage = arena(h, 4.5, .5);
        Vec3 center = aimHole(h, mage);
        var target = target(h, 4.5, 3.5);
        for (int z = 4; z <= 8; z++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(2, y, z), Blocks.OBSIDIAN);
        var sheltered = target(h, .5, 7.2);
        double before = target.position().distanceTo(center);
        double shelter = sheltered.getX();
        cast(h, mage, HOLE);
        h.runAfterDelay(8, () -> h.assertTrue(Math.abs(target.position().distanceTo(center) - before) < .1, "No pull before tick 8"));
        h.runAfterDelay(41, () -> h.assertTrue(full(target) && target.position().distanceTo(center) < before - 1,
                "The hole must pull without damage"));
        h.runAfterDelay(86, () -> h.assertTrue(full(target), "The implosion waits for tick 88"));
        h.runAfterDelay(90, () -> {
            h.assertTrue(!full(target), "The implosion must hurt");
            h.assertTrue(full(sheltered) && Math.abs(sheltered.getX() - shelter) < .1, "A wall protects from pull and implosion");
            finish(h, mage, target, sheltered);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 230)
    public static void blackMoonAbsorbsArrowsAndDampensMagic(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 1.5);
        var shooter = target(h, 4.5, 7.5);
        h.assertTrue(!beamCancelled(shooter), "Without the Moon a beam passes");
        float plain = magicLoss(mage, shooter);
        shoot(h, shooter, mage);
        h.runAfterDelay(8, () -> {
            h.assertTrue(!full(mage), "Without the Moon an arrow hits");
            heal(mage);
            cast(h, mage, MOON);
        });
        h.runAfterDelay(8 + 15, () -> h.assertTrue(!DarkCombat.moonRisen(mage), "The Moon rises on tick 16"));
        Arrow[] arrow = new Arrow[1];
        ThrownTrident[] trident = new ThrownTrident[1];
        h.runAfterDelay(8 + 18, () -> {
            h.assertTrue(DarkCombat.moonRisen(mage) && MagicAttributes.DARK.powerFactor(mage) > 1, "The Moon must rise");
            h.assertTrue(beamCancelled(shooter), "The Moon smothers a hostile divine beam");
            float dampened = magicLoss(mage, shooter);
            h.assertTrue(dampened > 0 && dampened < plain, "Hostile magic is dampened: " + dampened + " vs " + plain);
            heal(mage);
            arrow[0] = shoot(h, shooter, mage);
            trident[0] = new ThrownTrident(h.getLevel(), shooter, new ItemStack(Items.TRIDENT));
            Vec3 at = mage.getEyePosition().add(0, 0, 3);
            trident[0].setPos(at.x, at.y, at.z);
            trident[0].setDeltaMovement(0, 0, -.2);
            h.getLevel().addFreshEntity(trident[0]);
        });
        h.runAfterDelay(8 + 26, () -> {
            h.assertTrue(arrow[0].isRemoved() && full(mage), "The Moon absorbs a hostile arrow");
            h.assertTrue(trident[0].isAlive(), "A trident is never destroyed");
            trident[0].discard();
        });
        h.runAfterDelay(8 + 174, () -> h.assertTrue(DarkCombat.moonRisen(mage), "The Moon lasts 160 ticks"));
        h.runAfterDelay(8 + 180, () -> {
            h.assertTrue(!DarkCombat.moonRisen(mage) && MagicAttributes.DARK.powerFactor(mage) == 1, "The Moon must set");
            finish(h, mage, shooter);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 50)
    public static void damageInterruptsTheRisingMoon(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 1.5);
        var attacker = target(h, 4.5, 4.5);
        cast(h, mage, MOON);
        h.runAfterDelay(6, () -> h.assertTrue(strike(mage, attacker) && !DarkCombat.committed(mage), "A hit must interrupt the windup"));
        h.runAfterDelay(22, () -> {
            h.assertTrue(!DarkCombat.moonRisen(mage), "An interrupted Moon never rises");
            finish(h, mage, attacker);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 110)
    public static void dimensionSlashCrossesWallsAndClosesTwice(GameTestHelper h) {
        Mage mage = arena(h, 4.5, .5);
        var target = target(h, 4.5, 6.5);
        wall(h, 4);
        // Couloir : le recul de la coupe sortirait une cible libre de l'epaisseur de la fermeture.
        for (int z = 5; z <= 8; z++) for (int y = 2; y <= 5; y++) {
            h.setBlock(new BlockPos(3, y, z), Blocks.OBSIDIAN);
            h.setBlock(new BlockPos(5, y, z), Blocks.OBSIDIAN);
        }
        mage.look(target);
        select(mage, DIMENSION);
        float mana = mage.data().mana();
        SpellCaster.onCastPressed(mage);
        h.runAfterDelay(15, () -> {
            SpellCaster.onCastReleased(mage);
            h.assertTrue(mage.data().mana() == mana && cooldown(mage, DIMENSION) == 0 && !DarkCombat.committed(mage),
                    "A short charge spends nothing");
            SpellCaster.onCastPressed(mage);
        });
        int release = 40;
        h.runAfterDelay(release, () -> {
            SpellCaster.onCastReleased(mage);
            h.assertTrue(DarkCombat.committed(mage), "The release commits the caster");
        });
        float[] cut = new float[1];
        h.runAfterDelay(release + 10, () -> h.assertTrue(full(target), "No damage before tick 10"));
        h.runAfterDelay(release + 12, () -> {
            h.assertTrue(!full(target), "The cut crosses an obsidian wall on tick 10");
            cut[0] = target.getHealth();
        });
        h.runAfterDelay(release + 18, () -> h.assertTrue(!DarkCombat.committed(mage), "The caster is free on tick 16"));
        h.runAfterDelay(release + 22, () -> h.assertTrue(target.getHealth() == cut[0], "The rift closes on tick 22"));
        h.runAfterDelay(release + 24, () -> {
            h.assertTrue(target.getHealth() < cut[0], "The closing rift bites again");
            finish(h, mage, target);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 60)
    public static void damageCancelsTheDimensionCharge(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 1.5);
        var attacker = target(h, 4.5, 4.5);
        select(mage, DIMENSION);
        float mana = mage.data().mana();
        SpellCaster.onCastPressed(mage);
        h.runAfterDelay(10, () -> {
            h.assertTrue(mage.data().isCharging() && strike(mage, attacker) && !mage.data().isCharging(), "Damage must cancel the charge");
        });
        h.runAfterDelay(30, () -> {
            SpellCaster.onCastReleased(mage);
            h.assertTrue(mage.data().mana() == mana && !DarkCombat.committed(mage), "A cancelled charge costs nothing");
            finish(h, mage, attacker);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 140)
    public static void holdingTheSlashRepeatsItForFiveSecondsAndStops(GameTestHelper h) {
        try {
            holdCore(h);
        } catch (RuntimeException e) {
            e.printStackTrace(System.out);
            throw e;
        }
    }

    private static void holdCore(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 1.5);
        ManaData data = mage.data();
        select(mage, SLASH);
        float mana = data.mana();
        SpellCaster.onCastPressed(mage);
        h.assertTrue(data.isHolding() && mana - data.mana() == 20, "The first slash fires on press and starts the hold");
        // Le faux joueur n'est pas tick par CommonEvents : on fait avancer le maintien a la main, comme les tests de combat.
        for (int tick = 1; tick <= 110; tick++) h.runAfterDelay(tick, () -> SpellCaster.tickCharge(mage, data));
        h.runAfterDelay(110, () -> {
            // Quatre lancers aux ticks 0, 30, 60 et 90 : le maintien s'arrete seul apres 100 ticks, sans relache.
            float spent = mana - data.mana();
            h.assertTrue(!data.isHolding() && spent == 80, "Four slashes in five seconds, got " + spent);
            SpellCaster.onCastReleased(mage);
            finish(h, mage);
        });
    }

    // ---------------------------------------------------------------- regles communes

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 60)
    public static void everySpellPaysItsCostAndStartsItsCooldown(GameTestHelper h) {
        arena(h, 4.5, 4.5).discard();
        List<String> ids = List.of(SLASH, THRUST, KI, HOLE, MOON, DIMENSION);
        int[] mana = {20, 32, 30, 45, 60, 95}, cooldown = {30, 80, 260, 240, 640, 760};
        for (int i = 0; i < 5; i++) {
            Mage mage = mage(h, 1.5 + i, 1.5);
            float before = mage.data().mana();
            cast(h, mage, ids.get(i));
            h.assertTrue(mage.data().mana() == before - mana[i] && cooldown(mage, ids.get(i)) == cooldown[i], "Cost of " + ids.get(i));
            h.assertTrue(DarkCombat.committed(mage) != ids.get(i).equals(KI), "Commitment of " + ids.get(i));
            SpellCaster.onCastPressed(mage);
            h.assertTrue(mage.data().mana() == before - mana[i], "A committed or recharging caster pays nothing");
            mage.discard();
        }
        Mage mage = mage(h, 4.5, 6.5);
        select(mage, DIMENSION);
        float before = mage.data().mana();
        SpellCaster.onCastPressed(mage);
        h.assertTrue(mage.data().isCharging() && mage.data().mana() == before, "The ultimate charges first");
        h.runAfterDelay(42, () -> {
            SpellCaster.onCastReleased(mage);
            h.assertTrue(mage.data().mana() == before - 95 && cooldown(mage, DIMENSION) == 760, "Cost of the ultimate");
            finish(h, mage);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 100)
    public static void refusedSpellsSpendNothing(GameTestHelper h) {
        Mage mage = arena(h, 4.5, 4.5);
        for (String id : List.of(SLASH, DIMENSION)) {
            select(mage, id);
            mage.data().setMana(spell(id).manaCost() - 1);
            refused(h, mage, id, 0, "not enough mana");
            mage.data().setMana(mage.data().maxMana());
            mage.data().startCooldown(spell(id), h.getLevel().getGameTime(), 50);
            refused(h, mage, id, 50, "cooldown");
            mage.data().clearCooldowns();
            mage.getInventory().clearContent();
            refused(h, mage, id, 0, "no grimoire");
            mage.getInventory().add(GrimoireItem.createBound(MagicAttributes.DARK, mage));
        }
        finish(h, mage);
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 90)
    public static void aFrozenCasterDealsNoDarkDamage(GameTestHelper h) {
        Mage thruster = arena(h, 2.5, 1.5);
        var first = target(h, 2.5, 4.5);
        thruster.look(first);
        cast(h, thruster, THRUST);
        h.runAfterDelay(3, () -> TimeStop.freeze(thruster, 40, null));
        Mage opener = mage(h, 6.5, .5);
        opener.look(h.absoluteVec(new Vec3(6.5, 2.9, 8)));
        wall(h, 8);
        var second = target(h, 6.5, 6.5);
        cast(h, opener, HOLE);
        h.runAfterDelay(20, () -> TimeStop.freeze(opener, 40, null));
        h.runAfterDelay(23, () -> h.assertTrue(!DarkCombat.holeOpen(opener), "The freeze closes the hole"));
        h.runAfterDelay(60, () -> {
            h.assertTrue(unharmed(first, thruster), "A frozen thrust deals no damage");
            h.assertTrue(unharmed(second, opener), "A frozen caster's hole does not implode");
            finish(h, thruster, opener, first, second);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 30)
    public static void darkSpellsDoNotTriggerManaReinforcement(GameTestHelper h) {
        Mage mage = arena(h, 4.5, .5);
        var target = target(h, 4.5, 3.5);
        mage.look(target);
        float before = mage.data().mana();
        cast(h, mage, SLASH);
        h.runAfterDelay(12, () -> {
            h.assertTrue(!full(target) && mage.data().mana() == before - 20, "Only the spell itself is paid");
            finish(h, mage, target);
        });
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 30)
    public static void darkEffectsAreNotSavedAndDoNotCollide(GameTestHelper h) {
        Mage mage = arena(h, 4.5, .5);
        mage.look(h.absoluteVec(new Vec3(4.5, 3.6, 8)));
        cast(h, mage, SLASH);
        h.runAfterDelay(7, () -> {
            var effects = h.getLevel().getEntitiesOfClass(DarkEffectEntity.class, mage.getBoundingBox().inflate(6));
            h.assertTrue(effects.size() == 1 && !effects.get(0).getType().canSerialize() && !effects.get(0).isPickable()
                    && !effects.get(0).canBeCollidedWith(), "One transient visual wave");
            mage.data().rebindAttribute(MagicAttributes.LIGHT.id());
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(h.getLevel().getEntitiesOfClass(DarkEffectEntity.class, mage.getBoundingBox().inflate(6)).isEmpty(),
                    "An interrupted cast removes its visuals");
            finish(h, mage);
        });
    }

    // ---------------------------------------------------------------- terrain

    @GameTest(template = "platform", batch = "dark_terrain", timeoutTicks = 150)
    public static void slashTerrain(GameTestHelper h) { terrain(h, SLASH, true); }

    @GameTest(template = "platform", batch = "dark_terrain", timeoutTicks = 150)
    public static void thrustTerrain(GameTestHelper h) { terrain(h, THRUST, true); }

    @GameTest(template = "platform", batch = "dark_terrain", timeoutTicks = 210)
    public static void holeTerrain(GameTestHelper h) { terrain(h, HOLE, true); }

    @GameTest(template = "platform", batch = "dark_terrain", timeoutTicks = 210)
    public static void dimensionTerrain(GameTestHelper h) { terrain(h, DIMENSION, true); }

    @GameTest(template = "platform", batch = "dark_terrain", timeoutTicks = 150)
    public static void kiTerrain(GameTestHelper h) { terrain(h, KI, false); }

    @GameTest(template = "platform", batch = "dark_terrain", timeoutTicks = 150)
    public static void moonTerrain(GameTestHelper h) { terrain(h, MOON, false); }

    private static void terrain(GameTestHelper h, String id, boolean digs) {
        Mage mage = arena(h, 4.5, .5);
        // File de cratères partagée par tous les lots du monde : on la vide pour que ce test mesure son sort.
        com.blackclover.mod.magic.Destruction.clearJobs(h.getLevel());
        fill(h, 1, Blocks.STONE);
        for (int x = 0; x <= 8; x++) for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.STONE);
        var target = target(h, 4.5, id.equals(THRUST) ? 4.5 : 5.5);
        mage.look(target);
        var rule = h.getLevel().getGameRules().getRule(BCGameRules.SPELL_DESTRUCTION);
        // Les six scenes du lot changent la regle aux memes instants.
        rule.set(false, h.getLevel().getServer());
        int stones = stones(h);
        // Compte par lanceur : une scene voisine, ou un tir perdu d'un autre lot, peut aussi casser des blocs ici.
        int[] broken = new int[1];
        Consumer<BlockEvent.BreakEvent> counter = event -> {
            if (event.getPlayer() == mage) broken[0]++;
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BlockEvent.BreakEvent.class, counter);
        launch(h, mage, id, 0);
        h.runAfterDelay(60, () -> {
            boolean intact = broken[0] == 0;
            rule.set(true, h.getLevel().getServer());
            h.assertTrue(intact, "No block may break while the rule is off");
            DarkCombat.clear(mage);
            mage.data().clearCooldowns();
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, .5));
            mage.moveTo(at.x, at.y, at.z);
            Vec3 back = h.absoluteVec(new Vec3(4.5, 2, id.equals(THRUST) ? 4.5 : 5.5));
            target.moveTo(back.x, back.y, back.z);
            mage.look(target);
        });
        h.runAfterDelay(1, () -> System.out.println("TESTDBG mage-uuid " + mage.getUUID() + " t=" + h.getLevel().getGameTime()));
        launch(h, mage, id, 62);
        h.runAfterDelay(130, () -> {
            MinecraftForge.EVENT_BUS.unregister(counter);
            h.assertTrue(broken[0] > 0 == digs && (!digs || stones(h) < stones), id + " removed " + broken[0] + " blocks");
            h.assertTrue(!digs || !BlockHistory.rewind(h.getLevel(), h.absoluteVec(new Vec3(4.5, 2, 4.5)), 9, 120).isEmpty(),
                    "Removed blocks must be in BlockHistory");
            finish(h, mage, target);
        });
    }

    /** Lance le sort apres un delai ; l'ultime est charge vingt-deux ticks. */
    private static void launch(GameTestHelper h, Mage mage, String id, int delay) {
        Runnable press = () -> {
            select(mage, id);
            SpellCaster.onCastPressed(mage);
        };
        if (delay == 0) press.run();
        else h.runAfterDelay(delay, press);
        if (id.equals(DIMENSION)) h.runAfterDelay(delay + 22, () -> SpellCaster.onCastReleased(mage));
    }

    // ---------------------------------------------------------------- nettoyage

    @GameTest(template = "platform", batch = "dark_clean", timeoutTicks = 110)
    public static void deathClearsDarkStates(GameTestHelper h) {
        cleans(h, mage -> MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(mage, mage.damageSources().generic())));
    }

    @GameTest(template = "platform", batch = "dark_clean", timeoutTicks = 110)
    public static void aDeadCasterKeepsNoDarkState(GameTestHelper h) { cleans(h, mage -> mage.setHealth(0)); }

    @GameTest(template = "platform", batch = "dark_clean", timeoutTicks = 110)
    public static void logoutClearsDarkStates(GameTestHelper h) {
        cleans(h, mage -> MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(mage)));
    }

    @GameTest(template = "platform", batch = "dark_clean", timeoutTicks = 110)
    public static void dimensionChangeClearsDarkStates(GameTestHelper h) {
        cleans(h, mage -> MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(mage, Level.OVERWORLD, Level.NETHER)));
    }

    @GameTest(template = "platform", batch = "dark_clean", timeoutTicks = 110)
    public static void rebindingClearsDarkStates(GameTestHelper h) {
        cleans(h, mage -> MagicAttributes.DARK.onUnequipped(mage));
    }

    /** Les commandes attribute et reset n'appellent pas onUnequipped. */
    @GameTest(template = "platform", batch = "dark_clean", timeoutTicks = 110)
    public static void anyMagicChangeClearsDarkStates(GameTestHelper h) {
        cleans(h, mage -> mage.data().setAttribute(MagicAttributes.TIME.id()));
    }

    private static void cleans(GameTestHelper h, Consumer<Mage> transition) {
        Mage mage = arena(h, 4.5, .5);
        aimHole(h, mage);
        var target = target(h, 4.5, 6);
        cast(h, mage, MOON);
        h.runAfterDelay(20, () -> {
            cast(h, mage, KI);
            cast(h, mage, HOLE);
            h.assertTrue(DarkCombat.inStance(mage) && DarkCombat.holeOpen(mage) && DarkCombat.moonRisen(mage), "All three states are open");
        });
        h.runAfterDelay(35, () -> transition.accept(mage));
        h.runAfterDelay(37, () -> h.assertTrue(!DarkCombat.inStance(mage) && !DarkCombat.holeOpen(mage) && !DarkCombat.moonRisen(mage)
                && MagicAttributes.DARK.powerFactor(mage) == 1, "Every state must end with the transition"));
        h.runAfterDelay(75, () -> {
            h.assertTrue(unharmed(target, mage), "A cleared hole never implodes");
            h.assertTrue(h.getLevel().getEntitiesOfClass(DarkEffectEntity.class, new AABB(h.absolutePos(new BlockPos(4, 2, 4))).inflate(16)).isEmpty(),
                    "Cleared states leave no visual behind");
            finish(h, mage, target);
        });
    }

    // ---------------------------------------------------------------- registres, donnees et reseau

    @GameTest(template = "platform")
    public static void yamiKitIsRegistered(GameTestHelper h) {
        var dark = MagicAttributes.DARK;
        h.assertTrue(dark == MagicAttributes.get(dark.id()) && dark.id().toString().equals("blackclover:dark") && dark.offeredToPlayers()
                && dark.grimoireModel().equals("yami_grimoire") && dark.spells().stream().map(Spell::id).toList()
                .equals(List.of(SLASH, THRUST, KI, HOLE, MOON, DIMENSION)), "Yami's kit and its order");
        h.assertTrue(dark.spells().stream().filter(Spell::isUltimate).map(Spell::id).toList().equals(List.of(DIMENSION)), "One ultimate");
        Set<String> seen = new HashSet<>();
        for (var attribute : MagicAttributes.all()) for (Spell spell : attribute.spells()) {
            h.assertTrue(seen.add(spell.id()), "Duplicate spell id " + spell.id());
        }
        var characters = RpgCharacters.all();
        h.assertTrue(RpgCharacters.get(RpgCharacters.YAMI.id()).magic() == dark
                && RpgCharacters.YAMI.id().toString().equals("blackclover:yami_sukehiro")
                && characters.stream().filter(character -> character.magic() == dark).count() == 1, "One character for the dark magic");
        h.assertTrue(CombatStyle.SWORD.matches(new ItemStack(ModItems.YAMI_KATANA.get())), "The katana is a sword");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void yamiSaveKeepsTheSameKeys(GameTestHelper h) {
        ManaData data = new ManaData();
        data.setAttribute(MagicAttributes.DARK.id());
        data.cycle(4);
        CompoundTag tag = data.save();
        ManaData restored = new ManaData();
        restored.load(tag);
        h.assertTrue(restored.attribute() == MagicAttributes.DARK && restored.selectedSpell().id().equals(MOON), "Attribute and spell survive");
        h.assertTrue(tag.getAllKeys().equals(Set.of("Attribute", "Mana", "Level", "Xp", "Selected", "StoredTime", "Rpg")),
                "No new save key: " + tag.getAllKeys());
        h.succeed();
    }

    @GameTest(template = "platform", batch = "dark_rules", timeoutTicks = 10)
    public static void bullCapeIsChestArmorThatOnlyShowsOnTheCape(GameTestHelper h) {
        Mage mage = new Mage(h.getLevel());
        var cape = new ItemStack(ModItems.YAMI_BULL_CAPE.get());
        h.assertTrue(cape.getItem() instanceof net.minecraft.world.item.ArmorItem armor
                && armor.getEquipmentSlot() == net.minecraft.world.entity.EquipmentSlot.CHEST, "The cape is a chest armor item");
        h.assertTrue(!com.blackclover.mod.item.YamiBullCape.worn(mage), "Not worn by default");
        mage.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, cape);
        h.assertTrue(com.blackclover.mod.item.YamiBullCape.worn(mage), "Worn in the chest slot");
        h.assertTrue(mage.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) == 0, "The cape gives no armor");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void grimoireMaterializesTheKatanaOnce(GameTestHelper h) {
        Mage mage = new Mage(h.getLevel());
        mage.data().setAttribute(MagicAttributes.DARK.id());
        mage.data().setMana(50);
        var book = GrimoireItem.createBound(MagicAttributes.DARK, mage);
        mage.setItemInHand(InteractionHand.OFF_HAND, book);
        mage.setShiftKeyDown(true);
        book.use(h.getLevel(), mage, InteractionHand.OFF_HAND);
        h.assertTrue(mage.getMainHandItem().is(ModItems.YAMI_KATANA.get()) && mage.data().mana() == 32, "The katana costs 18 mana");
        h.assertTrue(com.blackclover.mod.combat.CombatStyle.SWORD.matches(mage.getMainHandItem()), "The katana is a sword for the combat style");
        mage.getInventory().add(mage.getMainHandItem().copy());
        mage.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        mage.getCooldowns().removeCooldown(ModItems.GRIMOIRE.get());
        book.use(h.getLevel(), mage, InteractionHand.OFF_HAND);
        h.assertTrue(mage.getMainHandItem().isEmpty() && mage.data().mana() == 32, "A second katana is refused");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void appearanceFollowsTheActiveMagic(GameTestHelper h) {
        Mage mage = new Mage(h.getLevel());
        h.assertTrue(!AppearanceEvents.isYami(mage), "No magic, no appearance");
        mage.data().setAttribute(MagicAttributes.DARK.id());
        h.assertTrue(AppearanceEvents.isYami(mage), "The dark magic gives Yami's appearance");
        mage.data().setAttribute(MagicAttributes.LIGHT.id());
        h.assertTrue(!AppearanceEvents.isYami(mage), "Another magic takes it back");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void darkPacketsRoundTrip(GameTestHelper h) {
        for (DarkCue cue : DarkCue.values()) {
            var sent = new DarkFxPacket(cue, -1, new Vec3(1, -2, 3.5), new Vec3(4, 5, -6), 44, 1.25f);
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            sent.encode(buffer);
            h.assertTrue(new DarkFxPacket(buffer).equals(sent) && !buffer.isReadable(), "DarkFxPacket " + cue);
        }
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        int[] ids = {3, 900, 12345};
        new KiSensePacket(ids).encode(buffer);
        h.assertTrue(Arrays.equals(new KiSensePacket(buffer).ids(), ids) && !buffer.isReadable(), "KiSensePacket");
        for (boolean yami : new boolean[]{true, false}) {
            var sent = new AppearancePacket(77, yami);
            sent.encode(buffer);
            h.assertTrue(new AppearancePacket(buffer).equals(sent) && !buffer.isReadable(), "AppearancePacket");
        }
        h.succeed();
    }

    // ---------------------------------------------------------------- remise en etat

    /*
     * La coupe dimensionnelle descend sous le sol sur 50 blocs et le trou noir arrache le terrain sur 22 blocs :
     * sans remise en etat, ces tranchees restent sous les structures des lots suivants. Apres chaque lot de
     * tenebres, tout ce qui a ete retire est repose depuis BlockHistory.
     */
    @AfterBatch(batch = "dark_spells")
    public static void restoreAfterSpells(ServerLevel level) { restoreWorld(level); }

    @AfterBatch(batch = "dark_rules")
    public static void restoreAfterRules(ServerLevel level) { restoreWorld(level); }

    @AfterBatch(batch = "dark_terrain")
    public static void restoreAfterTerrain(ServerLevel level) { restoreWorld(level); }

    @AfterBatch(batch = "dark_clean")
    public static void restoreAfterClean(ServerLevel level) { restoreWorld(level); }

    private static void restoreWorld(ServerLevel level) {
        com.blackclover.mod.magic.Destruction.clearJobs(level);
        BlockHistory.rewind(level, Vec3.ZERO, 1e7, Long.MAX_VALUE / 4);
    }

    // ---------------------------------------------------------------- outils

    /** Sol de bedrock et lanceur suivi par le monde. */
    private static Mage arena(GameTestHelper h, double x, double z) {
        // Des PNJ laisses vivants par d'autres lots continuent de se battre et de creuser alentour.
        h.getLevel().getEntitiesOfClass(RpgNpcEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(128)).forEach(Mob::discard);
        // Les mobs hostiles qui apparaissent naturellement frappent le lanceur pendant les fenetres de test : on les retire aussi.
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(128)).forEach(Mob::discard);
        fill(h, 0, Blocks.BEDROCK);
        fill(h, 1, Blocks.BEDROCK);
        return mage(h, x, z);
    }

    private static void fill(GameTestHelper h, int y, Block block) {
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) h.setBlock(new BlockPos(x, y, z), block);
    }

    private static Mage mage(GameTestHelper h, double x, double z) {
        Mage mage = new Mage(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The caster must be tracked");
        mage.setOnGround(true);
        mage.data().setAttribute(MagicAttributes.DARK.id());
        mage.data().setLevel(15);
        mage.data().setMana(mage.data().maxMana());
        mage.getInventory().add(GrimoireItem.createBound(MagicAttributes.DARK, mage));
        return mage;
    }

    private static Mob target(GameTestHelper h, double x, double z) {
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos((int) x, 2, (int) z));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        cow.moveTo(at.x, at.y, at.z, 0, 0);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        cow.setHealth(500);
        return cow;
    }

    private static void wall(GameTestHelper h, int z) {
        for (int x = 0; x <= 8; x++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.OBSIDIAN);
    }

    /** Vise un mur : le trou noir s'ouvre juste devant. */
    private static Vec3 aimHole(GameTestHelper h, Mage mage) {
        wall(h, 8);
        mage.look(h.absoluteVec(new Vec3(4.5, 2.9, 8)));
        return h.absoluteVec(new Vec3(4.5, 2.9, 7.4));
    }

    private static void blocked(GameTestHelper h, String id, double z) {
        Mage mage = arena(h, 4.5, 1.5);
        var target = target(h, 4.5, z + 1);
        wall(h, (int) z);
        mage.look(target);
        cast(h, mage, id);
        h.runAfterDelay(25, () -> {
            h.assertTrue(full(target), "An obsidian wall must stop " + id);
            finish(h, mage, target);
        });
    }

    private static Spell spell(String id) {
        return MagicAttributes.DARK.spells().stream().filter(spell -> spell.id().equals(id)).findFirst().orElseThrow();
    }

    private static void select(Mage mage, String id) {
        mage.data().cycle(MagicAttributes.DARK.spells().indexOf(spell(id)) - mage.data().selected());
    }

    private static int cooldown(Mage mage, String id) {
        return mage.data().cooldownRemaining(spell(id), mage.level().getGameTime());
    }

    private static void cast(GameTestHelper h, Mage mage, String id) {
        select(mage, id);
        SpellCaster.onCastPressed(mage);
        h.assertTrue(cooldown(mage, id) > 0, id + " must be cast");
    }

    private static void refused(GameTestHelper h, Mage mage, String id, int cooldown, String reason) {
        float mana = mage.data().mana();
        SpellCaster.onCastPressed(mage);
        h.assertTrue(!mage.data().isCharging() && !DarkCombat.committed(mage) && mage.data().mana() == mana
                && cooldown(mage, id) == cooldown, id + " must be refused: " + reason);
    }

    private static boolean strike(Mage mage, LivingEntity attacker) {
        mage.invulnerableTime = 0;
        return mage.hurt(mage.damageSources().mobAttack(attacker), 4);
    }

    private static float magicLoss(Mage mage, LivingEntity attacker) {
        heal(mage);
        mage.hurt(mage.damageSources().indirectMagic(attacker, attacker), 6);
        float loss = mage.getMaxHealth() - mage.getHealth();
        heal(mage);
        return loss;
    }

    private static void heal(Mage mage) {
        mage.setHealth(mage.getMaxHealth());
        mage.invulnerableTime = 0;
    }

    private static Arrow shoot(GameTestHelper h, LivingEntity shooter, Mage mage) {
        Arrow arrow = new Arrow(h.getLevel(), shooter);
        Vec3 at = mage.getEyePosition().add(0, -.4, 5);
        arrow.setPos(at.x, at.y, at.z);
        arrow.setNoGravity(true);
        arrow.setDeltaMovement(0, 0, -1.2);
        h.getLevel().addFreshEntity(arrow);
        return arrow;
    }

    /** Le constructeur est reserve a LightCombat. */
    private static boolean beamCancelled(LivingEntity caster) {
        try {
            var constructor = LightBeamEvent.class.getDeclaredConstructor(LivingEntity.class, Vec3.class, Vec3.class);
            constructor.setAccessible(true);
            return MinecraftForge.EVENT_BUS.post(constructor.newInstance(caster, caster.getEyePosition(), new Vec3(0, 0, -1)));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int stones(GameTestHelper h) {
        int count = 0;
        // Volume large : le trou noir aspire jusqu'a 22 blocs autour de son centre, hors du cube de la scene.
        for (int x = -24; x <= 32; x++) for (int y = -2; y <= 8; y++) for (int z = -24; z <= 32; z++) {
            if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.STONE)) count++;
        }
        return count;
    }

    /** Aucun degat de ce lanceur ; le decor peut blesser une cible attiree contre un mur. */
    private static boolean unharmed(LivingEntity target, Mage caster) {
        return target.getLastHurtByMob() != caster;
    }

    private static boolean full(LivingEntity entity) { return entity.getHealth() >= entity.getMaxHealth(); }

    private static void finish(GameTestHelper h, LivingEntity... entities) {
        for (LivingEntity entity : entities) {
            if (entity instanceof ServerPlayer player) DarkCombat.clear(player);
            entity.discard();
        }
        h.succeed();
    }
}
