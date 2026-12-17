package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * {@code /cm variant add <mine> <name> [copy-of]}: a new variant, empty (one block list on the first region, ready for
 * {@code /cm set <mine:name> <block>}) or a copy of another one. {@code remove}, {@code rename} and {@code weight}
 * take {@code <mine:variant>}.
 */
public class VariantCommand extends SubCommand {

    public VariantCommand(CataMines plugin) {
        super(plugin, "variant", Message.VARIANT_USAGE, Message.VARIANT_DESCRIPTION, "variants");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(Commands.literal("add").then(target(Kind.MINE)
                        .then(argument("name", StringArgumentType.word())
                                .executes(ctx -> add(ctx, null))
                                .then(argument("copy", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            CommandTarget target = typedTarget(ctx);
                                            if (target != null && !target.isGlobal())
                                                registry().get(target.mine()).ifPresent(mine -> mine.definition()
                                                        .variants().keySet().stream()
                                                        .filter(v -> v.startsWith(builder.getRemaining()))
                                                        .forEach(builder::suggest));
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> add(ctx, StringArgumentType.getString(ctx, "copy")))))))
                .then(Commands.literal("remove").then(single(Kind.VARIANT).executes(this::remove)))
                .then(Commands.literal("rename").then(single(Kind.VARIANT)
                        .then(argument("name", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    CommandTarget target = typedTarget(ctx);
                                    if (target != null)
                                        suggestCurrent(builder, target.second());
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    String to = StringArgumentType.getString(ctx, "name");
                                    return forEachTarget(ctx, (sender, mine, target) ->
                                            rename(registry(), sender, mine, variantOf(sender, target), to));
                                }))))
                .then(Commands.literal("weight").then(target(Kind.VARIANT)
                        .then(argument("weight", DoubleArgumentType.doubleArg(0))
                                .suggests((ctx, builder) -> {
                                    CommandTarget target = typedTarget(ctx);
                                    if (target != null && !target.isGlobal() && target.second() != null)
                                        registry().get(target.mine())
                                                .map(mine -> mine.definition().variants().get(target.second()))
                                                .ifPresent(v -> suggestCurrent(builder, SetCommand.format(v.weight())));
                                    return builder.buildFuture();
                                })
                                .executes(this::weight))));
    }

    private int add(CommandContext<CommandSourceStack> ctx, @Nullable String copyOf) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name");
        if (!MineReader.NAME.matcher(name).matches())
            throw fail(sender(ctx), Message.CREATE_INVALID_NAME);
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            if (definition.variants().containsKey(name))
                throw fail(sender, Message.RENAME_VARIANT_EXISTS, name);
            Variant variant;
            if (copyOf != null) {
                variant = definition.variants().get(copyOf);
                if (variant == null)
                    throw fail(sender, Message.VARIANT_NOT_FOUND, mine.name(), copyOf);
            } else {
                String region = definition.regions().keySet().iterator().next();
                variant = new Variant(Variant.DEFAULT_WEIGHT, List.of(new Step(region, new Step.Blocks(List.of()),
                        Step.DEFAULT_CHANCE, Triggers.NONE)), RollMode.ALL, Triggers.NONE);
            }
            if (copyOf == null)
                Message.VARIANT_ADDED.send(sender, mine.name(), name);
            else
                Message.VARIANT_COPIED.send(sender, mine.name(), name, copyOf);
            return definition.withVariant(name, variant);
        });
    }

    private int remove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return forEachTarget(ctx, (sender, mine, target) -> {
            String variant = variantOf(sender, target);
            MineDefinition definition = mine.definition();
            if (definition.variants().size() == 1)
                throw fail(sender, Message.VARIANT_LAST, mine.name());
            Message.VARIANT_REMOVED.send(sender, mine.name(), variant);
            return definition.withoutVariant(variant);
        });
    }

    private int weight(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        double weight = DoubleArgumentType.getDouble(ctx, "weight");
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition result = mine.definition();
            for (var entry : result.variants().entrySet()) {
                if (CommandTarget.matches(target.second(), entry.getKey()))
                    result = result.withVariant(entry.getKey(), entry.getValue().withWeight(weight));
            }
            Message.VARIANT_WEIGHT.send(sender, target.raw(), SetCommand.format(weight));
            return result;
        });
    }

    private static String variantOf(CommandSender sender, CommandTarget target) throws CommandSyntaxException {
        if (target.second() == null)
            throw fail(sender, Message.INVALID_TARGET, target.raw());
        return target.second();
    }

    /** Renames a variant; the last reset and the step cycles keep pointing at it. */
    static MineDefinition rename(MineRegistry registry, CommandSender sender, Mine mine, String from, String to)
            throws CommandSyntaxException {
        if (!MineReader.NAME.matcher(to).matches())
            throw fail(sender, Message.CREATE_INVALID_NAME);
        MineDefinition definition = mine.definition();
        if (from.equals(to))
            return definition;
        if (definition.variants().containsKey(to))
            throw fail(sender, Message.RENAME_VARIANT_EXISTS, to);
        mine.state().renameVariant(from, to);
        registry.saveState(mine);
        Message.RENAME_VARIANT_SUCCESS.send(sender, mine.name(), from, to);
        return definition.withVariantRenamed(from, to);
    }
}
