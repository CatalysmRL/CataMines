package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sk89q.worldedit.IncompleteRegionException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.worldedit.Regions;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * {@code /cm region add <mine> <name> [schematic]}: a new region from your WorldEdit selection (or a schematic placed
 * where you stand). {@code /cm region remove <mine:region>}: removes a region no step uses.
 * {@code /cm region cut <mine:region> below|above <y|here>}: cuts a sphere region, like a dome on the ground.
 */
public class RegionCommand extends SubCommand {

    public RegionCommand(CataMines plugin) {
        super(plugin, "region", Message.REGION_USAGE, Message.REGION_DESCRIPTION, "regions");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(Commands.literal("add").then(target(MineTargetArgument.Kind.MINE)
                        .then(argument("name", StringArgumentType.word())
                                .executes(ctx -> add(ctx, null))
                                .then(argument("schematic", StringArgumentType.string())
                                        .suggests((ctx, builder) -> {
                                            Schematics.suggest(plugin, ctx.getSource().getSender(), builder);
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> add(ctx, StringArgumentType.getString(ctx, "schematic")))))))
                .then(Commands.literal("remove").then(target(MineTargetArgument.Kind.REGION).executes(this::remove)))
                .then(Commands.literal("rename").then(single(MineTargetArgument.Kind.REGION)
                        .then(argument("name", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    CommandTarget target = typedTarget(ctx);
                                    if (target != null)
                                        suggestCurrent(builder, target.second());
                                    return builder.buildFuture();
                                })
                                .executes(this::rename))))
                .then(Commands.literal("cut").then(target(MineTargetArgument.Kind.REGION)
                        .then(Commands.literal("none").executes(ctx -> cut(ctx, null, 0)))
                        .then(side("below"))
                        .then(side("above"))));
    }

    /** Renames a region, with the steps that fill it and the rules that name it. */
    private int rename(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String to = StringArgumentType.getString(ctx, "name");
        if (!MineReader.NAME.matcher(to).matches())
            throw fail(sender(ctx), Message.CREATE_INVALID_NAME);
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            String from = target.second();
            if (from == null)
                throw fail(sender, Message.INVALID_TARGET, target.raw());
            if (from.equals(to))
                return definition;
            if (definition.regions().containsKey(to))
                throw fail(sender, Message.REGION_EXISTS, mine.name(), to);
            Message.REGION_RENAMED.send(sender, mine.name(), from, to);
            return definition.withRegionRenamed(from, to);
        });
    }

    /**
     * {@code below <y>} keeps y and up, {@code above <y>} keeps y and down. {@code here}: from the player's feet up,
     * or from the block they stand on down.
     */
    private LiteralArgumentBuilder<CommandSourceStack> side(String side) {
        boolean below = side.equals("below");
        return Commands.literal(side)
                .then(Commands.literal("here").executes(ctx -> {
                    int feet = player(ctx).getLocation().getBlockY();
                    return cut(ctx, side, below ? feet : feet - 1);
                }))
                .then(argument("y", IntegerArgumentType.integer(-2048, 4096))
                        .executes(ctx -> cut(ctx, side, IntegerArgumentType.getInteger(ctx, "y"))));
    }

    /** Cuts a sphere region: {@code side} null removes the cut. */
    private int cut(CommandContext<CommandSourceStack> ctx, @Nullable String side, int y) throws CommandSyntaxException {
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            String name = target.second() != null ? target.second() : definition.regions().keySet().iterator().next();
            RegionDefinition region = definition.regions().get(name);
            if (region == null)
                throw fail(sender, Message.INVALID_TARGET, target.raw());
            if (!(region instanceof RegionDefinition.Ellipsoid sphere))
                throw fail(sender, Message.REGION_CUT_NOT_SPHERE);
            RegionDefinition.Ellipsoid cut = side == null ? sphere.withCut(null, null)
                    : side.equals("below") ? sphere.withCut(y, sphere.maxY()) : sphere.withCut(sphere.minY(), y);
            if (cut.lowestY() > cut.highestY()) {
                RegionDefinition.Ellipsoid whole = sphere.withCut(null, null);
                throw fail(sender, Message.REGION_CUT_EVERYTHING, name, String.valueOf(whole.lowestY()),
                        String.valueOf(whole.highestY()));
            }
            if (cut.cut())
                Message.REGION_CUT.send(sender, mine.name(), name, String.valueOf(cut.lowestY()),
                        String.valueOf(cut.highestY()));
            else
                Message.REGION_UNCUT.send(sender, mine.name(), name);
            return definition.withRegion(name, cut);
        });
    }

    private int add(CommandContext<CommandSourceStack> ctx, @Nullable String schematic) throws CommandSyntaxException {
        Player player = player(ctx);
        String name = StringArgumentType.getString(ctx, "name");
        if (!MineReader.NAME.matcher(name).matches())
            throw fail(player, Message.CREATE_INVALID_NAME);

        // Read once, the same for every target mine
        RegionDefinition region;
        if (schematic == null) {
            try {
                region = Regions.fromWorldEdit(Regions.selection(player))
                        .orElseThrow(() -> fail(player, Message.CREATE_UNSUPPORTED_SELECTION));
            } catch (IncompleteRegionException e) {
                throw fail(player, Message.CREATE_INCOMPLETE_REGION);
            }
        } else {
            region = Schematics.region(plugin, player, schematic, name);
        }

        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            if (definition.regions().containsKey(name))
                throw fail(sender, Message.REGION_EXISTS, mine.name(), name);
            Message.REGION_ADDED.send(sender, mine.name(), name, region.type());
            return definition.withRegion(name, region);
        });
    }

    private int remove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            String name = target.second();
            if (name == null || !definition.regions().containsKey(name))
                throw fail(sender, Message.INVALID_TARGET, target.raw());
            if (definition.regions().size() <= 1)
                throw fail(sender, Message.REGION_LAST, mine.name());
            List<String> users = definition.variants().entrySet().stream()
                    .filter(e -> e.getValue().steps().stream().anyMatch(s -> s.region().equals(name)))
                    .map(Map.Entry::getKey).toList();
            if (!users.isEmpty())
                throw fail(sender, Message.REGION_IN_USE, name, String.join(", ", users));
            Message.REGION_REMOVED.send(sender, mine.name(), name);
            return definition.withoutRegion(name);
        });
    }

}
