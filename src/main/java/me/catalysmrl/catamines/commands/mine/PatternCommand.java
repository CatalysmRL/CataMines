package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.sk89q.worldedit.WorldEdit;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.worldedit.PatternContent;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * {@code /cm pattern <mine[:variant[:region]]> <pattern>}: fills steps with a WorldEdit pattern (anything
 * {@code //set} takes) instead of a block list. Without a region it changes the variant's first step with blocks or
 * a pattern. A named region that no step of the variant fills yet gets a new step.
 */
public class PatternCommand extends SubCommand {

    private static final String[] EXAMPLES = { "##ores", "50%stone,50%andesite" };

    public PatternCommand(CataMines plugin) {
        super(plugin, "pattern", Message.PATTERN_USAGE, Message.PATTERN_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.STEP)
                .then(argument("pattern", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> {
                            suggestPatterns(builder);
                            return builder.buildFuture();
                        })
                        .executes(this::pattern)));
    }

    /** What WorldEdit suggests for {@code //set} (blocks, ##tags, percentages, ...), plus examples to start with. */
    private static void suggestPatterns(SuggestionsBuilder builder) {
        String typed = builder.getRemaining();
        if (typed.isEmpty()) {
            for (String example : EXAMPLES)
                builder.suggest(example);
        }
        try {
            for (String suggestion : WorldEdit.getInstance().getPatternFactory()
                    .getSuggestions(typed))
                builder.suggest(suggestion);
        } catch (RuntimeException | LinkageError e) {
            // No suggestions from this WorldEdit version: the examples above still help
        }
    }

    private int pattern(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String pattern = StringArgumentType.getString(ctx, "pattern").trim();
        if (!AdminPermission.allowsBlock(ctx.getSource().getSender(), pattern))
            throw fail(ctx.getSource().getSender(), Message.NO_NBT_PERMISSION);
        return forEachTarget(ctx, (sender, mine, target) -> {
            MineDefinition definition = mine.definition();
            List<StepTargets.Located> steps = StepTargets.resolve(definition, target,
                    step -> !(step.content() instanceof Step.Schematic));
            if (steps.isEmpty())
                return addStep(sender, definition, target, pattern, mine.name());

            MineDefinition result = definition;
            for (StepTargets.Located located : steps) {
                check(sender, definition, located.step().region(), pattern);
                Variant variant = result.variants().get(located.variant());
                result = result.withVariant(located.variant(), variant.withStep(located.index(),
                        located.step().withContent(PatternContent.of(pattern))));
            }
            Message.PATTERN_SUCCESS.send(sender, target.raw(), pattern);
            return result;
        });
    }

    /** No step yet: a named region (no wildcard) gets a new step at the end of the variant. */
    private MineDefinition addStep(CommandSender sender, MineDefinition definition,
            CommandTarget target, String pattern, String mineName) throws CommandSyntaxException {
        String region = target.third();
        String variantName = target.second() == null ? definition.variants().keySet().iterator().next()
                : target.second();
        Variant variant = definition.variants().get(variantName);
        if (region == null || CommandTarget.WILDCARD.equals(region) || variant == null
                || !definition.regions().containsKey(region))
            throw fail(sender, Message.SET_NO_STEP, target.raw());
        check(sender, definition, region, pattern);
        Message.PATTERN_ADDED.send(sender, mineName, variantName, region, pattern);
        return definition.withVariant(variantName, variant.withAddedStep(
                new Step(region, PatternContent.of(pattern), Step.DEFAULT_CHANCE, Triggers.NONE)));
    }

    private static void check(CommandSender sender, MineDefinition definition, String region,
            String pattern) throws CommandSyntaxException {
        RegionDefinition where = definition.regions().get(region);
        String problem = where == null ? null : CompiledMine.patternProblem(pattern, where.world());
        if (problem != null)
            throw fail(sender, Message.PATTERN_INVALID, pattern, problem);
    }
}
