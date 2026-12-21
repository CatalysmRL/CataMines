package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.command.argument.WorldEditBlockArgument;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.lang.Message;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /cm set <mine[:variant[:region]]> <block> [weight]}: adds a block to a block list, or changes the weight
 * of a block already in it. Weights are relative: 2 and 1 make the first block twice as common.
 */
public class SetCommand extends SubCommand {

    private static final double DEFAULT_WEIGHT = 100;

    public SetCommand(CataMines plugin) {
        super(plugin, "set", Message.SET_USAGE, Message.SET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.STEP)
                // Commands.argument, not argument(): no forced server suggestions, so the client completes
                // block ids and states with its own vanilla block state logic.
                .then(Commands.argument("block", new WorldEditBlockArgument())
                        .executes(ctx -> set(ctx, DEFAULT_WEIGHT))
                        .then(argument("weight", DoubleArgumentType.doubleArg(0.01))
                                .suggests((ctx, builder) -> {
                                    suggestCurrent(builder, currentWeight(ctx));
                                    for (String s : new String[] { "100", "50", "25", "10", "5", "1" })
                                        if (s.startsWith(builder.getRemaining()))
                                            builder.suggest(s);
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> set(ctx, DoubleArgumentType.getDouble(ctx, "weight"))))));
    }

    /** The typed block's weight in the first step the target names, if it's already there. */
    private @Nullable String currentWeight(CommandContext<CommandSourceStack> ctx) {
        CommandTarget target = typedTarget(ctx);
        if (target == null || target.isGlobal())
            return null;
        String block;
        try {
            block = ctx.getArgument("block", String.class);
        } catch (IllegalArgumentException e) {
            return null;
        }
        MineDefinition definition = registry().get(target.mine()).map(m -> m.definition()).orElse(null);
        if (definition == null)
            return null;
        for (StepTargets.Located located : StepTargets.resolve(definition, target)) {
            if (located.step().content() instanceof Step.Blocks blocks) {
                int index = blocks.indexOf(block);
                return index < 0 ? null : format(blocks.entries().get(index).weight());
            }
        }
        return null;
    }

    private int set(CommandContext<CommandSourceStack> ctx, double weight) throws CommandSyntaxException {
        // Kept exactly as typed: it's stored as-is and re-parsed by WorldEdit, so NBT survives.
        String block = ctx.getArgument("block", String.class);
        if (!AdminPermission.allowsBlock(ctx.getSource().getSender(), block))
            throw fail(ctx.getSource().getSender(), Message.NO_NBT_PERMISSION);

        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            List<StepTargets.Located> steps = StepTargets.resolve(definition, target);
            if (steps.isEmpty())
                throw fail(sender, Message.SET_NO_STEP, target.raw());
            if (steps.stream().noneMatch(s -> s.step().content() instanceof Step.Blocks))
                throw fail(sender, Message.SET_PATTERN_STEP, target.raw());

            // Keeps the block's rules and drops when only its weight changes
            MineDefinition updated = StepTargets.update(definition, steps,
                    entries -> new ArrayList<>(new Step.Blocks(entries).withWeight(block, weight).entries()));

            // One line per changed step, each with its own total. A single step keeps it short: just the mine's name
            List<StepTargets.Located> changed = StepTargets.resolve(updated, target).stream()
                    .filter(s -> s.step().content() instanceof Step.Blocks).toList();
            for (StepTargets.Located step : changed) {
                double total = ((Step.Blocks) step.step().content()).entries().stream()
                        .mapToDouble(BlockEntry::weight).sum();
                Message.SET_SUCCESS.send(sender, changed.size() == 1 ? mine.name()
                        : StepTargets.address(mine.name(), updated, step), block, format(weight), format(total));
            }
            return updated;
        });
    }

    static int indexOf(List<BlockEntry> entries, String block) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).block().equalsIgnoreCase(block))
                return i;
        }
        return -1;
    }

    static String format(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
