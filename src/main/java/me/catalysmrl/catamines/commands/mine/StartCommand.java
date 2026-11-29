package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.Flag;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm start <target>}: clears the stopped flag. */
public class StartCommand extends SubCommand {

    public StartCommand(CataMines plugin) {
        super(plugin, "start", Message.START_USAGE, Message.START_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION).executes(ctx -> forEachTarget(ctx, (sender, target) -> {
            ((PropertyHolder) target.getTarget()).setFlag(Flag.STOPPED, false);
            Message.START_SUCCESS.send(sender, target.toPath());
            return Outcome.CHANGED;
        })));
    }
}
