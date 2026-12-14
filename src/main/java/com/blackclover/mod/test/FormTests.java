package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.form.Form;
import com.blackclover.mod.form.Forms;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.network.FormPacket;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Systeme de formes : entree, verrou, modificateurs, terme, mort, changement de monde, reconnexion, recharge. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class FormTests {
    private static final String BATCH = "forms";

    /** Forme d'essai, jamais declaree : le jeu ne la connait pas. */
    private static Form form(String id, int duration, int cooldown, StoryUnlock unlock, List<Forms.End> ends) {
        return Form.builder("test_" + id).duration(duration).cooldown(cooldown).power(1.5f).damageTaken(.5f).unlock(unlock)
                .magic(MagicAttributes.DARK.id()).modifier(Attributes.MAX_HEALTH, 10, Operation.ADDITION)
                .behavior(new Form.Behavior() {
                    @Override public void end(LivingEntity entity, Forms.End reason) { ends.add(reason); }
                }).build();
    }

    private FormTests() {}

    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level, UUID id) {
            super(level, new GameProfile(id, "FormTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }
    }

    private static Mage mage(GameTestHelper h, UUID id) {
        Mage mage = new Mage(h.getLevel(), id);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The mage must be tracked");
        mage.data().setAttribute(MagicAttributes.DARK.id());
        return mage;
    }

    private static boolean near(double value, double expected) { return Math.abs(value - expected) < .01; }

    private static void finish(GameTestHelper h, LivingEntity entity) {
        Forms.exit(entity);
        entity.discard();
        h.succeed();
    }

    /** Une forme verrouillee ne change rien ; ouverte, elle porte ses modificateurs, puis les rend. */
    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 20)
    public static void formsWaitForTheStoryThenCarryTheirModifiers(GameTestHelper h) {
        Mage mage = mage(h, UUID.randomUUID());
        List<Forms.End> ends = new ArrayList<>();
        Form form = form("locked", 200, 60, StoryUnlock.MANA_ZONE, ends);
        float health = mage.getMaxHealth();
        h.assertTrue(!Forms.enter(mage, form) && Forms.active(mage) == null && mage.getMaxHealth() == health, "Locked: nothing happens");
        mage.data().rpg().grant(StoryUnlock.MANA_ZONE);
        float power = SpellUtil.powerFactor(mage);
        h.assertTrue(Forms.enter(mage, form) && Forms.is(mage, form) && Forms.remaining(mage) == 200, "Unlocked: the form is taken");
        h.assertTrue(!Forms.enter(mage, form), "Taking the same form again does nothing");
        h.assertTrue(near(mage.getMaxHealth(), health + 10) && near(SpellUtil.powerFactor(mage), power * 1.5), "It carries its modifiers");
        mage.setHealth(mage.getMaxHealth());
        float taken = lose(mage, 8);
        Forms.exit(mage);
        h.assertTrue(near(mage.getMaxHealth(), health) && mage.getHealth() <= health && near(SpellUtil.powerFactor(mage), power),
                "Leaving it gives the body back");
        mage.setHealth(mage.getMaxHealth());
        h.assertTrue(near(lose(mage, 8), taken * 2), "The form halved the damage, took " + taken);
        h.assertTrue(ends.equals(List.of(Forms.End.LEFT)) && Forms.cooldown(mage, form) == 60 && !Forms.enter(mage, form),
                "Its cooldown starts when it ends: " + ends);
        finish(h, mage);
    }

    private static float lose(LivingEntity entity, float damage) {
        float before = entity.getHealth();
        entity.invulnerableTime = 0;
        entity.hurt(entity.damageSources().magic(), damage);
        return before - entity.getHealth();
    }

    /** A son terme, une forme rend la main seule, pour un joueur comme pour un PNJ que l'histoire ne retient pas. */
    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 40)
    public static void formsExpireOnPlayersAndMobs(GameTestHelper h) {
        Mage mage = mage(h, UUID.randomUUID());
        Mob mob = h.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(2, 2, 2));
        List<Forms.End> ends = new ArrayList<>();
        Form form = form("timed", 10, 0, null, ends), locked = form("mob", 10, 0, StoryUnlock.MANA_ZONE, ends);
        h.assertTrue(Forms.enter(mage, form) && Forms.enter(mob, locked), "Both take their form");
        h.runAfterDelay(5, () -> h.assertTrue(Forms.is(mage, form) && Forms.remaining(mage) > 0 && Forms.remaining(mage) <= 6,
                "Half way, the form holds: " + Forms.remaining(mage)));
        h.runAfterDelay(14, () -> {
            h.assertTrue(Forms.active(mage) == null && Forms.active(mob) == null
                    && ends.equals(List.of(Forms.End.EXPIRED, Forms.End.EXPIRED)), "Both end at their term: " + ends);
            mob.discard();
            finish(h, mage);
        });
    }

    /** Une forme en remplace une autre ; changer de magie la retire ; la mort aussi. */
    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 40)
    public static void formsEndWithTheirMagicAndWithDeath(GameTestHelper h) {
        Mage mage = mage(h, UUID.randomUUID());
        List<Forms.End> ends = new ArrayList<>();
        Form first = form("first", 0, 0, null, ends), second = form("second", 0, 0, null, ends);
        float health = mage.getMaxHealth();
        h.assertTrue(Forms.enter(mage, first) && Forms.remaining(mage) == -1 && Forms.enter(mage, second) && Forms.is(mage, second)
                && near(mage.getMaxHealth(), health + 10), "The second replaces the first");
        mage.data().setAttribute(MagicAttributes.TIME.id());
        h.runAfterDelay(3, () -> {
            h.assertTrue(Forms.active(mage) == null, "Another magic does not keep the form");
            mage.data().setAttribute(MagicAttributes.DARK.id());
            h.assertTrue(Forms.enter(mage, first), "Back to his magic");
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(mage, mage.damageSources().generic()));
            h.assertTrue(Forms.active(mage) == null && ends.equals(List.of(Forms.End.REPLACED, Forms.End.LOST, Forms.End.DEATH)),
                    "Death ends it: " + ends);
            finish(h, mage);
        });
    }

    /** Changer de dimension ou se reconnecter rend le corps de base, sans effacer la recharge. */
    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 20)
    public static void formsDoNotSurviveADimensionOrAReconnection(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        Mage mage = mage(h, id);
        List<Forms.End> ends = new ArrayList<>();
        Form form = form("travel", 400, 0, null, ends), slow = form("slow", 400, 100, null, ends);
        Forms.enter(mage, form);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(mage, Level.OVERWORLD, Level.NETHER));
        h.assertTrue(Forms.active(mage) == null, "Another world, the base body");
        float health = mage.getMaxHealth();
        Forms.enter(mage, slow);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(mage));
        mage.discard();
        Mage back = mage(h, id);
        h.assertTrue(Forms.active(back) == null && near(back.getMaxHealth(), health), "Reconnected in the base body");
        h.assertTrue(Forms.cooldown(back, slow) > 90 && !Forms.enter(back, slow), "Reconnecting recharges nothing");
        h.assertTrue(ends.equals(List.of(Forms.End.LOST, Forms.End.LOST)), "Both were lost: " + ends);
        finish(h, back);
    }

    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 20)
    public static void formPacketRoundTripsAndUnlocksNameTheirMagic(GameTestHelper h) {
        for (FormPacket packet : List.of(new FormPacket(12, new ResourceLocation("blackclover", "any"), 340), new FormPacket(3, null, 0))) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            packet.encode(buffer);
            h.assertTrue(new FormPacket(buffer).equals(packet) && buffer.readableBytes() == 0, "Form packet round trip");
        }
        h.assertTrue(StoryUnlock.MANA_SKIN.concerns(null) && StoryUnlock.MANA_ZONE.concerns(MagicAttributes.DARK.id()),
                "Common abilities concern everyone");
        h.succeed();
    }
}
