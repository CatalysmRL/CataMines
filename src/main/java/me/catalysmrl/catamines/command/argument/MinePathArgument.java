package me.catalysmrl.catamines.command.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import io.papermc.paper.command.brigadier.argument.resolvers.PlayerProfileListResolver;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.utils.message.Message;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * A new {@code mine[:region[:composition]]} path for {@code /cm create}. Returns the path split into its
 * segments. Suggests existing mines and regions as {@code mine:} / {@code mine:region:} prefixes.
 */
public final class MinePathArgument implements CustomArgumentType<String[], PlayerProfileListResolver> {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]+");

    private final CataMines plugin;

    public MinePathArgument(CataMines plugin) {
        this.plugin = plugin;
    }

    @Override
    public String[] parse(StringReader reader) throws CommandSyntaxException {
        return parse(reader, null);
    }

    @Override
    public <S> String[] parse(StringReader reader, S source) throws CommandSyntaxException {
        int start = reader.getCursor();
        String[] parts = MineTargetArgument.readToken(reader).split(":", -1);
        for (String part : parts) {
            if (parts.length > 3 || !NAME.matcher(part).matches())
                throw CommandErrors.createWithContext(reader, start, CommandErrors.senderOf(source),
                        Message.CREATE_INVALID_NAME);
        }
        return parts;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        String input = builder.getRemaining().toLowerCase(Locale.ROOT);
        plugin.getMineManager().getMines().forEach(mine -> {
            suggest(builder, input, mine.getName() + ":");
            mine.getRegionManager().getChoices()
                    .forEach(region -> suggest(builder, input, mine.getName() + ":" + region.getName() + ":"));
        });
        return builder.buildFuture();
    }

    private static void suggest(SuggestionsBuilder builder, String input, String candidate) {
        if (candidate.toLowerCase(Locale.ROOT).startsWith(input))
            builder.suggest(candidate);
    }

    @Override
    public ArgumentType<PlayerProfileListResolver> getNativeType() {
        return ArgumentTypes.playerProfiles();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("mine", "mine:region", "mine:region:composition");
    }
}
