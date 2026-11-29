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
import me.catalysmrl.catamines.api.mine.CataMine;
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.mine.components.manager.choice.Identifiable;
import me.catalysmrl.catamines.mine.components.region.CataMineRegion;
import me.catalysmrl.catamines.utils.message.Message;
import org.bukkit.command.CommandSender;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static me.catalysmrl.catamines.command.target.CommandTarget.WILDCARD;

/**
 * Parses and suggests {@code mine[:region[:composition]]} targets, with {@code *} wildcards.
 * <p>
 * The client only sees the native type. Brigadier's word/string types reject {@code :} and {@code *},
 * but the game profile type accepts any token without spaces, so the client never flags valid targets.
 * The server does the real parsing and suggesting here.
 */
public final class MineTargetArgument implements CustomArgumentType<CommandTarget, PlayerProfileListResolver> {

    /** How deep a target may go: just the mine, down to a region, or down to a composition. */
    public enum Depth {
        MINE, REGION, COMPOSITION;

        int segments() {
            return ordinal() + 1;
        }
    }

    private final CataMines plugin;
    private final SubCommand command;
    private final Depth depth;
    private final boolean wildcards;

    public MineTargetArgument(CataMines plugin, SubCommand command, Depth depth, boolean wildcards) {
        this.plugin = plugin;
        this.command = command;
        this.depth = depth;
        this.wildcards = wildcards;
    }

    @Override
    public CommandTarget parse(StringReader reader) throws CommandSyntaxException {
        return parse(reader, null);
    }

    @Override
    public <S> CommandTarget parse(StringReader reader, S source) throws CommandSyntaxException {
        CommandSender sender = CommandErrors.senderOf(source);
        int start = reader.getCursor();
        String raw = readToken(reader);
        String[] parts = raw.split(":", -1);

        boolean malformed = parts.length > depth.segments()
                || Stream.of(parts).anyMatch(p -> p.isEmpty() || (!wildcards && p.equals(WILDCARD)));
        if (malformed)
            throw CommandErrors.createWithContext(reader, start, sender, Message.INVALID_TARGET, raw);

        // Named segments below a concrete parent must exist. Below a wildcard they act as a filter.
        if (!parts[0].equals(WILDCARD)) {
            CataMine mine = plugin.getMineManager().getMine(parts[0])
                    .orElseThrow(() -> CommandErrors.createWithContext(reader, start, sender, Message.MINE_NOT_EXISTS));
            if (parts.length > 1 && !parts[1].equals(WILDCARD)) {
                Optional<CataMineRegion> region = mine.getRegionManager().get(parts[1]);
                boolean missing = region.isEmpty() || (parts.length > 2 && !parts[2].equals(WILDCARD)
                        && region.get().getCompositionManager().get(parts[2]).isEmpty());
                if (missing)
                    throw CommandErrors.createWithContext(reader, start, sender, Message.INVALID_TARGET, raw);
            }
        }

        return new CommandTarget(raw, parts[0], parts.length > 1 ? parts[1] : null, parts.length > 2 ? parts[2] : null);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        CommandSender sender = CommandErrors.senderOf(context.getSource());
        String input = builder.getRemaining();
        String[] parts = input.split(":", -1);
        if (parts.length > depth.segments())
            return builder.buildFuture();

        String prefix = input.substring(0, input.lastIndexOf(':') + 1);
        String partial = parts[parts.length - 1].toLowerCase(Locale.ROOT);
        boolean offerWildcard = wildcards && (parts.length > 1 || sender.hasPermission(SubCommand.ADMIN_PERMISSION));

        Collection<String> candidates = switch (parts.length) {
            case 1 -> plugin.getMineManager().getMineList().stream()
                    .filter(name -> command.canUse(sender, name))
                    .toList();
            case 2 -> regionsOf(parts[0]).stream().map(Identifiable::getName).toList();
            default -> regionsOf(parts[0]).stream()
                    .filter(r -> parts[1].equals(WILDCARD) || r.getName().equals(parts[1]))
                    .flatMap(r -> r.getCompositionManager().getChoices().stream())
                    .map(Identifiable::getName)
                    .toList();
        };

        TreeSet<String> sorted = new TreeSet<>(candidates);
        if (offerWildcard)
            builder.suggest(prefix + WILDCARD);
        for (String candidate : sorted) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(partial))
                builder.suggest(prefix + candidate);
        }
        return builder.buildFuture();
    }

    private List<CataMineRegion> regionsOf(String mineSegment) {
        return plugin.getMineManager().getMines().stream()
                .filter(m -> mineSegment.equals(WILDCARD) || m.getName().equals(mineSegment))
                .flatMap(m -> m.getRegionManager().getChoices().stream())
                .toList();
    }

    @Override
    public ArgumentType<PlayerProfileListResolver> getNativeType() {
        return ArgumentTypes.playerProfiles();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("mine", "mine:region", "mine:region:composition", "*", "mine:*");
    }

    /** Reads everything up to the next space, like the client does for the native type. */
    static String readToken(StringReader reader) {
        int start = reader.getCursor();
        while (reader.canRead() && reader.peek() != ' ')
            reader.skip();
        return reader.getString().substring(start, reader.getCursor());
    }
}
