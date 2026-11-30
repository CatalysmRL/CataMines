package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.undo.UndoManager;

import java.io.IOException;
import java.util.Map;
import java.util.logging.Level;

/** {@code /cm delete <mine>}: deletes the mine file (undoable with {@code /cm undo}). */
public class DeleteCommand extends SubCommand {

    public DeleteCommand(CataMines plugin) {
        super(plugin, "delete", Message.DELETE_USAGE, Message.DELETE_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(singleMine().executes(ctx -> {
            Mine mine = mine(ctx);
            try {
                registry().delete(mine);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not delete mine " + mine.name(), e);
                throw fail(sender(ctx), Message.MINE_DELETE_EXCEPTION, mine.name());
            }
            UndoManager.record(sender(ctx), Map.of(mine.name(), mine.definition()), "/" + ctx.getInput());
            Message.DELETE_SUCCESS.send(sender(ctx), mine.name());
            return Command.SINGLE_SUCCESS;
        }));
    }
}
