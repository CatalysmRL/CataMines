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

/** {@code /cm setteleport <target>}: sets the teleport location to the player's position. */
public class SetTeleportCommand extends SubCommand {

    public SetTeleportCommand(CataMines plugin) {
        super(plugin, "setteleport", Message.SETTELEPORT_USAGE, Message.SETTELEPORT_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION).executes(ctx -> {
            Location location = player(ctx).getLocation();
            return forEachTarget(ctx, (sender, target) -> {
                ((PropertyHolder) target.getTarget()).setFlag(Flag.TELEPORT_LOCATION, location);
                Message.SETTELEPORT_SUCCESS.send(sender, target.toPath());
                return Outcome.CHANGED;
            });
        }));
    }
}
