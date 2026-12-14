package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.ManaArts;
import com.blackclover.mod.combat.ManaSkin;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.ai.NpcEndurance;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.ManaFxPacket;
import com.blackclover.mod.network.SyncManaPacket;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.StoryLine;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Peau de mana et Zone de mana : absorption, coupure a sec, deblocage, cout, depart des sorts, persistance, PNJ. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class ManaArtsTests {
    private static final String RULES = "mana_arts_rules", SPELLS = "mana_arts_spells";

    private ManaArtsTests() {}

    /** Faux joueur vulnerable, immobile : le FakePlayer de Forge n'encaisse rien. */
    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "ManaArtsTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }

        void learn(StoryUnlock... unlocks) { for (StoryUnlock unlock : unlocks) data().rpg().grant(unlock); }

        /** Vie perdue par un coup qui ignore l'armure. */
        float lose(float damage) {
            setHealth(getMaxHealth());
            invulnerableTime = 0;
            hurt(damageSources().magic(), damage);
            return getMaxHealth() - getHealth();
        }
    }

    private static Mage mage(GameTestHelper h, MagicAttribute magic, double x, double z) {
        Mage mage = new Mage(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The caster must be tracked");
        mage.data().setAttribute(magic.id());
        mage.data().setLevel(15);
        mage.data().setMana(mage.data().maxMana());
        return mage;
    }

    private static boolean near(double value, double expected) { return Math.abs(value - expected) < .01; }

    private static void done(GameTestHelper h, LivingEntity... entities) {
        for (LivingEntity entity : entities) {
            ManaZone.close(entity);
            entity.discard();
        }
        h.succeed();
    }

    // ---------------------------------------------------------------- peau

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 20)
    public static void manaSkinPaysTheExactShareInMana(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.TIME, 4.5, 4.5);
        float bare = mage.lose(10);
        h.assertTrue(bare > 0 && mage.data().mana() == mage.data().maxMana(), "Before the unlock, health pays everything");
        mage.learn(StoryUnlock.MANA_SKIN);
        float covered = mage.lose(10), spent = mage.data().maxMana() - mage.data().mana();
        double share = BCConfig.MANA_SKIN_ABSORPTION.get();
        h.assertTrue(near(covered, bare * (1 - share)), "The skin keeps " + share + " of " + bare + " away, lost " + covered);
        h.assertTrue(near(spent, bare * share * BCConfig.MANA_SKIN_COST.get()), "Mana pays exactly that share, spent " + spent);
        done(h, mage);
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 20)
    public static void manaSkinFallsDryThenReturnsAtTheThreshold(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.LIGHT, 4.5, 4.5);
        mage.learn(StoryUnlock.MANA_SKIN);
        var hit = mage.damageSources().magic();
        mage.data().setMana(1);
        h.assertTrue(near(ManaSkin.absorb(mage, hit, 10), 9), "The last point of mana absorbs one damage, no more");
        h.assertTrue(mage.data().mana() == 0 && ManaSkin.broken(mage), "Out of mana, the skin falls");
        float back = mage.data().maxMana() * BCConfig.MANA_SKIN_RECOVER.get().floatValue() / 100;
        mage.data().setMana(back - 1);
        h.assertTrue(ManaSkin.absorb(mage, hit, 10) == 10 && near(mage.data().mana(), back - 1), "Below the threshold it stays down");
        ManaData copy = new ManaData();
        copy.load(mage.data().save());
        h.assertTrue(copy.skinBroken(), "Reconnecting does not raise a fallen skin");
        mage.data().setMana(back + 1);
        h.assertTrue(near(ManaSkin.absorb(mage, hit, 10), 8) && !ManaSkin.broken(mage), "At the threshold it returns");
        h.assertTrue(ManaSkin.absorb(mage, mage.damageSources().fellOutOfWorld(), 10) == 10, "The void is never absorbed");
        done(h, mage);
    }

    // ---------------------------------------------------------------- deblocage

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 20)
    public static void manaArtsAreRefusedBeforeTheirUnlock(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.DARK, 4.5, 4.5);
        float mana = mage.data().mana();
        ManaZone.toggle(mage);
        h.assertTrue(!ManaZone.active(mage) && mage.data().mana() == mana, "The server refuses a locked zone for free");
        h.assertTrue(ManaSkin.absorb(mage, mage.damageSources().magic(), 10) == 10, "No skin before the story gives it");
        h.assertTrue(SyncManaPacket.of(mage, mage.data()).arts() == 0, "The HUD learns nothing either");
        mage.learn(StoryUnlock.MANA_SKIN);
        ManaZone.toggle(mage);
        h.assertTrue(!ManaZone.active(mage), "One unlock does not open the other");
        mage.learn(StoryUnlock.MANA_ZONE);
        ManaZone.toggle(mage);
        h.assertTrue(ManaZone.active(mage) && SyncManaPacket.of(mage, mage.data()).arts()
                == (SyncManaPacket.SKIN | SyncManaPacket.ZONE | SyncManaPacket.ZONE_OPEN), "Both are known and the zone is open");
        mage.data().rpg().clearGrants();
        h.runAfterDelay(3, () -> {
            h.assertTrue(!ManaZone.active(mage), "Losing the unlock closes the zone");
            done(h, mage);
        });
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 20)
    public static void unlockCommandPersistsUntilReset(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.TIME, 4.5, 4.5);
        h.assertTrue(command(mage, 0, "unlock @s mana_zone") == 0, "The command needs operator rights");
        h.assertTrue(command(mage, 2, "unlock @s nothing") == 0, "An unknown ability is refused");
        h.assertTrue(command(mage, 2, "unlock @s mana_zone") == 1, "An operator grants an ability");
        ManaData copy = new ManaData();
        copy.load(mage.data().save());
        h.assertTrue(StoryLine.unlocked(copy.rpg(), StoryUnlock.MANA_ZONE) && !StoryLine.unlocked(copy.rpg(), StoryUnlock.MANA_SKIN),
                "The grant survives a save, and only that one");
        h.assertTrue(command(mage, 2, "reset @s") == 1 && !StoryLine.unlocked(mage.data().rpg(), StoryUnlock.MANA_ZONE),
                "Reset takes it back");
        copy.load(mage.data().save());
        h.assertTrue(!StoryLine.unlocked(copy.rpg(), StoryUnlock.MANA_ZONE), "And the save forgets it");
        done(h, mage);
    }

    private static int command(ServerPlayer mage, int permission, String command) {
        return mage.server.getCommands().performPrefixedCommand(mage.createCommandSourceStack()
                .withPermission(permission).withSuppressedOutput(), "blackclover " + command);
    }

    // ---------------------------------------------------------------- zone

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 60)
    public static void manaZoneCostsManaEverySecondThenRecharges(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.LIGHT, 4.5, 4.5);
        mage.learn(StoryUnlock.MANA_ZONE);
        float full = mage.data().mana(), cost = ManaZone.cost(mage);
        float power = SpellUtil.powerFactor(mage);
        double range = SpellUtil.rangeFactor(mage);
        h.assertTrue(near(cost, full * BCConfig.MANA_ZONE_COST.get() / 100), "The cost is a share of the reserve");
        ManaZone.toggle(mage);
        h.assertTrue(near(mage.data().mana(), full - cost), "Opening pays the first second");
        h.assertTrue(near(SpellUtil.powerFactor(mage), power * BCConfig.MANA_ZONE_POWER.get())
                && near(SpellUtil.rangeFactor(mage), range * BCConfig.MANA_ZONE_RANGE.get()), "Spells gain power and range inside");
        h.runAfterDelay(15, () -> h.assertTrue(near(mage.data().mana(), full - cost), "Nothing more before a second"));
        h.runAfterDelay(45, () -> {
            h.assertTrue(near(mage.data().mana(), full - 3 * cost), "Two more seconds are paid, left " + mage.data().mana());
            ManaZone.toggle(mage);
            h.assertTrue(!ManaZone.active(mage) && SpellUtil.powerFactor(mage) == power && SpellUtil.rangeFactor(mage) == range,
                    "Closing ends the bonus");
            h.assertTrue(ManaZone.cooldown(mage) == BCConfig.MANA_ZONE_COOLDOWN.get(), "The recharge starts at closing");
            ManaZone.toggle(mage);
            h.assertTrue(!ManaZone.active(mage) && near(mage.data().mana(), full - 3 * cost), "It cannot reopen while recharging");
            done(h, mage);
        });
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 50)
    public static void manaZoneClosesWhenManaRunsOut(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.DARK, 4.5, 4.5);
        mage.learn(StoryUnlock.MANA_ZONE);
        float cost = ManaZone.cost(mage);
        mage.data().setMana(cost * .5f);
        ManaZone.toggle(mage);
        h.assertTrue(!ManaZone.active(mage) && near(mage.data().mana(), cost * .5f) && ManaZone.cooldown(mage) == 0,
                "Without a full second of mana it never opens, and costs nothing");
        mage.data().setMana(cost * 1.5f);
        ManaZone.toggle(mage);
        h.runAfterDelay(25, () -> {
            h.assertTrue(!ManaZone.active(mage) && near(mage.data().mana(), cost * .5f) && ManaZone.cooldown(mage) > 0,
                    "The second it cannot pay closes it");
            done(h, mage);
        });
    }

    /** Deux sorts par personnage jouable, sans toucher a l'ordre ni aux identifiants. */
    @GameTest(template = "platform", batch = RULES, timeoutTicks = 20)
    public static void everyPlayableMagicHasTwoZoneSpells(GameTestHelper h) {
        h.assertTrue(zoneSpells(MagicAttributes.TIME).equals(List.of("condensed_time", "chrono_blast")), "Julius " + zoneSpells(MagicAttributes.TIME));
        h.assertTrue(zoneSpells(MagicAttributes.LIGHT).size() == 2, "Patry " + zoneSpells(MagicAttributes.LIGHT));
        h.assertTrue(zoneSpells(MagicAttributes.DARK).equals(List.of("dark_cloaked_slash", "death_thrust")), "Yami " + zoneSpells(MagicAttributes.DARK));
        h.assertTrue(zoneSpells(MagicAttributes.GRAVITY).size() == 2, "Lucifero " + zoneSpells(MagicAttributes.GRAVITY));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        Mage mage = mage(h, MagicAttributes.TIME, 4.5, 4.5);
        var sent = ManaFxPacket.emerge(mage, 0x112233, new Vec3(1, 2, 3), new Vec3(0, 0, 1));
        sent.encode(buffer);
        h.assertTrue(new ManaFxPacket(buffer).equals(sent) && buffer.readableBytes() == 0, "The effect packet survives the wire");
        done(h, mage);
    }

    private static List<String> zoneSpells(MagicAttribute magic) {
        return magic.spells().stream().filter(Spell::manaZone).map(Spell::id).toList();
    }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesChronoBlast(GameTestHelper h) { carried(h, MagicAttributes.TIME, "chrono_blast"); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesCondensedTime(GameTestHelper h) { carried(h, MagicAttributes.TIME, "condensed_time"); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesTheLightSwords(GameTestHelper h) { carried(h, MagicAttributes.LIGHT, zoneSpells(MagicAttributes.LIGHT).get(0)); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesTheHeavenFlash(GameTestHelper h) { carried(h, MagicAttributes.LIGHT, zoneSpells(MagicAttributes.LIGHT).get(1)); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesTheDarkSlash(GameTestHelper h) { carried(h, MagicAttributes.DARK, "dark_cloaked_slash"); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesTheDeathThrust(GameTestHelper h) { carried(h, MagicAttributes.DARK, "death_thrust"); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesTheKingsFinger(GameTestHelper h) { carried(h, MagicAttributes.GRAVITY, zoneSpells(MagicAttributes.GRAVITY).get(0)); }

    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 60)
    public static void zoneCarriesTheSingularity(GameTestHelper h) { carried(h, MagicAttributes.GRAVITY, zoneSpells(MagicAttributes.GRAVITY).get(1)); }

    /** Cible en l'air a treize blocs : hors zone le sort part de la main ; dans la zone, il nait devant elle et la touche. */
    private static void carried(GameTestHelper h, MagicAttribute magic, String id) {
        Mage mage = mage(h, magic, 4.5, 1.5);
        mage.learn(StoryUnlock.MANA_ZONE);
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 13, 6));
        Vec3 high = h.absoluteVec(new Vec3(4.5, 13, 6.5));
        cow.setNoGravity(true);
        cow.moveTo(high.x, high.y, high.z, 0, 0);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        cow.setHealth(500);
        Vec3 aim = cow.getBoundingBox().getCenter(), hand = mage.getEyePosition(), stood = mage.position();
        mage.lookAt(EntityAnchorArgument.Anchor.EYES, aim);
        h.assertTrue(ManaZone.origin(mage, id, hand, aim, 3) == hand && !ManaZone.carries(mage, id), "Outside the zone a spell leaves the hand");
        h.assertTrue(ManaZone.open(mage), "The zone opens");
        h.assertTrue(ManaZone.lastOrigin(mage) == null, "Nothing has left the zone yet");
        ManaData data = mage.data();
        data.setStoredTime(100);
        Spell spell = magic.spells().stream().filter(known -> known.id().equals(id)).findFirst().orElseThrow();
        h.assertTrue(spell.cast(mage, new SpellContext(data, 1, data.level())), id + " must be cast");
        // La cible ne recule pas : les premiers tirs d'une salve la pousseraient hors du point mesure.
        h.onEachTick(() -> { if (cow.isAlive()) cow.moveTo(high.x, high.y, high.z, 0, 0); });
        h.runAfterDelay(45, () -> {
            Vec3 origin = ManaZone.lastOrigin(mage);
            h.assertTrue(origin != null, id + " must leave from the aimed point");
            h.assertTrue(origin.distanceTo(aim) < 7.5 && origin.distanceTo(hand) > 5,
                    id + " starts " + origin.distanceTo(aim) + " blocks from its target and " + origin.distanceTo(hand) + " from the hand");
            h.assertTrue(cow.getHealth() < cow.getMaxHealth(), id + " must hit its target");
            h.assertTrue(mage.position().distanceTo(stood) < 1, id + " does not move its caster");
            done(h, mage, cow);
        });
    }

    /** Un sort nait devant un mur, jamais derriere ; et jamais au-dela du rayon de la zone. */
    @GameTest(template = "platform", batch = SPELLS, timeoutTicks = 20)
    public static void zoneNeverCarriesASpellThroughAWall(GameTestHelper h) {
        Mage mage = mage(h, MagicAttributes.GRAVITY, 4.5, .5);
        mage.learn(StoryUnlock.MANA_ZONE);
        h.assertTrue(ManaZone.open(mage), "The zone opens");
        String id = zoneSpells(MagicAttributes.GRAVITY).get(0);
        Vec3 hand = mage.getEyePosition(), up = hand.add(0, 60, 0);
        Vec3 far = ManaZone.origin(mage, id, hand, up, 4);
        h.assertTrue(near(far.distanceTo(hand), ManaZone.radius()), "The zone's radius bounds the start, at " + far.distanceTo(hand));
        for (int x = 3; x <= 5; x++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, 5), Blocks.OBSIDIAN);
        Vec3 behind = h.absoluteVec(new Vec3(4.5, 3.6, 14.5));
        Vec3 origin = ManaZone.origin(mage, id, hand, behind, 4);
        h.assertTrue(origin.distanceTo(hand) < 4.6, "A wall keeps the spell on the caster's side, at " + origin.distanceTo(hand));
        h.assertTrue(ManaZone.origin(mage, "crushing", hand, up, 4) == hand, "Only the declared spells are carried");
        done(h, mage);
    }

    // ---------------------------------------------------------------- PNJ

    /** Meme regle pour tous : a partir de la puissance d'un Capitaine, un PNJ a la Peau et la Zone. */
    @GameTest(template = "platform", batch = RULES, timeoutTicks = 20)
    public static void captainsAndAboveMasterBothManaArts(GameTestHelper h) {
        RpgNpcEntity yami = h.spawnWithNoFreeWill(ModEntities.YAMI.get(), new BlockPos(2, 2, 2));
        RpgNpcEntity lucifero = h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), new BlockPos(6, 2, 6));
        RpgNpcEntity knight = h.spawnWithNoFreeWill(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(2, 2, 6));
        for (RpgNpcEntity npc : List.of(yami, lucifero, knight)) NpcEndurance.enableForTest(npc);
        for (StoryUnlock art : StoryUnlock.values()) {
            h.assertTrue(ManaArts.masters(yami, art) && ManaArts.masters(lucifero, art), "A captain and a devil master " + art);
            h.assertFalse(ManaArts.masters(knight, art), "A knight does not master " + art);
        }
        float mana = ManaArts.mana(yami);
        h.assertTrue(near(ManaSkin.absorb(yami, yami.damageSources().magic(), 10), 8) && near(ManaArts.mana(yami), mana - 2),
                "A captain's skin follows the player's rule");
        yami.setTarget(lucifero);
        yami.tickCount = 100;
        ManaZone.tickNpc(yami);
        h.assertTrue(ManaZone.active(yami) && near(ManaArts.mana(yami), mana - 2 - ManaZone.cost(yami)), "Facing a foe, a captain opens its zone");
        h.assertTrue(near(SpellUtil.powerFactor(yami), BCConfig.MANA_ZONE_POWER.get()), "With the player's bonus");
        yami.setTarget(null);
        ManaZone.tickNpc(yami);
        h.assertTrue(!ManaZone.active(yami) && ManaZone.cooldown(yami) == BCConfig.MANA_ZONE_COOLDOWN.get(),
                "Without a foe it closes, and recharges");
        yami.setTarget(lucifero);
        ManaZone.tickNpc(yami);
        h.assertTrue(!ManaZone.active(yami), "The recharge holds for an NPC too");
        done(h, yami, lucifero, knight);
    }
}
