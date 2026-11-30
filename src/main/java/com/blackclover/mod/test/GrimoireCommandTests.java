package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.magic.time.spells.TimeAccelerationSpell;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class GrimoireCommandTests {
    private GrimoireCommandTests() {}

    @GameTest(template = "platform", batch = "grimoire_rebind")
    public static void rebindChangesTheHeldBookAndMagicWithoutRefilling(GameTestHelper h) {
        ServerPlayer mage = player(h);
        var mana = ManaCapability.get(mage).orElseThrow();
        mana.setAttribute(MagicAttributes.TIME.id());
        mana.setMana(37);
        mana.setStoredTime(19);
        var book = GrimoireItem.createBound(MagicAttributes.TIME, mage);
        book.setHoverName(Component.literal("Mon grimoire"));
        mage.setItemInHand(InteractionHand.MAIN_HAND, book);
        long now = h.getLevel().getGameTime();
        mana.cycle(1);
        mana.startCharge(now, mana.selected());
        mana.startCooldown(MagicAttributes.TIME.spell(0), now, 55);
        mana.blockRegenUntil(now + 25);
        var time = TimeState.of(mage.getUUID());
        time.accelerationUntil = now + 40;
        time.resurrectionReadyAt = now + 200;
        var speed = mage.getAttribute(Attributes.ATTACK_SPEED);
        speed.addTransientModifier(new AttributeModifier(TimeAccelerationSpell.ATTACK_SPEED_ID, "test",
                4, AttributeModifier.Operation.ADDITION));

        h.assertTrue(command(mage, 2, "light") == 1, "A command operator can rebind the held grimoire");
        h.assertTrue(mage.getMainHandItem() == book && book.getHoverName().getString().equals("Mon grimoire")
                && mage.getUUID().equals(GrimoireItem.ownerOf(book)), "Rebind must preserve the same stack, name and owner");
        h.assertTrue(mana.attribute() == MagicAttributes.LIGHT && GrimoireItem.attributeOf(book) == MagicAttributes.LIGHT
                && mana.selected() == 0 && !mana.isCharging(), "The book and player must switch together");
        h.assertTrue(mana.mana() == 37 && mana.storedTime() == 19 && mana.regenBlocked(now)
                && mana.cooldownRemaining(MagicAttributes.TIME.spell(0), now) == 55,
                "Rebinding must preserve the existing mana and recharge state");
        h.assertTrue(speed.getModifier(TimeAccelerationSpell.ATTACK_SPEED_ID) == null
                && time.resurrectionReadyAt == now + 200, "The old attack modifier must end and resurrection keep its cooldown");

        h.assertTrue(command(mage, 2, "time") == 1 && mana.attribute() == MagicAttributes.TIME
                && GrimoireItem.attributeOf(book) == MagicAttributes.TIME, "The same book can switch back");
        TimeState.remove(mage.getUUID());
        h.succeed();
    }

    @GameTest(template = "platform", batch = "grimoire_rebind_rights")
    public static void rebindRespectsPermissionAndBookOwnership(GameTestHelper h) {
        ServerPlayer mage = player(h);
        var mana = ManaCapability.get(mage).orElseThrow();
        mana.setAttribute(MagicAttributes.TIME.id());
        var own = GrimoireItem.createBound(MagicAttributes.TIME, mage);
        mage.setItemInHand(InteractionHand.MAIN_HAND, own);
        h.assertTrue(command(mage, 0, "light") == 0 && GrimoireItem.attributeOf(own) == MagicAttributes.TIME,
                "Rebinding requires operator permission");

        var other = player(h);
        var theirs = GrimoireItem.createBound(MagicAttributes.TIME, other);
        mage.setItemInHand(InteractionHand.MAIN_HAND, theirs);
        h.assertTrue(command(mage, 2, "light") == 0 && mana.attribute() == MagicAttributes.TIME
                && GrimoireItem.attributeOf(theirs) == MagicAttributes.TIME
                && other.getUUID().equals(GrimoireItem.ownerOf(theirs)), "Another player's book must stay untouched");
        h.succeed();
    }

    private static int command(ServerPlayer mage, int permission, String magic) {
        return mage.server.getCommands().performPrefixedCommand(mage.createCommandSourceStack()
                .withPermission(permission).withSuppressedOutput(), "blackclover rebind @s blackclover:" + magic);
    }

    private static ServerPlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "GrimoireTest"));
    }
}
