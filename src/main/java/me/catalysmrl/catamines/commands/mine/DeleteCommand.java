package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

import java.io.IOException;

/** {@code /cm delete <target>}: deletes a mine, a region or a composition. */
public class DeleteCommand extends SubCommand {

    public DeleteCommand(CataMines plugin) {
        super(plugin, "delete", Message.DELETE_USAGE, Message.DELETE_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION).executes(ctx -> forEachTarget(ctx, (sender, target) -> {
            if (target.getComposition() != null) {
                target.getRegion().getCompositionManager().remove(target.getComposition());
                Message.DELETE_SUCCESS.send(sender, target.toPath());
                return Outcome.CHANGED;
            }
            if (target.getRegion() != null) {
                target.getMine().getRegionManager().remove(target.getRegion());
                Message.DELETE_SUCCESS.send(sender, target.toPath());
                return Outcome.CHANGED;
            }
            try {
                plugin.getMineManager().deleteMine(target.getMine());
            } catch (IOException e) {
                throw fail(sender, Message.DELETE_EXCEPTION);
            }
            Message.DELETE_SUCCESS.send(sender, target.toPath());
            return Outcome.PERSISTED;
        })));
    }
}
