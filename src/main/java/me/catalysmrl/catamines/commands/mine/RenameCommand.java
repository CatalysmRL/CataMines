package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.CataMine;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;

import java.io.IOException;
import java.nio.file.Files;

/** {@code /cm rename <mine> <new-name>} */
public class RenameCommand extends SubCommand {

    public RenameCommand(CataMines plugin) {
        super(plugin, "rename", Message.RENAME_USAGE, Message.RENAME_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(singleMine().then(argument("name", StringArgumentType.word()).executes(ctx -> {
            String newName = StringArgumentType.getString(ctx, "name");
            if (plugin.getMineManager().containsMine(newName))
                throw fail(sender(ctx), Message.CREATE_MINE_EXISTS, newName);

            return forEachTarget(ctx, (sender, target) -> {
                CataMine mine = target.getMine();
                String oldName = mine.getName();
                mine.setName(newName);
                try {
                    plugin.getMineManager().saveMine(mine);
                } catch (IOException e) {
                    mine.setName(oldName);
                    throw fail(sender, Message.MINE_SAVE_EXCEPTION, newName);
                }
                try {
                    Files.delete(plugin.getMineManager().getMinesPath().resolve(oldName + ".yml"));
                } catch (IOException e) {
                    Message.MINE_DELETE_EXCEPTION.send(sender, oldName);
                }
                Message.RENAME_SUCCESS.send(sender, oldName, newName);
                return Outcome.PERSISTED;
            });
        })));
    }
}
