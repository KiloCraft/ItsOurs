package me.drex.itsours.command.argument;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import me.drex.itsours.claim.flags.Flag;
import me.drex.itsours.claim.flags.Flags;
import me.drex.itsours.claim.flags.node.ChildNode;
import me.drex.itsours.claim.flags.node.Node;
import me.drex.itsours.claim.flags.node.RootNode;
import me.drex.itsours.claim.flags.util.InvalidFlagException;
import me.drex.itsours.claim.flags.util.Value;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;

import java.util.*;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.network.chat.Component.literal;
import static net.minecraft.resources.Identifier.NAMESPACE_SEPARATOR;

public class FlagArgument {

    public static final DynamicCommandExceptionType UNKNOWN_FLAG = new DynamicCommandExceptionType(input -> localized("text.itsours.argument.flags.unknown", Map.of("input", literal(input.toString()))));
    public static final DynamicCommandExceptionType UNKNOWN_VALUE = new DynamicCommandExceptionType(input -> localized("text.itsours.argument.value.invalid", Map.of("input", literal(input.toString()))));
    public static final CommandSyntaxException FORBIDDEN = new SimpleCommandExceptionType(localized("text.itsours.argument.flags.forbidden")).create();
    public static final SuggestionProvider<CommandSourceStack> PLAYER_FLAG_PROVIDER = SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(generateCandidates(Flags.PLAYER, builder.getRemaining()), builder));
    public static final SuggestionProvider<CommandSourceStack> FLAG_PROVIDER = SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(generateCandidates(Flags.GLOBAL, builder.getRemaining()), builder));
    public static final SuggestionProvider<CommandSourceStack> VALUE_PROVIDER = SuggestionProviders.serverOnly((server, source, builder) -> SuggestionContext.suggest(Arrays.stream(Value.values()).map(value -> value.literal), builder));

    public static RequiredArgumentBuilder<CommandSourceStack, String> playerFlag() {
        return playerFlag("player_flag");
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> flag() {
        return flag("flag");
    }

    public static Flag getPlayerFlag(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return getPlayerFlag(ctx, "player_flag");
    }

    public static Flag getPlayerFlag(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        return getPlayerFlag(ctx, name, Flags.PLAYER);
    }

    public static Flag getFlag(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return getFlag(ctx, "flag");
    }

    public static Flag getFlag(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        return getPlayerFlag(ctx, name, Flags.GLOBAL);
    }

    private static Flag getPlayerFlag(CommandContext<CommandSourceStack> ctx, String name, RootNode rootNode) throws CommandSyntaxException {
        String string = StringArgument.getString(ctx, name).replace('+', NAMESPACE_SEPARATOR);
        try {
            return Flag.valueOf(rootNode, string);
        } catch (InvalidFlagException e) {
            throw UNKNOWN_FLAG.create(string);
        }
    }

    public static Value getValue(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return getValue(ctx, "value");
    }

    public static Value getValue(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        String string = StringArgument.getString(ctx, name);
        Optional<Value> optional = Arrays.stream(Value.values()).filter(value -> value.literal.equals(string)).findFirst();
        return optional.orElseThrow(() -> UNKNOWN_VALUE.create(string));
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> playerFlag(String name) {
        return argument(name, StringArgument.string()).suggests(PLAYER_FLAG_PROVIDER);
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> flag(String name) {
        return argument(name, StringArgument.string()).suggests(FLAG_PROVIDER);
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> value() {
        return value("value");
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> value(String name) {
        return argument(name, StringArgument.word()).suggests(VALUE_PROVIDER);
    }

    private static List<String> generateCandidates(final RootNode rootNode, final String input) {
        final List<String> candidates = new ArrayList<>();
        for (ChildNode childNode : rootNode.getNodes()) {
            addSubNodes(childNode, childNode.getId(), input, candidates);
        }
        return candidates;
    }

    private static void addSubNodes(final Node node, String currentId, final String input, final List<String> result) {
        // We need to replace ':' with '+', because it's the only character
        // that is not valid in identifiers, but can be parsed by StringArgument.word()
        currentId = currentId.replace(NAMESPACE_SEPARATOR, '+');
        result.add(currentId);
        for (ChildNode childNode : node.getNodes()) {
            if (input.startsWith(currentId)) {
                addSubNodes(childNode, currentId + "." + childNode.getId(), input, result);
            }
        }
    }

}
