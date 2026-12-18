package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import org.bukkit.command.CommandSender;

import java.util.List;

public class ListCommand extends SubCommand {

    public ListCommand(CataMines plugin) {
        super(plugin, "list", Message.LIST_USAGE, Message.LIST_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> list(sender(ctx), 1))
                .then(argument("page", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                        .executes(ctx -> list(sender(ctx), com.mojang.brigadier.arguments.IntegerArgumentType
                                .getInteger(ctx, "page"))));
    }

    private static final int PER_PAGE = 10;

    private int list(CommandSender sender, int page) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (registry().fileNames().isEmpty())
            throw fail(sender, Message.NO_MINES);
        List<net.kyori.adventure.text.Component> entries = new java.util.ArrayList<>();
        for (String name : registry().newestFirst()) {
            Mine mine = registry().get(name).orElse(null);
            net.kyori.adventure.text.Component entry;
            if (mine == null) {
                entry = Message.LIST_ENTRY_BROKEN.component(sender, name)
                        .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                                Message.LIST_BROKEN_HOVER.component(sender, name)))
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/cm reload " + name));
            } else {
                List<String> problems = plugin.getResetter().problems(mine);
                entry = (problems.isEmpty()
                        ? Message.LIST_ENTRY.component(sender, name,
                                Lang.get().parseName(mine.definition().displayName(), sender),
                                Math.round(mine.state().remainingPercent()))
                        : Message.LIST_ENTRY_SUSPENDED.component(sender, name,
                                Lang.get().parseName(mine.definition().displayName(), sender), problems.size()))
                        .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                                Message.LIST_ENTRY_HOVER.component(sender, name)))
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/cm info " + name));
            }
            entries.add(entry);
        }
        me.catalysmrl.catamines.command.ChatLayout.paged(sender, Message.LIST_HEADER.component(sender, entries.size()),
                entries, page, PER_PAGE, "/cm list");
        return Command.SINGLE_SUCCESS;
    }
}
