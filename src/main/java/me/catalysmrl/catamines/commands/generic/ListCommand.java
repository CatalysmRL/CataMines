package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.message.Messages;

public class ListCommand extends SubCommand {

    public ListCommand(CataMines plugin) {
        super(plugin, "list", Message.LIST_USAGE, Message.LIST_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            Message.LIST_MINES_HEADER.send(sender(ctx));
            Messages.sendColorized(sender(ctx), "&a" + String.join("&d, &a", plugin.getMineManager().getMineList()));
            return Command.SINGLE_SUCCESS;
        });
    }
}
