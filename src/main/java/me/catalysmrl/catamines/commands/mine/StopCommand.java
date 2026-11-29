package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.Flag;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm stop <target>}: sets the stopped flag. */
public class StopCommand extends SubCommand {

    public StopCommand(CataMines plugin) {
        super(plugin, "stop", Message.STOP_USAGE, Message.STOP_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION).executes(ctx -> forEachTarget(ctx, (sender, target) -> {
            ((PropertyHolder) target.getTarget()).setFlag(Flag.STOPPED, true);
            Message.STOP_SUCCESS.send(sender, target.toPath());
            return Outcome.CHANGED;
        })));
    }
}
