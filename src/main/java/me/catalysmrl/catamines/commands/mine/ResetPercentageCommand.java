package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm resetpercentage <mine> <0-100>} */
public class ResetPercentageCommand extends SubCommand {

    public ResetPercentageCommand(CataMines plugin) {
        super(plugin, "resetpercentage", Message.RESETPERCENTAGE_USAGE, Message.RESETPERCENTAGE_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.MINE)
                .then(argument("percentage", DoubleArgumentType.doubleArg(0, 100)).executes(ctx -> {
                    double percentage = DoubleArgumentType.getDouble(ctx, "percentage");
                    return forEachTarget(ctx, (sender, target) -> {
                        target.getMine().getController().setResetPercentage(percentage);
                        Message.RESETPERCENTAGE_SUCCESS.send(sender, target.getMine().getName(), percentage);
                        return Outcome.CHANGED;
                    });
                })));
    }
}
