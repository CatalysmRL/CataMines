package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.undo.UndoManager;

public class UndoCommand extends SubCommand {

    public UndoCommand(CataMines plugin) {
        super(plugin, "undo", Message.UNDO_USAGE, Message.UNDO_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            UndoManager.Result result = UndoManager.undoLast(sender(ctx), plugin);
            if (result == null)
                throw fail(sender(ctx), Message.UNDO_EMPTY);
            Message.UNDO_SUCCESS.send(sender(ctx), result.restored());
            Message.UNDO_FOOTER.send(sender(ctx), result.description());
            return Command.SINGLE_SUCCESS;
        });
    }
}
