package com.blackclover.mod.command;

import com.blackclover.mod.anim.PhysicalAnimationLibrary;
import com.blackclover.mod.anim.PhysicalAnimations;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /blackclover anim <joueur> <slot>} : joue un clip de la bibliothèque physique.
 *
 * <p>Outil de vérification du prototype. Le moteur de combat n'est pas sollicité : la commande
 * ne fait que poser le clip lié à l'emplacement, sans dégâts, sans recharge et sans déplacement.
 */
final class AnimCommand {
    private static final DynamicCommandExceptionType UNBOUND =
            new DynamicCommandExceptionType(slot -> Component.literal("Aucun clip lié à " + slot));
    private static final SuggestionProvider<CommandSourceStack> SLOTS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(PhysicalAnimationLibrary.boundSlots(), builder);

    private AnimCommand() {}

    static ArgumentBuilder<CommandSourceStack, LiteralArgumentBuilder<CommandSourceStack>> node() {
        return Commands.literal("anim")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("slot", StringArgumentType.string()).suggests(SLOTS)
                                .executes(AnimCommand::play)));
    }

    private static int play(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String slot = StringArgumentType.getString(ctx, "slot");
        for (CombatStyle style : CombatStyle.values()) {
            for (int index = 0; index < CombatAction.animationSlots(); index++) {
                if (!slot.equals(style.id() + "." + CombatAction.animation(style, index))) continue;
                if (!PhysicalAnimations.play(player, style, index)) throw UNBOUND.create(slot);
                int ticks = PhysicalAnimationLibrary.ticks(style, index);
                ctx.getSource().sendSuccess(() -> Component.literal(
                        "Lecture de " + slot + " sur " + player.getGameProfile().getName() + " (" + ticks + " ticks)"), true);
                return 1;
            }
        }
        throw UNBOUND.create(slot);
    }
}
