package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.managers.ConfirmationManager;
import me.catalysmrl.catamines.utils.message.Message;

public class ConfirmCommand extends SubCommand {

    public ConfirmCommand(CataMines plugin) {
        super(plugin, "confirm", Message.CONFIRM_USAGE, Message.CONFIRM_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            if (!ConfirmationManager.confirm(sender(ctx)))
                throw fail(sender(ctx), Message.NO_PENDING_CONFIRMATION);
            return Command.SINGLE_SUCCESS;
        });
    }
}
