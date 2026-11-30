package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** {@code /cm teleport <mine> [player]}: to the top center of the mine. */
public class TeleportCommand extends SubCommand {

    public TeleportCommand(CataMines plugin) {
        super(plugin, "teleport", Message.TELEPORT_USAGE, Message.TELEPORT_DESCRIPTION, "tp");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(singleMine()
                .executes(ctx -> teleport(ctx, player(ctx)))
                .then(argument("player", ArgumentTypes.player()).executes(ctx -> teleport(ctx,
                        ctx.getArgument("player", PlayerSelectorArgumentResolver.class)
                                .resolve(ctx.getSource()).getFirst()))));
    }

    private int teleport(CommandContext<CommandSourceStack> ctx, Player player) throws CommandSyntaxException {
        Mine mine = mine(ctx);
        CompiledMine compiled;
        try {
            compiled = plugin.getResetter().compile(mine);
        } catch (CompiledMine.CompileException e) {
            throw fail(sender(ctx), Message.TELEPORT_FAILED, mine.name(), String.join("; ", e.problems()));
        }
        Location top = compiled.topCenter();
        top.setYaw(player.getLocation().getYaw());
        top.setPitch(player.getLocation().getPitch());
        player.teleport(top);

        if (player.equals(sender(ctx)))
            Message.TELEPORT_SUCCESS.send(player, mine.name());
        else
            Message.TELEPORT_SUCCESS_OTHER.send(sender(ctx), player.getName(), mine.name());
        return Command.SINGLE_SUCCESS;
    }
}
