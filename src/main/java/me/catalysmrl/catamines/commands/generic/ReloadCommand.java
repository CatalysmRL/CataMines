package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.utils.message.Message;
import org.bukkit.command.CommandSender;

import java.io.IOException;
import java.util.logging.Level;

/** {@code /cm reload}: re-reads every mine file, e.g. after editing them by hand. */
public class ReloadCommand extends SubCommand {

    public ReloadCommand(CataMines plugin) {
        super(plugin, "reload", Message.RELOAD_USAGE, Message.RELOAD_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            CommandSender sender = sender(ctx);
            registry().saveAllStates();
            MineRegistry.LoadResult result;
            try {
                result = registry().loadAll();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not reload mines", e);
                throw fail(sender, Message.COMMAND_ERROR, "reload");
            }
            plugin.getResetter().clearCache();
            plugin.getResetter().warmUp(registry().all());
            Message.RELOAD_SUCCESS.send(sender, result.loaded());
            result.failed().forEach((file, error) -> Message.RELOAD_FAILED.send(sender, file,
                    String.join("; ", error.getProblems())));
            return Command.SINGLE_SUCCESS;
        });
    }
}
