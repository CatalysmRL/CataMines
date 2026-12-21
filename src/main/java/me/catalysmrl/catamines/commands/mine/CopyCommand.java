package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.undo.UndoManager;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.worldedit.Regions;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;

/**
 * {@code /cm copy <mine> <new-name> [here]}: a new mine with everything of another one (blocks, variants, rules,
 * settings, reset conditions, holograms) at a new place:
 * <ul>
 *   <li>without {@code here}: its first region becomes the player's WorldEdit selection, other regions and
 *       holograms move along (they keep their place next to the first region's lowest corner)</li>
 *   <li>{@code here}: the whole mine moves so the middle of its first region's floor is where the player stands</li>
 * </ul>
 * The copy resets right away, so it's filled.
 */
public class CopyCommand extends SubCommand {

    public CopyCommand(CataMines plugin) {
        super(plugin, "copy", Message.COPY_USAGE, Message.COPY_DESCRIPTION, "clone");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(argument(TARGET, new MineTargetArgument(registry(), this, MineTargetArgument.Kind.MINE, false))
                .then(argument("name", StringArgumentType.word())
                        .executes(ctx -> copy(ctx, false))
                        .then(Commands.literal("here").executes(ctx -> copy(ctx, true)))));
    }

    private int copy(CommandContext<CommandSourceStack> ctx, boolean here) throws CommandSyntaxException {
        Player player = player(ctx);
        Mine source = mine(ctx);
        String name = StringArgumentType.getString(ctx, "name");
        if (!MineReader.NAME.matcher(name).matches())
            throw fail(player, Message.CREATE_INVALID_NAME);
        if (registry().contains(name))
            throw fail(player, Message.CREATE_MINE_EXISTS, name);
        if (!canUse(player, name))
            throw fail(player, Message.NO_PERMISSION);

        MineDefinition from = source.definition();
        String firstName = from.regions().keySet().iterator().next();
        Region first;
        try {
            first = plugin.getResetter().compile(source).regions().get(firstName).region();
        } catch (CompiledMine.CompileException e) {
            throw fail(player, Message.COPY_FAILED, source.name(), String.join("; ", e.problems()));
        }
        BlockVector3 min = first.getMinimumPoint();
        BlockVector3 max = first.getMaximumPoint();

        Map<String, RegionDefinition> regions = new LinkedHashMap<>();
        String world;
        int dx, dy, dz;
        if (here) {
            Location at = player.getLocation();
            world = at.getWorld().getName();
            dx = at.getBlockX() - Math.floorDiv(min.x() + max.x(), 2);
            dy = at.getBlockY() - min.y();
            dz = at.getBlockZ() - Math.floorDiv(min.z() + max.z(), 2);
        } else {
            if (from.regions().get(firstName) instanceof RegionDefinition.Schematic)
                throw fail(player, Message.COPY_SCHEMATIC, source.name());
            Region selection;
            try {
                selection = Regions.selection(player);
            } catch (IncompleteRegionException e) {
                throw fail(player, Message.CREATE_INCOMPLETE_REGION);
            }
            RegionDefinition selected = Regions.fromWorldEdit(selection)
                    .orElseThrow(() -> fail(player, Message.CREATE_UNSUPPORTED_SELECTION));
            world = selected.world();
            BlockVector3 newMin = selection.getMinimumPoint();
            dx = newMin.x() - min.x();
            dy = newMin.y() - min.y();
            dz = newMin.z() - min.z();
            // A sphere keeps its cut, at the same height above its bottom
            if (from.regions().get(firstName) instanceof RegionDefinition.Ellipsoid old && old.cut()
                    && selected instanceof RegionDefinition.Ellipsoid sphere) {
                int shift = sphere.center().y() - old.center().y();
                selected = sphere.withCut(old.minY() == null ? null : old.minY() + shift,
                        old.maxY() == null ? null : old.maxY() + shift);
            }
            regions.put(firstName, selected);
        }
        for (Map.Entry<String, RegionDefinition> e : from.regions().entrySet())
            regions.putIfAbsent(e.getKey(), e.getValue().moved(world, dx, dy, dz));
        List<Hologram> holograms = new ArrayList<>();
        for (Hologram h : from.holograms())
            holograms.add(h.moved(world, dx, dy, dz));

        MineDefinition copy = new MineDefinition(name, name, regions, from.variants(), from.variantsRoll(),
                from.reset(), from.triggers(), from.settings(), from.icon(), holograms, from.drops(),
                from.blockSettings());
        try {
            registry().create(copy);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save mine " + name, e);
            throw fail(player, Message.SAVE_FAILED, name);
        }
        UndoManager.record(player, Collections.singletonMap(name, null), "/" + ctx.getInput());
        Message.COPY_SUCCESS.send(player, source.name(), name);

        registry().get(name).ifPresent(mine -> plugin.getResetter().reset(mine, ResetCause.COMMAND)
                .whenComplete((result, error) -> {
                    Throwable cause = error instanceof CompletionException
                            ? error.getCause() : error;
                    if (cause instanceof CompiledMine.CompileException compile)
                        Message.RESET_FAILED.send(player, name, String.join("; ", compile.problems()));
                }));
        return Command.SINGLE_SUCCESS;
    }
}
