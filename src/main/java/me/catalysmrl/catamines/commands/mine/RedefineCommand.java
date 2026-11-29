package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.regions.RegionSelector;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.worldedit.WorldEditUtils;

/** {@code /cm redefine <mine[:region]>}: sets a region to the player's WorldEdit selection. */
public class RedefineCommand extends SubCommand {

    public RedefineCommand(CataMines plugin) {
        super(plugin, "redefine", Message.REDEFINE_USAGE, Message.REDEFINE_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.REGION).executes(ctx -> {
            RegionSelector selector = WorldEditUtils.getSelector(player(ctx));
            if (!selector.isDefined())
                throw fail(sender(ctx), Message.SET_INVALID_REGION);

            return forEachTarget(ctx, (sender, target) -> {
                target.resolveDefaults();
                if (target.getRegion() == null)
                    throw fail(sender, Message.INVALID_TARGET, target.toPath());
                try {
                    target.getRegion().redefineRegion(selector);
                } catch (IncompleteRegionException e) {
                    throw fail(sender, Message.SET_INVALID_REGION);
                }
                Message.REDEFINE_SUCCESS.send(sender, target.toPath());
                return Outcome.CHANGED;
            });
        }));
    }
}
