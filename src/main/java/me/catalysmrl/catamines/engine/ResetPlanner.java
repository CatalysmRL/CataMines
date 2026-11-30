package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Rolls a mine's variants, then each picked variant's steps, into a {@link ResetPlan}.
 * <p>
 * Weights: variants use {@code weight} (for {@code each}, the weight is the chance in percent); steps use
 * {@code chance} (for {@code weighted}, the chance is the weight).
 */
public final class ResetPlanner {

    /** Cycle position key for the mine's variants. Steps use {@code "variant:<name>"}. */
    public static final String VARIANTS_CYCLE = "variants";

    private ResetPlanner() {
    }

    /**
     * @param cycles stored cycle positions; updated in place for {@code cycle} roll modes
     */
    public static ResetPlan plan(MineDefinition mine, Map<String, Integer> cycles, RandomGenerator random) {
        List<String> names = new ArrayList<>(mine.variants().keySet());
        List<Variant> variants = new ArrayList<>(mine.variants().values());

        Roller.Result pickedVariants = Roller.roll(mine.variantsRoll(), variants, Variant::weight,
                cycles.getOrDefault(VARIANTS_CYCLE, 0), random);
        updateCycle(cycles, VARIANTS_CYCLE, mine.variantsRoll(), pickedVariants);

        List<ResetPlan.StepRef> steps = new ArrayList<>();
        for (int v : pickedVariants.indices()) {
            String name = names.get(v);
            Variant variant = variants.get(v);
            String key = "variant:" + name;
            Roller.Result pickedSteps = Roller.roll(variant.stepsRoll(), variant.steps(), Step::chance,
                    cycles.getOrDefault(key, 0), random);
            updateCycle(cycles, key, variant.stepsRoll(), pickedSteps);
            for (int s : pickedSteps.indices())
                steps.add(new ResetPlan.StepRef(name, s));
        }
        return new ResetPlan(steps);
    }

    private static void updateCycle(Map<String, Integer> cycles, String key, RollMode mode, Roller.Result result) {
        if (mode.kind() == RollMode.Kind.CYCLE)
            cycles.put(key, result.nextCycle());
    }

    /** Convenience for tests and one-off plans. */
    public static ResetPlan plan(MineDefinition mine, RandomGenerator random) {
        return plan(mine, new HashMap<>(), random);
    }
}
