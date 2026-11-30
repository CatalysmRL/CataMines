package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.message.Messages;

/** {@code /cm displayname <mine> <display name...>} */
public class DisplayNameCommand extends SubCommand {

    public DisplayNameCommand(CataMines plugin) {
        super(plugin, "displayname", Message.DISPLAYNAME_USAGE, Message.DISPLAYNAME_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.MINE).then(argument("name", StringArgumentType.greedyString()).executes(ctx -> {
            String displayName = StringArgumentType.getString(ctx, "name");
            return forEachTarget(ctx, (sender, mine, target) -> {
                Message.DISPLAYNAME_SUCCESS.send(sender, mine.name(), Messages.colorize(displayName));
                return mine.definition().withDisplayName(displayName);
            });
        })));
    }
}
