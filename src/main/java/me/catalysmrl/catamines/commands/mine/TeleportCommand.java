package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.Flag;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.utils.message.Message;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** {@code /cm teleport <target> [player]}: teleports yourself or another player to a target's location. */
public class TeleportCommand extends SubCommand {

    public TeleportCommand(CataMines plugin) {
        super(plugin, "teleport", Message.TELEPORT_USAGE, Message.TELEPORT_DESCRIPTION, "tp");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        // A single target: teleporting one player to several places makes no sense.
        node.then(argument(TARGET, new MineTargetArgument(plugin, this, MineTargetArgument.Depth.COMPOSITION, false))
                .executes(ctx -> teleport(ctx, player(ctx), false))
                .then(argument("player", ArgumentTypes.player()).executes(ctx -> {
                    Player player = ctx.getArgument("player", PlayerSelectorArgumentResolver.class)
                            .resolve(ctx.getSource()).getFirst();
                    return teleport(ctx, player, true);
                })));
    }

    private int teleport(CommandContext<CommandSourceStack> ctx, Player player, boolean other)
            throws CommandSyntaxException {
        return forEachTarget(ctx, false, (sender, target) -> {
            Location location = ((PropertyHolder) target.getTarget()).getFlagRecursive(Flag.TELEPORT_LOCATION);
            if (location == null)
                throw fail(sender, Message.TELEPORT_NOT_SET, target.toPath());
            player.teleport(location);
            if (other) {
                Message.TELEPORT_SUCCESS_OTHER.send(sender, player.getName(), target.toPath());
            } else {
                Message.TELEPORT_SUCCESS.send(sender, target.toPath());
            }
            return Outcome.UNCHANGED;
        });
    }
}
