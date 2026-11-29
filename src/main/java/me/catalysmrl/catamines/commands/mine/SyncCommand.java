package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm sync}: reloads the mines from their files. */
public class SyncCommand extends SubCommand {

    public SyncCommand(CataMines plugin) {
        super(plugin, "sync", Message.SYNC_USAGE, Message.SYNC_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            plugin.getMineManager().loadMinesFromFolder(plugin.getMineManager().getMinesPath());
            Message.SYNC_SUCCESS.send(sender(ctx));
            return Command.SINGLE_SUCCESS;
        });
    }
}
