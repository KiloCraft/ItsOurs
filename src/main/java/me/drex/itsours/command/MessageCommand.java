package me.drex.itsours.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import me.drex.itsours.ItsOurs;
import me.drex.itsours.claim.AbstractClaim;
import me.drex.itsours.claim.flags.Flags;
import me.drex.itsours.claim.flags.util.Modify;
import me.drex.itsours.command.argument.ClaimArgument;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionLevel;

import java.util.List;
import java.util.Map;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class MessageCommand extends AbstractCommand {

    public static final MessageCommand INSTANCE = new MessageCommand();

    private static final String RESET = "reset";
    private static final RequiredArgumentBuilder<CommandSourceStack, String> MESSAGE_ARGUMENT = argument("message", StringArgument.greedyString()).suggests(SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(List.of(RESET), builder)));

    private MessageCommand() {
        super("message");
    }

    @Override
    protected void register(LiteralArgumentBuilder<CommandSourceStack> literal) {
        literal.then(
            ClaimArgument.ownClaims()
                .then(
                    literal("enter")
                        .then(
                            MESSAGE_ARGUMENT
                                .executes(ctx -> execute(ctx.getSource(), ClaimArgument.getClaim(ctx), StringArgument.getString(ctx, "message"), true))
                        )
                )
                .then(
                    literal("leave")
                        .then(
                            MESSAGE_ARGUMENT
                                .executes(ctx -> execute(ctx.getSource(), ClaimArgument.getClaim(ctx), StringArgument.getString(ctx, "message"), false))
                        )

                )
        ).requires(PermissionPredicates.require(ItsOurs.id("message"), PermissionLevel.GAMEMASTERS));
    }

    private int execute(CommandSourceStack src, AbstractClaim claim, String message, boolean enter) throws CommandSyntaxException {
        validateAction(src, claim, Flags.MODIFY, Modify.MESSAGE.node());
        boolean reset = message.equals(RESET);
        if (reset) message = null;
        if (enter) {
            claim.setEnterMessage(message);
        } else {
            claim.setLeaveMessage(message);
        }
        String id = enter ? "enter" : "leave";
        if (reset) {
            src.sendSuccess(() -> localized(String.format("text.itsours.commands.message.%s.reset", id)), false);
            return 0;
        } else {
            String finalMessage = message;
            src.sendSuccess(() -> localized(String.format("text.itsours.commands.message.%s", id), Map.of("message", Component.literal(finalMessage))), false);
            return 1;
        }
    }
}
