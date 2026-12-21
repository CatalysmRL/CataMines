package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.lang.Lang;

/** {@code /cm displayname <mine> <display name...>} */
public class DisplayNameCommand extends SubCommand {

    public DisplayNameCommand(CataMines plugin) {
        super(plugin, "displayname", Message.DISPLAYNAME_USAGE, Message.DISPLAYNAME_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.MINE).then(argument("name", StringArgumentType.greedyString()).suggests((ctx, builder) -> {
            // The current display name, to fix a small mistake without typing it all again
            CommandTarget target = typedTarget(ctx);
            if (target != null && !target.isGlobal())
                registry().get(target.mine()).ifPresent(mine -> suggestCurrent(builder, mine.definition().displayName()));
            return builder.buildFuture();
        }).executes(ctx -> {
            String displayName = StringArgumentType.getString(ctx, "name");
            return forEachTarget(ctx, (sender, mine, target) -> {
                Message.DISPLAYNAME_SUCCESS.send(sender, mine.name(), Lang.get().parseName(displayName, sender));
                return mine.definition().withDisplayName(displayName);
            });
        })));
    }
}
