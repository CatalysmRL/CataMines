package me.catalysmrl.catamines.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.MessageComponentSerializer;
import me.catalysmrl.catamines.utils.message.Message;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

/**
 * Turns localized {@link Message}s into Brigadier errors. Brigadier shows these to the sender
 * (and, for argument errors, points at the offending part of the input).
 */
public final class CommandErrors {

    private CommandErrors() {
    }

    public static CommandSyntaxException create(CommandSender sender, Message message, Object... args) {
        return type(sender, message, args).create();
    }

    /** Same as {@link #create}, but marks the input from {@code start} to the reader's cursor. */
    public static CommandSyntaxException createWithContext(StringReader reader, int start, CommandSender sender,
            Message message, Object... args) {
        reader.setCursor(start);
        return type(sender, message, args).createWithContext(reader);
    }

    public static void send(CommandSender sender, CommandSyntaxException e) {
        sender.sendMessage(MessageComponentSerializer.message().deserialize(e.getRawMessage()));
    }

    /** The sender behind an argument parse, falling back to the console (default locale). */
    public static CommandSender senderOf(Object source) {
        return source instanceof CommandSourceStack stack ? stack.getSender() : Bukkit.getConsoleSender();
    }

    private static SimpleCommandExceptionType type(CommandSender sender, Message message, Object... args) {
        String legacy = message.format(sender, args);
        return new SimpleCommandExceptionType(MessageComponentSerializer.message()
                .serialize(LegacyComponentSerializer.legacySection().deserialize(legacy)));
    }
}
