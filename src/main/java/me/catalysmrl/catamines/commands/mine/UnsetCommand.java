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
import me.catalysmrl.catamines.utils.message.Message;

import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** {@code /cm unset <mine[:variant[:region]]> <block>}: removes a block from block lists. */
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
                                for (StepTargets.Located step : StepTargets.resolve(mine.definition(), target))
                                    if (step.step().content() instanceof Step.Blocks list)
                                        list.entries().forEach(e -> blocks.add(e.block()));
                            String partial = builder.getRemainingLowerCase();
                            blocks.stream().filter(b -> b.toLowerCase(Locale.ROOT).startsWith(partial))
                                    .forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            String block = StringArgumentType.getString(ctx, "block");
                            return forEachTarget(ctx, (sender, mine, target) -> {
                                MineDefinition definition = mine.definition();
                                List<StepTargets.Located> steps = StepTargets.resolve(definition, target);
                                boolean present = steps.stream().anyMatch(s -> s.step().content() instanceof Step.Blocks b
                                        && SetCommand.indexOf(b.entries(), block) >= 0);
                                if (!present)
                                    throw fail(sender, Message.UNSET_NOT_FOUND, mine.name(), block);
                                MineDefinition updated = StepTargets.update(definition, steps, entries -> {
                                    entries.removeIf((BlockEntry e) -> e.block().equalsIgnoreCase(block));
                                    return entries;
                                });
                                Message.UNSET_SUCCESS.send(sender, mine.name(), block);
                                return updated;
                            });
                        })));
    }
}
