package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.lang.Message;

import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * {@code /cm unset <mine[:variant[:region]]> <block|*>}: removes a block from block lists, or every block with
 * {@code *}. Without a variant it looks in every variant, without a region in every step.
 */
public class UnsetCommand extends SubCommand {

    public UnsetCommand(CataMines plugin) {
        super(plugin, "unset", Message.UNSET_USAGE, Message.UNSET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.STEP)
                .then(argument("block", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> {
                            // Suggest the blocks that are actually in the targeted steps
                            CommandTarget target = ctx.getArgument(TARGET, CommandTarget.class);
                            TreeSet<String> blocks = new TreeSet<>();
                            for (Mine mine : target.mines(registry()))
                                for (StepTargets.Located step : StepTargets.resolve(mine.definition(), everywhere(target)))
                                    if (step.step().content() instanceof Step.Blocks list)
                                        list.entries().forEach(e -> blocks.add(e.block()));
                            String partial = builder.getRemainingLowerCase();
                            if (!blocks.isEmpty() && CommandTarget.WILDCARD.startsWith(partial))
                                builder.suggest(CommandTarget.WILDCARD);
                            blocks.stream().filter(b -> b.toLowerCase(Locale.ROOT).startsWith(partial))
                                    .forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            String block = StringArgumentType.getString(ctx, "block");
                            return forEachTarget(ctx, (sender, mine, target) -> {
                                MineDefinition definition = mine.definition();
                                boolean all = CommandTarget.WILDCARD.equals(block);
                                List<StepTargets.Located> steps = StepTargets.resolve(definition, everywhere(target));
                                List<StepTargets.Located> having = steps.stream()
                                        .filter(s -> s.step().content() instanceof Step.Blocks b
                                                && (all ? !b.entries().isEmpty() : SetCommand.indexOf(b.entries(), block) >= 0))
                                        .toList();
                                if (having.isEmpty())
                                    throw all ? fail(sender, Message.UNSET_EMPTY, mine.name())
                                            : fail(sender, Message.UNSET_NOT_FOUND, mine.name(), block);
                                MineDefinition updated = StepTargets.update(definition, having, entries -> {
                                    entries.removeIf((BlockEntry e) -> all || e.block().equalsIgnoreCase(block));
                                    return entries;
                                });
                                // One line per step it was removed from, if there were several
                                for (StepTargets.Located step : having) {
                                    String where = having.size() == 1 ? mine.name()
                                            : StepTargets.address(mine.name(), definition, step);
                                    if (all)
                                        Message.UNSET_ALL.send(sender, where);
                                    else
                                        Message.UNSET_SUCCESS.send(sender, where, block);
                                }
                                return updated;
                            });
                        })));
    }

    /** The target with every variant and region it leaves out: a block is removed wherever it is in that scope. */
    private static CommandTarget everywhere(CommandTarget target) {
        return new CommandTarget(target.raw(), target.mine(),
                target.second() == null ? CommandTarget.WILDCARD : target.second(),
                target.third() == null ? CommandTarget.WILDCARD : target.third());
    }
}
