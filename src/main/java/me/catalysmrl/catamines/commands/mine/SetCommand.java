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
import me.catalysmrl.catamines.command.argument.WorldEditBlockArgument;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.utils.message.Message;

import java.util.List;

/**
 * {@code /cm set <mine[:variant[:region]]> <block> [chance]}: adds a block to a block list, or changes the chance
 * of a block already in it. Chances are relative weights.
 */
public class SetCommand extends SubCommand {

    private static final double DEFAULT_CHANCE = 100;

    public SetCommand(CataMines plugin) {
        super(plugin, "set", Message.SET_USAGE, Message.SET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.STEP)
                // Commands.argument, not argument(): no forced server suggestions, so the client completes
                // block ids and states with its own vanilla block state logic.
                .then(Commands.argument("block", new WorldEditBlockArgument())
                        .executes(ctx -> set(ctx, DEFAULT_CHANCE))
                        .then(argument("chance", DoubleArgumentType.doubleArg(0.01))
                                .suggests((ctx, builder) -> {
                                    for (String s : new String[] { "100", "50", "25", "10", "5", "1" })
                                        if (s.startsWith(builder.getRemaining()))
                                            builder.suggest(s);
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> set(ctx, DoubleArgumentType.getDouble(ctx, "chance"))))));
    }

    private int set(CommandContext<CommandSourceStack> ctx, double chance) throws CommandSyntaxException {
        // Kept exactly as typed: it's stored as-is and re-parsed by WorldEdit, so NBT survives.
        String block = ctx.getArgument("block", String.class);

        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            List<StepTargets.Located> steps = StepTargets.resolve(definition, target);
            if (steps.isEmpty())
                throw fail(sender, Message.SET_NO_STEP, target.raw());
            if (steps.stream().noneMatch(s -> s.step().content() instanceof Step.Blocks))
                throw fail(sender, Message.SET_PATTERN_STEP, target.raw());

            MineDefinition updated = StepTargets.update(definition, steps, entries -> {
                BlockEntry entry = new BlockEntry(block, chance, Triggers.NONE);
                int existing = indexOf(entries, block);
                if (existing >= 0)
                    entries.set(existing, new BlockEntry(block, chance, entries.get(existing).triggers()));
                else
                    entries.add(entry);
                return entries;
            });

            double total = StepTargets.resolve(updated, target).stream()
                    .filter(s -> s.step().content() instanceof Step.Blocks)
                    .findFirst()
                    .map(s -> ((Step.Blocks) s.step().content()).entries().stream().mapToDouble(BlockEntry::chance).sum())
                    .orElse(0.0);
            Message.SET_SUCCESS.send(sender, mine.name(), block, format(chance), format(total));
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
