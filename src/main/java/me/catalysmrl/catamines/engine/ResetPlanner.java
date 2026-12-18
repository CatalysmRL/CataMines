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
 * {@code chance} (for {@code weighted}, the chance is the weight). Steps rolled {@code all} still roll their chance,
 * so a step with chance 10 runs in one of ten resets.
 */
public final class ResetPlanner {

    /** Cycle position key for the mine's variants. Steps use {@code "variant:<name>"}. */
    public static final String VARIANTS_CYCLE = "variants";

    /** The key of a variant's step cycle position. */
    public static String stepsCycleKey(String variant) {
        return "variant:" + variant;
    }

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
        for (int v : pickedVariants.indices())
            rollSteps(names.get(v), variants.get(v), cycles, random, steps);
        return new ResetPlan(steps);
    }

    /**
     * A plan with only {@code variant} (it must exist), its steps rolled as usual. The mine's variant cycle doesn't
     * move.
     */
    public static ResetPlan planVariant(MineDefinition mine, String variant, Map<String, Integer> cycles,
            RandomGenerator random) {
        List<ResetPlan.StepRef> steps = new ArrayList<>();
        rollSteps(variant, mine.variants().get(variant), cycles, random, steps);
        return new ResetPlan(steps);
    }

    /**
     * Whether every step of {@code plan} still exists in {@code mine} (it may have been edited since). An empty plan
     * never fits: blocks may have been added since.
     */
    public static boolean fits(ResetPlan plan, MineDefinition mine) {
        return !plan.steps().isEmpty() && plan.steps().stream().allMatch(ref -> ref.resolve(mine).isPresent());
    }

    private static void rollSteps(String name, Variant variant, Map<String, Integer> cycles, RandomGenerator random,
            List<ResetPlan.StepRef> steps) {
        String key = stepsCycleKey(name);
        // "all" runs every step in order, each with its own chance (100 = always): like "each"
        RollMode stepsRoll = variant.stepsRoll().kind() == RollMode.Kind.ALL ? RollMode.EACH : variant.stepsRoll();
        Roller.Result pickedSteps = Roller.roll(stepsRoll, variant.steps(), Step::chance,
                cycles.getOrDefault(key, 0), random);
        updateCycle(cycles, key, variant.stepsRoll(), pickedSteps);
        for (int s : pickedSteps.indices())
            steps.add(new ResetPlan.StepRef(name, s));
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
