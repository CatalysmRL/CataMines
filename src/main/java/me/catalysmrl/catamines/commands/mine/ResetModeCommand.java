package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.ChoiceArgument;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.mine.components.manager.controller.CataMineController.ResetMode;
import me.catalysmrl.catamines.utils.message.Message;

import java.util.Locale;

/** {@code /cm resetmode <mine> <time|percentage|time_percentage>} */
public class ResetModeCommand extends SubCommand {

    public ResetModeCommand(CataMines plugin) {
        super(plugin, "resetmode", Message.RESETMODE_USAGE, Message.RESETMODE_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.MINE)
                .then(argument("mode", ChoiceArgument.ofEnum(ResetMode.class, Message.RESETMODE_INVALID))
                        .executes(ctx -> {
                            ResetMode mode = ctx.getArgument("mode", ResetMode.class);
                            return forEachTarget(ctx, (sender, target) -> {
                                target.getMine().getController().setResetMode(mode);
                                Message.RESETMODE_SUCCESS.send(sender, target.getMine().getName(),
                                        mode.name().toLowerCase(Locale.ROOT));
                                return Outcome.CHANGED;
                            });
                        })));
    }
}
