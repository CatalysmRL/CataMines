package me.catalysmrl.catamines.commands.mine;

import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Resolves {@code mine[:variant[:region]]} to steps.
 * <ul>
 *   <li>No variant: the mine's first variant. No region: that variant's first step with a block list.</li>
 *   <li>A named or {@code *} variant/region: every matching step.</li>
 * </ul>
 */
final class StepTargets {

    record Located(String variant, int index, Step step) {
    }

    private StepTargets() {
    }

    static List<Located> resolve(MineDefinition mine, CommandTarget target) {
        return resolve(mine, target, step -> step.content() instanceof Step.Blocks);
    }

    /** @param byDefault which step counts when no region is given (the variant's first one that matches) */
    static List<Located> resolve(MineDefinition mine, CommandTarget target,
            java.util.function.Predicate<Step> byDefault) {
        List<Located> result = new ArrayList<>();
        boolean defaultVariant = target.second() == null;
        for (Map.Entry<String, Variant> entry : mine.variants().entrySet()) {
            if (!CommandTarget.matches(target.second(), entry.getKey()))
                continue;
            List<Step> steps = entry.getValue().steps();
            for (int i = 0; i < steps.size(); i++) {
                Step step = steps.get(i);
                if (target.third() == null) {
                    if (byDefault.test(step)) {
                        result.add(new Located(entry.getKey(), i, step));
                        break;
                    }
                } else if (CommandTarget.matches(target.third(), step.region())) {
                    result.add(new Located(entry.getKey(), i, step));
                }
            }
            if (defaultVariant)
                break;
        }
        return result;
    }

    /** Replaces the given steps' block lists. */
    static MineDefinition update(MineDefinition mine, List<Located> steps,
            UnaryOperator<List<me.catalysmrl.catamines.model.BlockEntry>> change) {
        MineDefinition result = mine;
        for (Located located : steps) {
            if (!(located.step().content() instanceof Step.Blocks blocks))
                continue;
            Variant variant = result.variants().get(located.variant());
            Step updated = located.step().withContent(new Step.Blocks(change.apply(new ArrayList<>(blocks.entries()))));
            result = result.withVariant(located.variant(), variant.withStep(located.index(), updated));
        }
        return result;
    }
}
