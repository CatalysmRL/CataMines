package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;

public class StopTasksCommand extends SubCommand {

    public StopTasksCommand(CataMines plugin) {
        super(plugin, "stoptasks", Message.STOPTASKS_USAGE, Message.STOPTASKS_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            plugin.getMineManager().shutDown();
            Message.STOPTASKS_SUCCESS.send(sender(ctx));
            return Command.SINGLE_SUCCESS;
        });
    }
}
