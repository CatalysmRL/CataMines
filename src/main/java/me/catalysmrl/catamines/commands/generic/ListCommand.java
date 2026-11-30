package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.message.Message;
import org.bukkit.command.CommandSender;

public class ListCommand extends SubCommand {

    public ListCommand(CataMines plugin) {
        super(plugin, "list", Message.LIST_USAGE, Message.LIST_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            CommandSender sender = sender(ctx);
            if (registry().names().isEmpty())
                throw fail(sender, Message.NO_MINES);
            Message.LIST_HEADER.send(sender);
            for (String name : registry().names()) {
                Mine mine = registry().get(name).orElseThrow();
                Message.LIST_ENTRY.send(sender, name, mine.definition().displayName(),
                        Math.round(mine.state().remainingPercent()));
            }
            return Command.SINGLE_SUCCESS;
        });
    }
}
