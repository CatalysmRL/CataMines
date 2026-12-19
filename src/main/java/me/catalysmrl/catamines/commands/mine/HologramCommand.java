package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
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
import me.catalysmrl.catamines.gui.HologramsMenu;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.MineDefinition;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * {@code /cm hologram add <mine> [preset] | edit|move|remove <mine> [number] | text <mine> <lines> |
 * preset <mine> <preset|none>}: floating text at a mine, at the player's eye height. Everything but {@code add}
 * changes hologram {@code number} of the mine or the one nearest to the player (within {@value #NEAR} blocks);
 * {@code edit} opens its menu, or the mine's holograms menu if none is near.
 */
public class HologramCommand extends SubCommand {

    private static final double NEAR = 10;

    public HologramCommand(CataMines plugin) {
        super(plugin, "hologram", Message.HOLOGRAM_USAGE, Message.HOLOGRAM_DESCRIPTION, "holo");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(Commands.literal("add").then(mine().executes(ctx -> add(ctx, null))
                        .then(preset(false).executes(ctx -> add(ctx, StringArgumentType.getString(ctx, "preset"))))))
                .then(Commands.literal("remove").then(mine().executes(ctx -> remove(ctx, 0))
                        .then(number().executes(ctx -> remove(ctx, number(ctx))))))
                .then(Commands.literal("move").then(mine().executes(ctx -> move(ctx, 0))
                        .then(number().executes(ctx -> move(ctx, number(ctx))))))
                .then(Commands.literal("edit").then(mine().executes(ctx -> edit(ctx, 0))
                        .then(number().executes(ctx -> edit(ctx, number(ctx))))))
                .then(Commands.literal("preset").then(mine().then(preset(true).executes(this::preset))))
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

    /** A preset of holograms.yml, suggested by name. */
    private RequiredArgumentBuilder<CommandSourceStack, String> preset(boolean none) {
        return argument("preset", StringArgumentType.word()).suggests((ctx, b) -> {
            List<String> names = new ArrayList<>(presets());
            if (none)
                names.addFirst("none");
            for (String name : names) {
                if (name.startsWith(b.getRemainingLowerCase()))
                    b.suggest(name);
            }
            return b.buildFuture();
        });
    }

    private Set<String> presets() {
        return plugin.getResetter().defaults().hologramPresets().keySet();
    }

    /** The typed preset if holograms.yml has it (null for none). */
    private @Nullable String checkPreset(CommandSender sender, @Nullable String typed) throws CommandSyntaxException {
        if (typed == null || typed.equalsIgnoreCase("none"))
            return null;
        String preset = typed.toLowerCase(Locale.ROOT);
        if (!presets().contains(preset))
            throw fail(sender, Message.HOLOGRAM_UNKNOWN_PRESET, typed,
                    presets().isEmpty() ? "-" : String.join(", ", presets()));
        return preset;
    }

    private int add(CommandContext<CommandSourceStack> ctx, @Nullable String typed) throws CommandSyntaxException {
        Player player = player(ctx);
        String preset = checkPreset(player, typed);
        Location at = player.getEyeLocation();
        return forEachTarget(ctx, (sender, mine, target) -> {
            List<Hologram> holograms = new ArrayList<>(mine.definition().holograms());
            holograms.add(Hologram.at(at.getWorld().getName(), round(at.getX()), round(at.getY()),
                    round(at.getZ()), preset));
            Message.HOLOGRAM_ADDED.send(sender, mine.name());
            return mine.definition().withHolograms(holograms);
        });
    }

    /** A hologram's number (1 = the first of the mine's list), suggested for the typed mine. */
    private RequiredArgumentBuilder<CommandSourceStack, Integer> number() {
        return argument("number", IntegerArgumentType.integer(1)).suggests((ctx, b) -> {
            try {
                CommandTarget target = ctx.getArgument(TARGET, CommandTarget.class);
                int count = target.isGlobal() ? 0 : registry().get(target.mine())
                        .map(m -> m.definition().holograms().size()).orElse(0);
                for (int i = 1; i <= count; i++) {
                    if (String.valueOf(i).startsWith(b.getRemaining()))
                        b.suggest(i);
                }
            } catch (IllegalArgumentException e) {
                // no mine typed yet
            }
            return b.buildFuture();
        });
    }

    private static int number(CommandContext<CommandSourceStack> ctx) {
        return IntegerArgumentType.getInteger(ctx, "number");
    }

    /** The index of hologram {@code number} (from 1), or with 0 the one nearest to the player. */
    private static int pick(CommandSender sender, MineDefinition definition, Player player, int number)
            throws CommandSyntaxException {
        if (number == 0)
            return nearest(sender, definition, player);
        if (number > definition.holograms().size())
            throw fail(sender, Message.HOLOGRAM_NO_NUMBER, definition.name(), String.valueOf(number),
                    String.valueOf(definition.holograms().size()));
        return number - 1;
    }

    private int remove(CommandContext<CommandSourceStack> ctx, int number) throws CommandSyntaxException {
        Player player = player(ctx);
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            int index = pick(sender, definition, player, number);
            List<Hologram> holograms = new ArrayList<>(definition.holograms());
            holograms.remove(index);
            Message.HOLOGRAM_REMOVED.send(sender, mine.name());
            return definition.withHolograms(holograms);
        });
    }

    /** Moves a hologram to the player's eye height, like {@code add}. */
    private int move(CommandContext<CommandSourceStack> ctx, int number) throws CommandSyntaxException {
        Player player = player(ctx);
        Location at = player.getEyeLocation();
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            int index = pick(sender, definition, player, number);
            List<Hologram> holograms = new ArrayList<>(definition.holograms());
            holograms.set(index, holograms.get(index).movedTo(at.getWorld().getName(), round(at.getX()),
                    round(at.getY()), round(at.getZ())));
            Message.HOLOGRAM_MOVED.send(sender, mine.name());
            return definition.withHolograms(holograms);
        });
    }

    /**
     * Opens the menu of a hologram: number {@code number} (from 1), or with 0 the one nearest to the player, or the
     * mine's holograms if none is near.
     */
    private int edit(CommandContext<CommandSourceStack> ctx, int number) throws CommandSyntaxException {
        Player player = player(ctx);
        return forEachTarget(ctx, (sender, mine, target) -> {
            int index = number > 0 ? pick(sender, mine.definition(), player, number)
                    : nearestIndex(mine.definition(), player);
            HologramsMenu.open(plugin, player, mine.name(), index);
            return mine.definition();
        });
    }

    /** {@code preset <mine> <name|none>} for the nearest hologram. */
    private int preset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        String preset = checkPreset(player, StringArgumentType.getString(ctx, "preset"));
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            int index = nearest(sender, definition, player);
            List<Hologram> holograms = new ArrayList<>(definition.holograms());
            holograms.set(index, holograms.get(index).withPreset(preset));
            if (preset == null)
                Message.HOLOGRAM_PRESET_NONE.send(sender, mine.name());
            else
                Message.HOLOGRAM_PRESET.send(sender, mine.name(), preset);
            return definition.withHolograms(holograms);
        });
    }

    /** {@code text <mine> line 1|line 2}, or {@code default} for the preset's or default lines. */
    private int text(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        String written = StringArgumentType.getString(ctx, "lines").trim();
        List<String> lines = written.equalsIgnoreCase("default") ? List.of()
                : Arrays.stream(written.split("\\|", -1)).map(String::strip).toList();
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            int index = nearest(sender, definition, player);
            List<Hologram> holograms = new ArrayList<>(definition.holograms());
            holograms.set(index, holograms.get(index).edit(t -> t.withLines(Hologram.texts(lines))));
            (lines.isEmpty() ? Message.HOLOGRAM_TEXT_DEFAULT : Message.HOLOGRAM_TEXT).send(sender, mine.name());
            return definition.withHolograms(holograms);
        });
    }

    /** The index of the mine's hologram nearest to the player; fails if none is within {@link #NEAR} blocks. */
    private static int nearest(CommandSender sender, MineDefinition definition, Player player)
            throws CommandSyntaxException {
        int index = nearestIndex(definition, player);
        if (index < 0)
            throw fail(sender, Message.HOLOGRAM_NONE_NEAR, definition.name(), String.valueOf((int) NEAR));
        return index;
    }

    /** The index of the mine's hologram nearest to the player, or -1 if none is within {@link #NEAR} blocks. */
    private static int nearestIndex(MineDefinition definition, Player player) {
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
