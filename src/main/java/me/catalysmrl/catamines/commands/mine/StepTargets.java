package me.catalysmrl.catamines.commands.mine;

import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Resolves {@code mine[:variant[:region[#n]]]} to steps.
 * <ul>
 *   <li>No variant: the mine's first variant. No region: that variant's first step with a block list.</li>
 *   <li>A named or {@code *} variant/region: every matching step.</li>
 *   <li>{@code region#2}: only the 2nd step of each variant that fills the region.</li>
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
            Predicate<Step> byDefault) {
        List<Located> result = new ArrayList<>();
        boolean defaultVariant = target.second() == null;
        String region = CommandTarget.stepRegion(target.third());
        int number = CommandTarget.stepNumber(target.third());
        for (Map.Entry<String, Variant> entry : mine.variants().entrySet()) {
            if (!CommandTarget.matches(target.second(), entry.getKey()))
                continue;
            List<Step> steps = entry.getValue().steps();
            int seen = 0;
            for (int i = 0; i < steps.size(); i++) {
                Step step = steps.get(i);
                if (target.third() == null) {
                    if (byDefault.test(step)) {
                        result.add(new Located(entry.getKey(), i, step));
                        break;
                    }
                } else if (CommandTarget.matches(region, step.region())) {
                    seen++;
                    if (number == 0 || number == seen)
                        result.add(new Located(entry.getKey(), i, step));
                }
            }
            if (defaultVariant)
                break;
        }
        return result;
    }

    /**
     * Where a step is, as typed in commands: {@code mine:variant:region}, with {@code #n} if several steps of the
     * variant fill that region.
     */
    static String address(String mine, MineDefinition definition, Located located) {
        List<Step> steps = definition.variants().get(located.variant()).steps();
        String region = located.step().region();
        int number = 0;
        int count = 0;
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).region().equals(region)) {
                count++;
                if (i == located.index())
                    number = count;
            }
        }
        return mine + ":" + located.variant() + ":" + region + (count > 1 ? "#" + number : "");
    }

    /** Replaces the given steps' block lists. */
    static MineDefinition update(MineDefinition mine, List<Located> steps,
            UnaryOperator<List<BlockEntry>> change) {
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
