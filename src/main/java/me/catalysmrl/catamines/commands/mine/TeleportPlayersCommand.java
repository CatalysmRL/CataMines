package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.Flag;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

/** {@code /cm teleportplayers <target> <true|false>}: whether players inside are teleported out on reset. */
public class TeleportPlayersCommand extends SubCommand {

    public TeleportPlayersCommand(CataMines plugin) {
        super(plugin, "teleportplayers", Message.TELEPORTPLAYERS_USAGE, Message.TELEPORTPLAYERS_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION)
                .then(argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                    boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
                    return forEachTarget(ctx, (sender, target) -> {
                        ((PropertyHolder) target.getTarget()).setFlag(Flag.TELEPORT_PLAYERS, enabled);
                        Message.TELEPORTPLAYERS_SUCCESS.send(sender, enabled, target.toPath());
                        return Outcome.CHANGED;
                    });
                })));
    }
}
