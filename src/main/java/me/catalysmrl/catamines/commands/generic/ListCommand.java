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
        node.executes(ctx -> {
            CommandSender sender = sender(ctx);
            if (registry().fileNames().isEmpty())
                throw fail(sender, Message.NO_MINES);
            Message.LIST_HEADER.send(sender);
            for (String name : registry().newestFirst()) {
                Mine mine = registry().get(name).orElse(null);
                if (mine == null) {
                    Message.LIST_ENTRY_BROKEN.send(sender, name);
                    continue;
                }
                List<String> problems = plugin.getResetter().problems(mine);
                if (problems.isEmpty())
                    Message.LIST_ENTRY.send(sender, name, Lang.get().parseName(mine.definition().displayName(), sender),
                            Math.round(mine.state().remainingPercent()));
                else
                    Message.LIST_ENTRY_SUSPENDED.send(sender, name,
                            Lang.get().parseName(mine.definition().displayName(), sender), problems.size());
            }
            return Command.SINGLE_SUCCESS;
        });
    }
}
