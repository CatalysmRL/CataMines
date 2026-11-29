package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;

public class ReloadCommand extends SubCommand {

    public ReloadCommand(CataMines plugin) {
        super(plugin, "reload", Message.RELOAD_USAGE, Message.RELOAD_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            Message.RELOAD_UNSUPPORTED.send(sender(ctx));
            return Command.SINGLE_SUCCESS;
        });
    }
}
