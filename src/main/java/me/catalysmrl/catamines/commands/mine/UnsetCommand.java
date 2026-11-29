package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.Flag;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.ChoiceArgument;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm unset <target> <flag>}: clears a flag so it inherits from the parent again. */
public class UnsetCommand extends SubCommand {

    public UnsetCommand(CataMines plugin) {
        super(plugin, "unset", Message.UNSET_USAGE, Message.UNSET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION)
                .then(argument("flag", ChoiceArgument.of(Flag.VALUES, Flag::getName, Message.UNSET_UNKNOWN_FLAG))
                        .executes(ctx -> {
                            Flag<?> flag = ctx.getArgument("flag", Flag.class);
                            return forEachTarget(ctx, (sender, target) -> {
                                ((PropertyHolder) target.getTarget()).setFlag(flag, null);
                                Message.UNSET_SUCCESS.send(sender, flag.getName(), target.toPath());
                                return Outcome.CHANGED;
                            });
                        })));
    }
}
