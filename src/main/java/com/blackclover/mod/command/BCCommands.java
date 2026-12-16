package com.blackclover.mod.command;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.GrimoireFamiliars;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.StoryLine;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * /blackclover grimoire <joueur> <attribut>  : donne un grimoire (non lie)
 * /blackclover attribute <joueur> <attribut> : attribue directement l'attribut
 * /blackclover rebind <joueur> <attribut>    : convertit le grimoire tenu et change l'attribut
 * /blackclover reset <joueur>                : retire l'attribut
 * /blackclover mana <joueur>                 : remplit le mana et le temps stocke, remet les recharges a zero
 * /blackclover level <joueur> <niveau>
 * /blackclover rank <joueur> <rang>          : fixe le rang sans exploits (test, ex. wizard_king)
 * /blackclover fame <joueur> <quantite>      : ajoute de la renommee (test)
 * /blackclover chapter <joueur>             : termine le chapitre d'histoire en cours (test)
 * /blackclover unlock <joueur> <capacite>    : accorde une capacite de l'histoire (test), effacee par reset
 * /blackclover anim <joueur> <slot>          : joue un clip de la bibliotheque physique (test)
 */
public final class BCCommands {
    private static final SimpleCommandExceptionType UNKNOWN = new SimpleCommandExceptionType(
            Component.translatable("command.blackclover.unknown_attribute"));
    private static final SimpleCommandExceptionType HELD_GRIMOIRE = new SimpleCommandExceptionType(
            Component.translatable("command.blackclover.rebind_held"));
    private static final SuggestionProvider<CommandSourceStack> ATTRIBUTES = (ctx, b) ->
            SharedSuggestionProvider.suggestResource(MagicAttributes.all().stream()
                    .filter(MagicAttribute::offeredToPlayers).map(MagicAttribute::id), b);
    private static final SimpleCommandExceptionType UNKNOWN_RANK = new SimpleCommandExceptionType(
            Component.translatable("command.blackclover.unknown_rank"));
    private static final SimpleCommandExceptionType NO_CHAPTER = new SimpleCommandExceptionType(
            Component.translatable("command.blackclover.no_chapter"));
    private static final SuggestionProvider<CommandSourceStack> RANKS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Arrays.stream(RpgRank.values()).map(RpgRank::id), b);

    private static final SimpleCommandExceptionType UNKNOWN_UNLOCK = new SimpleCommandExceptionType(
            Component.translatable("command.blackclover.unknown_unlock"));
    private static final SuggestionProvider<CommandSourceStack> UNLOCKS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Arrays.stream(StoryUnlock.values()).map(StoryUnlock::id), b);

    private BCCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("blackclover").requires(s -> s.hasPermission(2))
                .then(Commands.literal("grimoire").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("attribute", ResourceLocationArgument.id()).suggests(ATTRIBUTES)
                                .executes(ctx -> {
                                    ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                                    MagicAttribute attr = attribute(ctx);
                                    if (!p.getInventory().add(GrimoireItem.create(attr))) p.drop(GrimoireItem.create(attr), false);
                                    ctx.getSource().sendSuccess(() -> Component.translatable("command.blackclover.grimoire_given", attr.displayName(), p.getDisplayName()), true);
                                    return 1;
                                }))))
                .then(Commands.literal("attribute").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("attribute", ResourceLocationArgument.id()).suggests(ATTRIBUTES)
                                .executes(ctx -> {
                                    MagicAttribute attr = attribute(ctx);
                                    return edit(ctx, d2 -> { d2.setAttribute(attr.id()); d2.setMana(d2.maxMana()); });
                                }))))
                .then(Commands.literal("rebind").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("attribute", ResourceLocationArgument.id()).suggests(ATTRIBUTES)
                                .executes(BCCommands::rebind))))
                .then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> edit(ctx, d2 -> { d2.setAttribute(null); d2.rpg().clearGrants(); }))))
                .then(Commands.literal("mana").then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> edit(ctx, d2 -> {
                            d2.setMana(d2.maxMana());
                            d2.setStoredTime(ManaData.MAX_STORED_TIME);
                            d2.clearCooldowns();
                        }))))
                .then(Commands.literal("level").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, ManaData.MAX_LEVEL))
                                .executes(ctx -> {
                                    int lvl = IntegerArgumentType.getInteger(ctx, "level");
                                    return edit(ctx, d2 -> { d2.setLevel(lvl); d2.setMana(d2.maxMana()); });
                                }))))
                .then(Commands.literal("rank").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("rank", StringArgumentType.word()).suggests(RANKS)
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "rank");
                                    RpgRank rank = Arrays.stream(RpgRank.values()).filter(r -> r.id().equals(id))
                                            .findFirst().orElseThrow(UNKNOWN_RANK::create);
                                    ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                                    return edit(ctx, d2 -> RpgProgression.forceRank(p, d2, rank));
                                }))))
                .then(Commands.literal("fame").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 100_000))
                                .executes(ctx -> edit(ctx, d2 -> d2.rpg().grantFame(IntegerArgumentType.getInteger(ctx, "amount")))))))
                .then(Commands.literal("chapter").then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> {
                            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                            ManaData data = ManaCapability.get(p).orElse(null);
                            if (data == null || !StoryLine.completeCurrent(p, data)) throw NO_CHAPTER.create();
                            return edit(ctx, d2 -> {});
                        })))
                // Attaque de la capitale : la lancer sans attendre, ou l'arreter (essais, serveurs).
                .then(Commands.literal("capital").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.literal("start").executes(ctx -> {
                            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                            if (!com.blackclover.mod.rpg.CapitalAttack.command(p, true)) throw NO_CHAPTER.create();
                            return 1;
                        }))
                        .then(Commands.literal("stop").executes(ctx -> {
                            ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                            return com.blackclover.mod.rpg.CapitalAttack.command(p, false) ? 1 : 0;
                        }))))
                .then(Commands.literal("unlock").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("unlock", StringArgumentType.word()).suggests(UNLOCKS)
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "unlock");
                                    StoryUnlock unlock = Arrays.stream(StoryUnlock.values()).filter(u -> u.id().equals(id))
                                            .findFirst().orElseThrow(UNKNOWN_UNLOCK::create);
                                    return edit(ctx, d2 -> d2.rpg().grant(unlock));
                                }))))
                .then(AnimCommand.node()));
    }

    private static MagicAttribute attribute(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "attribute");
        MagicAttribute attr = MagicAttributes.get(id);
        if (attr == null || !attr.offeredToPlayers()) throw UNKNOWN.create();
        return attr;
    }

    private static int rebind(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        MagicAttribute replacement = attribute(ctx);
        ManaData data = ManaCapability.get(player).orElse(null);
        if (data == null) return 0;
        if (!GrimoireItem.rebindHeld(player, replacement)) throw HELD_GRIMOIRE.create();
        MagicAttribute previous = data.attribute();
        if (previous != replacement) {
            if (previous != null) previous.onUnequipped(player);
            data.rebindAttribute(replacement.id());
        }
        BCNetwork.syncMana(player, data);
        GrimoireFamiliars.remove(player);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.blackclover.rebound",
                player.getDisplayName(), replacement.displayName()), true);
        return 1;
    }

    private static int edit(CommandContext<CommandSourceStack> ctx, Consumer<ManaData> action) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
        ManaData data = ManaCapability.get(p).orElse(null);
        if (data == null) return 0;
        action.accept(data);
        BCNetwork.syncMana(p, data);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.blackclover.done", p.getDisplayName()), true);
        return 1;
    }
}
