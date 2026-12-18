package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.CataCommand;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /cm help [page|command]}: the commands a player can use, a page per topic, each with a short description.
 * A command typed without its arguments (and {@code /cm help <command>}) shows how to use that command.
 */
public class HelpCommand extends SubCommand {

    /** The pages in order, by command name. Commands not listed here go on the last page. */
    private static final Map<Message, List<String>> PAGES = new LinkedHashMap<>();

    static {
        PAGES.put(Message.HELP_PAGE_BASICS, List.of("gui", "create", "set", "reset", "info", "list", "teleport", "delete"));
        PAGES.put(Message.HELP_PAGE_BUILDING, List.of("redefine", "region", "variant", "pattern", "unset", "select", "show",
                "copy", "rename", "displayname"));
        PAGES.put(Message.HELP_PAGE_RESETS, List.of("timer", "remaining", "hologram", "worldguard", "stats", "top"));
        PAGES.put(Message.HELP_PAGE_SERVER, List.of("item", "var", "undo", "redo", "reload", "version", "help"));
    }

    /** Commands only clicked in other messages, not shown in the list. */
    private static final List<String> HIDDEN = List.of("confirm");

    /** The bold prefix, for people without permission. Not in the language files on purpose. */
    private static final Component BOLD_PREFIX = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
            .deserialize("<bold><gradient:#55ffff:#55ff55>CataMines</gradient></bold> <dark_gray>»");

    private static final TextColor SLASH = NamedTextColor.AQUA;
    private static final TextColor LITERAL = NamedTextColor.WHITE;
    private static final TextColor REQUIRED = NamedTextColor.GREEN;
    private static final TextColor OPTIONAL = NamedTextColor.GRAY;

    private final CataCommand root;

    public HelpCommand(CataMines plugin, CataCommand root) {
        super(plugin, "help", Message.HELP_USAGE, Message.HELP_DESCRIPTION);
        this.root = root;
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            show(sender(ctx), 1);
            return Command.SINGLE_SUCCESS;
        }).then(argument("page", IntegerArgumentType.integer(1)).executes(ctx -> {
            show(sender(ctx), IntegerArgumentType.getInteger(ctx, "page"));
            return Command.SINGLE_SUCCESS;
        })).then(argument("command", StringArgumentType.word()).suggests((ctx, builder) -> {
            for (SubCommand command : root.getSubCommands()) {
                if (!HIDDEN.contains(command.getName()) && command.hasAccess(ctx.getSource().getSender())
                        && command.getName().startsWith(builder.getRemainingLowerCase()))
                    builder.suggest(command.getName());
            }
            return builder.buildFuture();
        }).executes(ctx -> {
            CommandSender sender = sender(ctx);
            String name = StringArgumentType.getString(ctx, "command").toLowerCase(Locale.ROOT);
            SubCommand command = find(name);
            if (command == null || !command.hasAccess(sender))
                throw fail(sender, Message.HELP_UNKNOWN_COMMAND, name);
            showCommand(sender, command);
            return Command.SINGLE_SUCCESS;
        }));
    }

    /** {@code /cm}: the first page, or who made it and which version without permission. */
    public void show(CommandSender sender) {
        show(sender, 1);
    }

    private void show(CommandSender sender, int page) {
        String version = plugin.getPluginMeta().getVersion();
        if (!hasAccess(sender)) {
            sender.sendMessage(BOLD_PREFIX.append(Component.space())
                    .append(Message.HELP_NO_ACCESS.component(sender, version)));
            return;
        }
        List<Page> pages = pages(sender);
        if (pages.isEmpty()) {
            Message.NO_PERMISSION.send(sender);
            return;
        }
        int index = Math.clamp(page, 1, pages.size()) - 1;
        Page shown = pages.get(index);
        sender.sendMessage(me.catalysmrl.catamines.command.ChatLayout.divider(Message.HELP_HEADER.component(sender))
                .hoverEvent(HoverEvent.showText(Message.HELP_VERSION_HOVER.component(sender, version))));
        sender.sendMessage(Component.empty());
        for (SubCommand command : shown.commands()) {
            Component description = command.getDescription() == null ? Component.empty()
                    : command.getDescription().summary().component(sender);
            Component hover = Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(),
                    usageLines(sender, command)).append(Component.newline())
                    .append(Message.HELP_ENTRY_HOVER.component(sender));
            sender.sendMessage(Message.HELP_ENTRY.component(sender, command.getName(), description)
                    .hoverEvent(HoverEvent.showText(hover))
                    .clickEvent(ClickEvent.suggestCommand("/cm " + command.getName() + " ")));
        }
        sender.sendMessage(Component.empty());
        sender.sendMessage(me.catalysmrl.catamines.command.ChatLayout.divider(Message.HELP_FOOTER.component(sender,
                me.catalysmrl.catamines.command.ChatLayout.arrow(sender, Message.HELP_PREVIOUS, index > 0 ? index : 0, "/cm help"),
                shown.title().component(sender), index + 1, pages.size(),
                me.catalysmrl.catamines.command.ChatLayout.arrow(sender, Message.HELP_NEXT, index + 1 < pages.size() ? index + 2 : 0, "/cm help"))));
    }

    /** How to use {@code command}: its description and every way to type it. */
    public void showCommand(CommandSender sender, SubCommand command) {
        sender.sendMessage(me.catalysmrl.catamines.command.ChatLayout.divider(Message.HELP_COMMAND_HEADER.component(sender, "/cm " + command.getName())));
        sender.sendMessage(Component.empty());
        if (command.getDescription() != null) {
            Message.HELP_COMMAND_DESCRIPTION.send(sender, command.getDescription().component(sender));
            sender.sendMessage(Component.empty());
        }
        for (Component line : usageLines(sender, command)) {
            String typed = PlainTextComponentSerializer.plainText().serialize(line);
            sender.sendMessage(line.hoverEvent(HoverEvent.showText(Message.HELP_ENTRY_HOVER.component(sender)))
                    .clickEvent(ClickEvent.suggestCommand(fillIn(typed))));
        }
        sender.sendMessage(Component.empty());
        sender.sendMessage(me.catalysmrl.catamines.command.ChatLayout.divider(Message.HELP_LEGEND.component(sender)));
    }

    private record Page(Message title, List<SubCommand> commands) {
    }

    /** The pages with at least one command the sender can use. */
    private List<Page> pages(CommandSender sender) {
        List<Page> pages = new ArrayList<>();
        List<String> listed = new ArrayList<>();
        PAGES.values().forEach(listed::addAll);
        Message last = null;
        for (Map.Entry<Message, List<String>> entry : PAGES.entrySet()) {
            List<SubCommand> commands = new ArrayList<>();
            for (String name : entry.getValue()) {
                SubCommand command = find(name);
                if (command != null && command.hasAccess(sender))
                    commands.add(command);
            }
            last = entry.getKey();
            if (!commands.isEmpty())
                pages.add(new Page(entry.getKey(), commands));
        }
        // Commands nobody put on a page yet: on the last page
        List<SubCommand> rest = new ArrayList<>();
        for (SubCommand command : root.getSubCommands()) {
            if (!listed.contains(command.getName()) && !HIDDEN.contains(command.getName())
                    && command.getUsage() != null && command.hasAccess(sender))
                rest.add(command);
        }
        if (!rest.isEmpty()) {
            if (!pages.isEmpty() && pages.getLast().title() == last) {
                List<SubCommand> merged = new ArrayList<>(pages.getLast().commands());
                merged.addAll(rest);
                pages.set(pages.size() - 1, new Page(last, merged));
            } else {
                pages.add(new Page(last, rest));
            }
        }
        return pages;
    }

    private @Nullable SubCommand find(String name) {
        for (SubCommand command : root.getSubCommands()) {
            if (command.getName().equals(name))
                return command;
        }
        return null;
    }

    // ---- Usage lines ----

    /**
     * The command's usage text, one line per way to type it ({@code |} between them, like
     * {@code /cm region add <mine> <name> | remove <mine:region>}), in colors: {@code <required>} and
     * {@code [optional]}.
     */
    private static List<Component> usageLines(CommandSender sender, SubCommand command) {
        if (command.getUsage() == null)
            return List.of(Component.text("/cm " + command.getName(), LITERAL));
        String usage = PlainTextComponentSerializer.plainText().serialize(command.getUsage().component(sender));
        List<Component> lines = new ArrayList<>();
        for (String way : usage.split(" \\| ")) {
            way = way.trim();
            if (!way.startsWith("/"))
                way = "/cm " + command.getName() + " " + way;
            lines.add(colored(way));
        }
        return lines;
    }

    /** Colors the words of a usage line: the command white, {@code <required>} green, {@code [optional]} gray. */
    private static Component colored(String line) {
        TextComponent.Builder built = Component.text();
        List<String> words = words(line);
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            TextColor color = i == 0 ? SLASH : word.startsWith("<") ? REQUIRED : word.startsWith("[") ? OPTIONAL : LITERAL;
            if (i > 0)
                built.append(Component.space());
            built.append(Component.text(word, color));
        }
        return built.build().decoration(TextDecoration.ITALIC, false);
    }

    /** Splits on spaces, but keeps {@code <display name>} and {@code [for <time>]} together. */
    private static List<String> words(String line) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        int depth = 0;
        for (char c : line.toCharArray()) {
            if (c == '<' || c == '[')
                depth++;
            else if ((c == '>' || c == ']') && depth > 0)
                depth--;
            if (c == ' ' && depth == 0) {
                if (!word.isEmpty())
                    words.add(word.toString());
                word.setLength(0);
            } else {
                word.append(c);
            }
        }
        if (!word.isEmpty())
            words.add(word.toString());
        return words;
    }

    /** What clicking a usage line types: the words before the first argument. */
    private static String fillIn(String line) {
        StringBuilder typed = new StringBuilder();
        for (String word : words(line)) {
            if (word.startsWith("<") || word.startsWith("[") || word.contains("|"))
                break;
            typed.append(word).append(' ');
        }
        return typed.toString();
    }
}
