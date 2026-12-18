package me.catalysmrl.catamines.command;

import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The look every list in chat shares: a header with the title in the middle of a line, an empty line, the entries,
 * an empty line and a footer, with « and » to turn pages.
 */
public final class ChatLayout {

    /** How wide header and footer lines are, in pixels of the chat font (the chat is 320 wide). */
    private static final int LINE_WIDTH = 300;
    private static final int SPACE = 4;

    private ChatLayout() {
    }

    /** The header line and the empty line below it. */
    public static void header(CommandSender sender, Component title) {
        sender.sendMessage(divider(title));
        sender.sendMessage(Component.empty());
    }

    /** The empty line above the footer and the footer line. */
    public static void footer(CommandSender sender, Component text) {
        sender.sendMessage(Component.empty());
        sender.sendMessage(divider(text));
    }

    /** The empty line above the footer and a plain line without text. */
    public static void footer(CommandSender sender) {
        footer(sender, Component.empty());
    }

    /**
     * {@code entries} on pages of {@code perPage}, with a header and a footer that turns pages by running
     * {@code command} with the page number after it.
     */
    public static void paged(CommandSender sender, Component title, List<Component> entries, int page, int perPage,
            String command) {
        int pages = Math.max(1, (entries.size() + perPage - 1) / perPage);
        int index = Math.clamp(page, 1, pages) - 1;
        header(sender, title);
        for (Component entry : entries.subList(index * perPage, Math.min(entries.size(), (index + 1) * perPage)))
            sender.sendMessage(entry);
        footer(sender, pages == 1 ? Component.empty() : Message.PAGES_FOOTER.component(sender,
                arrow(sender, Message.HELP_PREVIOUS, index > 0 ? index : 0, command),
                index + 1, pages,
                arrow(sender, Message.HELP_NEXT, index + 1 < pages ? index + 2 : 0, command)));
    }

    /** « or », clickable when there's a page that way ({@code page} 0: none). */
    public static Component arrow(CommandSender sender, Message message, int page, String command) {
        Component arrow = message.component(sender);
        if (page == 0)
            return arrow.color(NamedTextColor.DARK_GRAY);
        return arrow.color(NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand(command + " " + page))
                .hoverEvent(HoverEvent.showText(Message.HELP_PAGE_HOVER.component(sender, page)));
    }

    /**
     * {@code text} in the middle of a dark gray line. Both sides are as long as needed to make every line the same
     * width, measured in the widths of Minecraft's font.
     */
    public static Component divider(@Nullable Component text) {
        boolean empty = text == null || width(text, false) == 0;
        int free = Math.max(0, LINE_WIDTH - (empty ? 0 : width(text, false) + 2 * SPACE));
        int spaces = Math.max(1, free / 2 / SPACE);
        Component side = Component.text(" ".repeat(spaces), NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.STRIKETHROUGH, true).decoration(TextDecoration.BOLD, false);
        if (empty)
            return Component.text(" ".repeat(spaces * 2), NamedTextColor.DARK_GRAY)
                    .decoration(TextDecoration.STRIKETHROUGH, true);
        return Component.text().append(side).append(Component.text(" "))
                .append(text).append(Component.text(" ")).append(side).build();
    }

    /** The width of {@code component} in the chat font, with bold text a pixel wider per character. */
    private static int width(Component component, boolean parentBold) {
        TextDecoration.State state = component.decoration(TextDecoration.BOLD);
        boolean bold = state == TextDecoration.State.NOT_SET ? parentBold : state == TextDecoration.State.TRUE;
        int width = 0;
        if (component instanceof TextComponent text) {
            for (int i = 0; i < text.content().length(); i++)
                width += width(text.content().charAt(i)) + (bold ? 1 : 0);
        }
        for (Component child : component.children())
            width += width(child, bold);
        return width;
    }

    /** One character in Minecraft's default font, with the pixel between characters. */
    private static int width(char c) {
        return switch (c) {
            case ' ', 'I', 't', '[', ']', '(', ')', '*', '"', '{', '}' -> 4;
            case 'i', '!', ',', '.', ':', ';', '|', '\'' -> 2;
            case 'l', '`' -> 3;
            case 'f', 'k', '<', '>' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
    }
}
