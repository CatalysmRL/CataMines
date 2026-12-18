package me.catalysmrl.catamines.commands.mine;

import me.catalysmrl.catamines.api.ResetCause;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.worldedit.CompiledMine;

import java.util.concurrent.CompletionException;

/** {@code /cm reset <mine[:variant]>}: with a variant, fills that one instead of the one rolled. */
public class ResetCommand extends SubCommand {

    public ResetCommand(CataMines plugin) {
        super(plugin, "reset", Message.RESET_USAGE, Message.RESET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.VARIANT).executes(ctx -> forEachTarget(ctx, (sender, mine, target) -> {
            String variant = target.second();
            if (variant != null && !mine.definition().variants().containsKey(variant))
                throw fail(sender, Message.VARIANT_NOT_FOUND, mine.name(), variant);
            plugin.getResetter().reset(mine, ResetCause.COMMAND, variant).whenComplete((result, error) -> {
                Throwable cause = error instanceof CompletionException ? error.getCause() : error;
                if (cause instanceof CompiledMine.CompileException compile)
                    Message.RESET_FAILED.send(sender, mine.name(), String.join("; ", compile.problems()));
                else if (cause != null)
                    Message.COMMAND_ERROR.send(sender, mine.name());
                else if (result == MineResetter.Result.CANCELLED)
                    Message.RESET_CANCELLED.send(sender, mine.name());
                else if (result == MineResetter.Result.ALREADY_RESETTING)
                    Message.RESET_ALREADY.send(sender, mine.name());
                else
                    Message.RESET_SUCCESS.send(sender, variant == null ? mine.name() : mine.name() + ":" + variant);
            });
            return mine.definition();
        })));
    }
}
