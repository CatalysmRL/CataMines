package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.undo.UndoManager;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;

/** {@code /cm rename <mine> <new-name>} */
public class RenameCommand extends SubCommand {

    public RenameCommand(CataMines plugin) {
        super(plugin, "rename", Message.RENAME_USAGE, Message.RENAME_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(singleMine().then(argument("name", StringArgumentType.word()).executes(ctx -> {
            Mine mine = mine(ctx);
            String newName = StringArgumentType.getString(ctx, "name");
            if (!MineReader.NAME.matcher(newName).matches())
                throw fail(sender(ctx), Message.CREATE_INVALID_NAME);
            if (registry().contains(newName))
                throw fail(sender(ctx), Message.CREATE_MINE_EXISTS, newName);

            String oldName = mine.name();
            MineDefinition old = mine.definition();
            try {
                registry().rename(mine, old.withName(newName));
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not rename mine " + oldName, e);
                throw fail(sender(ctx), Message.MINE_SAVE_EXCEPTION, newName);
            }
            // Undo: the old mine comes back, the renamed one goes away
            Map<String, MineDefinition> before = new LinkedHashMap<>();
            before.put(oldName, old);
            before.put(newName, null);
            UndoManager.record(sender(ctx), before, "/" + ctx.getInput());
            Message.RENAME_SUCCESS.send(sender(ctx), oldName, newName);
            return Command.SINGLE_SUCCESS;
        })));
    }
}
