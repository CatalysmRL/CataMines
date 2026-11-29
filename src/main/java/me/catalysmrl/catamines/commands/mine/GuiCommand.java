package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;

public class GuiCommand extends SubCommand {

    public GuiCommand(CataMines plugin) {
        super(plugin, "gui", Message.GUI_USAGE, Message.GUI_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            // TODO: Port menu system from legacy
            Message.GUI_DISABLED.send(player(ctx));
            return Command.SINGLE_SUCCESS;
        });
    }
}
