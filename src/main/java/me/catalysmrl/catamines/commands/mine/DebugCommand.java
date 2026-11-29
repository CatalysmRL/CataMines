package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

public class DebugCommand extends SubCommand {

    public DebugCommand(CataMines plugin) {
        super(plugin, "debug", Message.DEBUG_USAGE, Message.DEBUG_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.MINE).executes(ctx -> forEachTarget(ctx, false, (sender, target) -> {
            sender.sendMessage(target.getMine().toString());
            return Outcome.UNCHANGED;
        })));
    }
}
