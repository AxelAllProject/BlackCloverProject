package com.blackclover.mod.item;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.network.BCNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Grimoire : porte un attribut magique (tag "Attribute") et, une fois recu, le proprietaire (tag "Owner").
 * Clic droit avec un grimoire non lie : il choisit le joueur et lui donne son attribut.
 * Pour lancer des sorts, le joueur doit avoir son grimoire dans l'inventaire.
 */
public class GrimoireItem extends Item implements software.bernie.geckolib.animatable.GeoItem {
    public static final String TAG_ATTRIBUTE = "Attribute";
    public static final String TAG_OWNER = "Owner";
    public static final String TAG_OWNER_NAME = "OwnerName";

    private final software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache cache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    public GrimoireItem(Properties props) {
        super(props.stacksTo(1).rarity(Rarity.EPIC).fireResistant());
        software.bernie.geckolib.animatable.SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    /** Rendu 3D de l'objet avec le modele Blockbench du grimoire. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = com.blackclover.mod.client.render.ClientRenderers.grimoireItemRenderer();
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new software.bernie.geckolib.core.animation.AnimationController<>(this, "main", 0,
                state -> state.setAndContinue(software.bernie.geckolib.core.animation.RawAnimation.begin().thenLoop("animation.idle"))));
    }

    @Override
    public software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public static ItemStack create(MagicAttribute attribute) {
        ItemStack stack = new ItemStack(ModItems.GRIMOIRE.get());
        stack.getOrCreateTag().putString(TAG_ATTRIBUTE, attribute.id().toString());
        return stack;
    }

    public static ItemStack createBound(MagicAttribute attribute, ServerPlayer owner) {
        ItemStack stack = create(attribute);
        bind(stack, owner);
        return stack;
    }

    private static void bind(ItemStack stack, ServerPlayer player) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putUUID(TAG_OWNER, player.getUUID());
        tag.putString(TAG_OWNER_NAME, player.getGameProfile().getName());
    }

    /** Rewrites the held item in place and refuses an item bound to another player. */
    public static boolean rebindHeld(ServerPlayer player, MagicAttribute attribute) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GrimoireItem)) return false;
        UUID owner = ownerOf(stack);
        if (owner != null && !owner.equals(player.getUUID())) return false;
        stack.getOrCreateTag().putString(TAG_ATTRIBUTE, attribute.id().toString());
        bind(stack, player);
        player.getInventory().setChanged();
        return true;
    }

    @Nullable
    public static MagicAttribute attributeOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_ATTRIBUTE)) return null;
        return MagicAttributes.get(ResourceLocation.tryParse(tag.getString(TAG_ATTRIBUTE)));
    }

    @Nullable
    public static UUID ownerOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
    }

    /** Le joueur a-t-il dans son inventaire un grimoire de cet attribut qui lui appartient (ou non lie) ? */
    public static boolean hasOwnGrimoire(Player player, ResourceLocation attributeId) {
        if (attributeId == null) return false;
        for (ItemStack stack : player.getInventory().items) if (matches(stack, player, attributeId)) return true;
        for (ItemStack stack : player.getInventory().offhand) if (matches(stack, player, attributeId)) return true;
        return false;
    }

    private static boolean matches(ItemStack stack, Player player, ResourceLocation attributeId) {
        if (!(stack.getItem() instanceof GrimoireItem)) return false;
        MagicAttribute attr = attributeOf(stack);
        if (attr == null || !attr.id().equals(attributeId)) return false;
        UUID owner = ownerOf(stack);
        return owner == null || owner.equals(player.getUUID());
    }

    /** Lame que ce grimoire materialise, ou null. */
    @Nullable
    private static Item materializedBlade(MagicAttribute attribute) {
        if (attribute == MagicAttributes.LIGHT) return ModItems.LIGHT_SWORD.get();
        return attribute == MagicAttributes.DARK ? ModItems.YAMI_KATANA.get() : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        MagicAttribute attr = attributeOf(stack);
        if (attr == null) {
            sp.displayClientMessage(Component.translatable("message.blackclover.blank_grimoire").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }
        UUID owner = ownerOf(stack);
        if (owner != null && !owner.equals(sp.getUUID())) {
            sp.displayClientMessage(Component.translatable("message.blackclover.not_your_grimoire").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        ManaData data = ManaCapability.get(sp).orElse(null);
        if (data == null) return InteractionResultHolder.fail(stack);

        if (attr.id().equals(data.attributeId()) && owner != null) {
            Item blade = materializedBlade(attr);
            if (blade != null && sp.isShiftKeyDown() && hand == InteractionHand.OFF_HAND
                    && sp.getMainHandItem().isEmpty() && !data.isCharging() && !sp.getCooldowns().isOnCooldown(this)) {
                if (sp.getInventory().contains(new ItemStack(blade))) return InteractionResultHolder.pass(stack);
                if (!sp.isCreative() && data.mana() < 18) return InteractionResultHolder.fail(stack);
                if (!sp.isCreative()) {
                    data.addMana(-18);
                    com.blackclover.mod.rpg.RpgProgression.manaSpent(sp, data, 18);
                }
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(blade));
                sp.getCooldowns().addCooldown(this, 60);
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.pass(stack);
        }
        if (data.attributeId() != null && !attr.id().equals(data.attributeId())) {
            sp.displayClientMessage(Component.translatable("message.blackclover.already_chosen", data.attribute() != null
                    ? data.attribute().displayName() : Component.literal(data.attributeId().toString())).withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        // Le grimoire choisit son porteur
        bind(stack, sp);
        data.setAttribute(attr.id());
        data.setMana(data.maxMana());
        BCNetwork.syncMana(sp, data);
        sp.displayClientMessage(Component.translatable("message.blackclover.grimoire_received", attr.displayName())
                .withStyle(s -> s.withColor(attr.color()).withBold(true)), false);
        level.playSound(null, sp.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1f, 0.8f);
        level.playSound(null, sp.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.4f, 1.4f);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        MagicAttribute attr = attributeOf(stack);
        if (attr == null) return Component.translatable("item.blackclover.grimoire.blank");
        return Component.translatable("item.blackclover.grimoire.attribute", attr.displayName())
                .withStyle(s -> s.withColor(attr.color()));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        MagicAttribute attr = attributeOf(stack);
        if (attr == null) return;
        tooltip.add(Component.translatable("tooltip.blackclover.leaves", attr.leaves()).withStyle(ChatFormatting.GRAY));
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_OWNER_NAME)) {
            tooltip.add(Component.translatable("tooltip.blackclover.owner", tag.getString(TAG_OWNER_NAME)).withStyle(ChatFormatting.DARK_PURPLE));
        } else {
            tooltip.add(Component.translatable("tooltip.blackclover.unbound").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        tooltip.add(Component.translatable("tooltip.blackclover.spells", attr.spells().size()).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return ownerOf(stack) != null;
    }
}
