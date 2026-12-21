package me.catalysmrl.catamines.command.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.sk89q.worldedit.extension.input.InputParseException;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import org.bukkit.block.BlockState;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * A block in WorldEdit syntax, returned exactly as typed so nothing (NBT, extras) is lost. Supports
 * everything FAWE's block parser does: {@code stone}, {@code oak_stairs[facing=north]},
 * {@code player_head{profile:{name:"Notch"}}}, {@code player_head|Notch}, ...
 * <p>
 * The client sees the vanilla block state type, so it completes block ids and states. Input in
 * WorldEdit-only syntax (like {@code |extras}) may be underlined by the client but is still accepted.
 */
public final class WorldEditBlockArgument implements CustomArgumentType<String, BlockState> {

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        return parse(reader, null);
    }

    @Override
    public <S> String parse(StringReader reader, S source) throws CommandSyntaxException {
        int start = reader.getCursor();
        String raw = readBlock(reader);
        try {
            BaseBlockParser.parse(raw);
        } catch (InputParseException | IllegalArgumentException e) {
            throw CommandErrors.createWithContext(reader, start, CommandErrors.senderOf(source),
                    Message.SET_INVALID_BLOCKSTATE, e.getMessage());
        }
        return raw;
    }

    /**
     * Reads up to the next space that is not inside {@code [...]}, {@code {...}} or quotes, so NBT
     * like {@code {display:{Name:"a b"}}} stays one argument.
     */
    static String readBlock(StringReader reader) {
        int start = reader.getCursor();
        int depth = 0;
        char quote = 0;
        while (reader.canRead()) {
            char c = reader.peek();
            if (quote != 0) {
                if (c == '\\') {
                    reader.skip();
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '[' || c == '{') {
                depth++;
            } else if (c == ']' || c == '}') {
                depth--;
            } else if (c == ' ' && depth <= 0) {
                break;
            }
            reader.skip();
        }
        return reader.getString().substring(start, reader.getCursor());
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        // The vanilla blocks, plus the blocks of other plugins (oraxen:ruby_ore) once something is typed
        String typed = builder.getRemainingLowerCase();
        List<String> plugin = typed.isEmpty() ? List.of() : ItemHooks.blockIds().stream()
                .filter(id -> id.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
        if (plugin.isEmpty())
            return getNativeType().listSuggestions(context, builder);
        SuggestionsBuilder own = builder.createOffset(builder.getStart());
        plugin.forEach(own::suggest);
        return getNativeType().listSuggestions(context, builder).thenApply(vanilla ->
                Suggestions.merge(builder.getInput(), List.of(vanilla, own.build())));
    }

    @Override
    public ArgumentType<BlockState> getNativeType() {
        return ArgumentTypes.blockState();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("stone", "oak_stairs[facing=north]", "player_head{profile:{name:\"Notch\"}}");
    }
}
