package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.MineDefinition;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * {@code /cm hologram add|remove|text <mine>}: floating text at a mine, at the player's eye height. {@code remove}
 * and {@code text} change the mine's hologram nearest to the player (within {@value #NEAR} blocks).
 */
public class HologramCommand extends SubCommand {

    private static final double NEAR = 10;

    public HologramCommand(CataMines plugin) {
        super(plugin, "hologram", Message.HOLOGRAM_USAGE, Message.HOLOGRAM_DESCRIPTION, "holo");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(Commands.literal("add").then(mine().executes(this::add)))
                .then(Commands.literal("remove").then(mine().executes(this::remove)))
                .then(Commands.literal("text").then(mine()
                        .then(argument("lines", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> {
                                    if ("default".startsWith(b.getRemainingLowerCase()))
                                        b.suggest("default");
                                    return b.buildFuture();
                                })
                                .executes(this::text))));
    }

    private RequiredArgumentBuilder<CommandSourceStack, CommandTarget> mine() {
        return argument(TARGET, new MineTargetArgument(registry(), this, MineTargetArgument.Kind.MINE, false));
    }

    private int add(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        Location at = player.getEyeLocation();
        return forEachTarget(ctx, (sender, mine, target) -> {
            List<Hologram> holograms = new ArrayList<>(mine.definition().holograms());
            holograms.add(new Hologram(at.getWorld().getName(), round(at.getX()), round(at.getY()),
                    round(at.getZ()), List.of()));
            Message.HOLOGRAM_ADDED.send(sender, mine.name());
            return mine.definition().withHolograms(holograms);
        });
    }

    private int remove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            int index = nearest(definition, player);
            if (index < 0)
                throw fail(sender, Message.HOLOGRAM_NONE_NEAR, mine.name(), String.valueOf((int) NEAR));
            List<Hologram> holograms = new ArrayList<>(definition.holograms());
            holograms.remove(index);
            Message.HOLOGRAM_REMOVED.send(sender, mine.name());
            return definition.withHolograms(holograms);
        });
    }

    /** {@code text <mine> line 1|line 2}, or {@code default} for the language file's lines. */
    private int text(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        String written = StringArgumentType.getString(ctx, "lines").trim();
        List<String> lines = written.equalsIgnoreCase("default") ? List.of()
                : Arrays.stream(written.split("\\|", -1)).map(String::strip).toList();
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            int index = nearest(definition, player);
            if (index < 0)
                throw fail(sender, Message.HOLOGRAM_NONE_NEAR, mine.name(), String.valueOf((int) NEAR));
            List<Hologram> holograms = new ArrayList<>(definition.holograms());
            holograms.set(index, holograms.get(index).withLines(lines));
            (lines.isEmpty() ? Message.HOLOGRAM_TEXT_DEFAULT : Message.HOLOGRAM_TEXT).send(sender, mine.name());
            return definition.withHolograms(holograms);
        });
    }

    /** The index of the mine's hologram nearest to the player, or -1 if none is within {@link #NEAR} blocks. */
    private static int nearest(MineDefinition definition, Player player) {
        Location at = player.getLocation();
        int best = -1;
        double bestDistance = NEAR * NEAR;
        for (int i = 0; i < definition.holograms().size(); i++) {
            Hologram h = definition.holograms().get(i);
            if (!h.world().equals(at.getWorld().getName()))
                continue;
            double d = h.distanceSquared(at.getX(), at.getY() + 1, at.getZ());
            if (d <= bestDistance) {
                best = i;
                bestDistance = d;
            }
        }
        return best;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
