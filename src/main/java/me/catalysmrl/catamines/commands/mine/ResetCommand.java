package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.worldedit.CompiledMine;

import java.util.concurrent.CompletionException;

/** {@code /cm reset <mine>} */
public class ResetCommand extends SubCommand {

    public ResetCommand(CataMines plugin) {
        super(plugin, "reset", Message.RESET_USAGE, Message.RESET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.MINE).executes(ctx -> forEachTarget(ctx, (sender, mine, target) -> {
            plugin.getResetter().reset(mine).whenComplete((result, error) -> {
                Throwable cause = error instanceof CompletionException ? error.getCause() : error;
                if (cause instanceof CompiledMine.CompileException compile)
                    Message.RESET_FAILED.send(sender, mine.name(), String.join("; ", compile.problems()));
                else if (cause != null)
                    Message.COMMAND_ERROR.send(sender, mine.name());
                else if (result == MineResetter.Result.ALREADY_RESETTING)
                    Message.RESET_ALREADY.send(sender, mine.name());
                else
                    Message.RESET_SUCCESS.send(sender, mine.name());
            });
            return mine.definition();
        })));
    }
}
