package me.catalysmrl.catamines.command.argument;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.lang.Message;
import org.bukkit.Bukkit;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * A single word picked from a fixed set of choices (case-insensitive), e.g. reset modes or flag names.
 */
public final class ChoiceArgument<T> implements CustomArgumentType.Converted<T, String> {

    private final Map<String, T> choices;
    private final Message invalid;

    private ChoiceArgument(Map<String, T> choices, Message invalid) {
        this.choices = choices;
        this.invalid = invalid;
    }

    public static <T> ChoiceArgument<T> of(Collection<T> values, Function<T, String> naming, Message invalid) {
        Map<String, T> choices = new LinkedHashMap<>();
        values.forEach(value -> choices.put(naming.apply(value).toLowerCase(Locale.ROOT), value));
        return new ChoiceArgument<>(choices, invalid);
    }

    public static <E extends Enum<E>> ChoiceArgument<E> ofEnum(Class<E> type, Message invalid) {
        return of(List.of(type.getEnumConstants()), Enum::name, invalid);
    }

    @Override
    public T convert(String input) throws CommandSyntaxException {
        T value = choices.get(input.toLowerCase(Locale.ROOT));
        if (value == null)
            throw CommandErrors.create(Bukkit.getConsoleSender(), invalid, input);
        return value;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        String partial = builder.getRemainingLowerCase();
        choices.keySet().stream().filter(key -> key.startsWith(partial)).forEach(builder::suggest);
        return builder.buildFuture();
    }

    @Override
    public ArgumentType<String> getNativeType() {
        return StringArgumentType.word();
    }

    @Override
    public Collection<String> getExamples() {
        return choices.keySet();
    }
}
