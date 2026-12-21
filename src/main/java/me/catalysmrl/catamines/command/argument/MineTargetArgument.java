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
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.lang.Message;
import org.bukkit.command.CommandSender;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static me.catalysmrl.catamines.command.target.CommandTarget.WILDCARD;

/**
 * Parses and suggests command targets with {@code :} separators and {@code *} wildcards.
 * <p>
 * The client only sees the native type. Brigadier's word/string types reject {@code :} and {@code *},
 * but the game profile type accepts any token without spaces, so the client never flags valid targets.
 * The server does the real parsing and suggesting here.
 */
public final class MineTargetArgument implements CustomArgumentType<CommandTarget, PlayerProfileListResolver> {

    /** What the segments after the mine name refer to. */
    public enum Kind {
        /** {@code mine} */
        MINE,
        /** {@code mine[:region]}: a shape */
        REGION,
        /** {@code mine[:variant]} */
        VARIANT,
        /** {@code mine[:variant[:region]]}: the content of steps, picked by variant and the region they fill */
        STEP;

        int segments() {
            return switch (this) {
                case MINE -> 1;
                case REGION, VARIANT -> 2;
                case STEP -> 3;
            };
        }
    }

    private final MineRegistry registry;
    private final SubCommand command;
    private final Kind kind;
    private final boolean wildcards;

    public MineTargetArgument(MineRegistry registry, SubCommand command, Kind kind, boolean wildcards) {
        this.registry = registry;
        this.command = command;
        this.kind = kind;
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

        boolean malformed = parts.length > kind.segments()
                || Stream.of(parts).anyMatch(p -> p.isEmpty() || (!wildcards && p.equals(WILDCARD)));
        if (malformed)
            throw CommandErrors.createWithContext(reader, start, sender, Message.INVALID_TARGET, raw);

        CommandTarget target = new CommandTarget(raw, parts[0], parts.length > 1 ? parts[1] : null,
                parts.length > 2 ? parts[2] : null);

        // Named segments of a concrete mine must exist. Below a wildcard mine they act as a filter.
        if (!target.isGlobal()) {
            Mine mine = registry.get(target.mine())
                    .orElseThrow(() -> CommandErrors.createWithContext(reader, start, sender, Message.MINE_NOT_EXISTS));
            boolean valid = switch (kind) {
                case MINE -> true;
                case REGION -> isNameOrAll(target.second(), mine.definition().regions().keySet());
                case VARIANT -> isNameOrAll(target.second(), mine.definition().variants().keySet());
                case STEP -> isNameOrAll(target.second(), mine.definition().variants().keySet())
                        && isNameOrAll(CommandTarget.stepRegion(target.third()),
                                stepRegions(mine.definition(), target.second()))
                        && stepNumberExists(mine.definition(), target);
            };
            if (!valid)
                throw CommandErrors.createWithContext(reader, start, sender, Message.INVALID_TARGET, raw);
        }
        return target;
    }

    private static boolean isNameOrAll(String segment, Collection<String> names) {
        return segment == null || segment.equals(WILDCARD) || names.contains(segment);
    }

    /** {@code region#n}: a whole number, and some matching variant has that many steps filling the region. */
    private static boolean stepNumberExists(MineDefinition mine, CommandTarget target) {
        int number = CommandTarget.stepNumber(target.third());
        if (number <= 0)
            return number == 0;
        String region = CommandTarget.stepRegion(target.third());
        return mine.variants().entrySet().stream()
                .filter(e -> CommandTarget.matches(target.second(), e.getKey()))
                .anyMatch(e -> e.getValue().steps().stream()
                        .filter(step -> CommandTarget.matches(region, step.region())).count() >= number);
    }

    /**
     * Regions filled by the steps of the matching variants, and {@code region#1}, {@code region#2}, ... for regions
     * that several steps of one variant fill.
     */
    private static Set<String> stepSuggestions(MineDefinition mine, String variant) {
        Set<String> suggestions = new TreeSet<>();
        mine.variants().forEach((name, v) -> {
            if (!CommandTarget.matches(variant, name))
                return;
            Map<String, Long> counts = v.steps().stream()
                    .collect(Collectors.groupingBy(Step::region, Collectors.counting()));
            counts.forEach((region, count) -> {
                suggestions.add(region);
                for (int i = 1; count > 1 && i <= count; i++)
                    suggestions.add(region + "#" + i);
            });
        });
        return suggestions;
    }

    /** Regions filled by the steps of the matching variants. */
    private static Set<String> stepRegions(MineDefinition mine, String variant) {
        Set<String> regions = new TreeSet<>();
        mine.variants().forEach((name, v) -> {
            if (CommandTarget.matches(variant, name))
                v.steps().stream().map(Step::region).forEach(regions::add);
        });
        return regions;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        CommandSender sender = CommandErrors.senderOf(context.getSource());
        String input = builder.getRemaining();
        String[] parts = input.split(":", -1);
        if (parts.length > kind.segments())
            return builder.buildFuture();

        String prefix = input.substring(0, input.lastIndexOf(':') + 1);
        String partial = parts[parts.length - 1].toLowerCase(Locale.ROOT);
        // Only before typing: once a name is started, * no longer matches it (and would stay selected)
        boolean offerWildcard = wildcards && WILDCARD.startsWith(partial)
                && (parts.length > 1 || sender.hasPermission(SubCommand.ADMIN_PERMISSION));

        Set<String> candidates = new TreeSet<>();
        if (parts.length == 1) {
            registry.names().stream().filter(name -> command.canUse(sender, name)).forEach(candidates::add);
        } else {
            for (Mine mine : registry.all()) {
                if (!CommandTarget.matches(parts[0], mine.name()))
                    continue;
                MineDefinition definition = mine.definition();
                if (kind == Kind.REGION)
                    candidates.addAll(definition.regions().keySet());
                else if (parts.length == 2)
                    candidates.addAll(definition.variants().keySet());
                else
                    candidates.addAll(stepSuggestions(definition, parts[1]));
            }
        }

        if (offerWildcard)
            builder.suggest(prefix + WILDCARD);
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(partial))
                builder.suggest(prefix + candidate);
        }
        return builder.buildFuture();
    }

    @Override
    public ArgumentType<PlayerProfileListResolver> getNativeType() {
        return ArgumentTypes.playerProfiles();
    }

    @Override
    public Collection<String> getExamples() {
        return switch (kind) {
            case MINE -> List.of("mine", "*");
            case REGION -> List.of("mine", "mine:region", "mine:*");
            case VARIANT -> List.of("mine", "mine:variant", "mine:*");
            case STEP -> List.of("mine", "mine:variant", "mine:variant:region", "mine:variant:region#2", "mine:*:region");
        };
    }

    /** Reads everything up to the next space, like the client does for the native type. */
    static String readToken(StringReader reader) {
        int start = reader.getCursor();
        while (reader.canRead() && reader.peek() != ' ')
            reader.skip();
        return reader.getString().substring(start, reader.getCursor());
    }
}
