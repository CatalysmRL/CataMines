package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm reset <mine[:region]>} */
public class ResetCommand extends SubCommand {

    public ResetCommand(CataMines plugin) {
        super(plugin, "reset", Message.RESET_USAGE, Message.RESET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.REGION).executes(ctx -> forEachTarget(ctx, false, (sender, target) -> {
            if (target.getRegion() != null) {
                plugin.getMineManager().resetRegion(target.getRegion());
            } else {
                target.getMine().reset(plugin);
            }
            Message.RESET_SUCCESS.send(sender, target.toPath());
            return Outcome.UNCHANGED;
        })));
    }
}
