package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.Flag;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;
import org.bukkit.Location;

/** {@code /cm setresetteleport <target>}: where players inside are sent on reset. */
public class SetResetTeleportCommand extends SubCommand {

    public SetResetTeleportCommand(CataMines plugin) {
        super(plugin, "setresetteleport", Message.SETRESETTELEPORT_USAGE, Message.SETRESETTELEPORT_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION).executes(ctx -> {
            Location location = player(ctx).getLocation();
            return forEachTarget(ctx, (sender, target) -> {
                ((PropertyHolder) target.getTarget()).setFlag(Flag.RESET_TELEPORT_LOCATION, location);
                Message.SETRESETTELEPORT_SUCCESS.send(sender, target.toPath());
                return Outcome.CHANGED;
            });
        }));
    }
}
