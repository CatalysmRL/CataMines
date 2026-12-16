package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.worldedit.Regions;
import org.bukkit.entity.Player;

/**
 * {@code /cm select <mine[:region]>}: makes a region the player's WorldEdit selection (without a region, the mine's
 * first), to change it with WorldEdit and {@code /cm redefine} it, or to build around it.
 */
public class SelectCommand extends SubCommand {

    public SelectCommand(CataMines plugin) {
        super(plugin, "select", Message.SELECT_USAGE, Message.SELECT_DESCRIPTION, "sel");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(argument(TARGET, new MineTargetArgument(registry(), this, MineTargetArgument.Kind.REGION, false))
                .executes(ctx -> {
                    Player player = player(ctx);
                    return forEachTarget(ctx, (sender, mine, target) -> {
                        MineDefinition definition = mine.definition();
                        String name = target.second() != null ? target.second()
                                : definition.regions().keySet().iterator().next();
                        RegionDefinition region = definition.regions().get(name);
                        if (region == null)
                            throw fail(sender, Message.INVALID_TARGET, target.raw());
                        CompiledMine compiled;
                        try {
                            compiled = plugin.getResetter().compile(mine);
                        } catch (CompiledMine.CompileException e) {
                            throw fail(sender, Message.SELECT_FAILED, mine.name(), String.join("; ", e.problems()));
                        }
                        Regions.select(player, compiled.regions().get(name).region());
                        if (region instanceof RegionDefinition.Schematic)
                            Message.SELECT_BOX.send(sender, mine.name(), name);
                        else if (region instanceof RegionDefinition.Ellipsoid sphere && sphere.cut())
                            Message.SELECT_CUT.send(sender, mine.name(), name, String.valueOf(sphere.lowestY()),
                                    String.valueOf(sphere.highestY()));
                        else
                            Message.SELECT_SUCCESS.send(sender, mine.name(), name);
                        return definition;
                    });
                }));
    }
}
