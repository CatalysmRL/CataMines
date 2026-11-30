package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/** The steps one reset runs, in order. Later steps overwrite earlier ones where regions overlap. */
public record ResetPlan(List<StepRef> steps) {

    public static final ResetPlan EMPTY = new ResetPlan(List.of());

    public ResetPlan {
        steps = List.copyOf(steps);
    }

    /** A step identified by its variant and position, so it can be stored and looked up again later. */
    public record StepRef(String variant, int index) {

        /** The step in {@code mine}, if it still exists (the mine may have been edited since). */
        public Optional<Step> resolve(MineDefinition mine) {
            Variant variant = mine.variants().get(this.variant);
            if (variant == null || index < 0 || index >= variant.steps().size())
                return Optional.empty();
            return Optional.of(variant.steps().get(index));
        }
    }

    /**
     * The step that placed a block: the last step of this plan whose region contains it (later steps overwrite
     * earlier ones).
     *
     * @param regionContains whether the named region contains the block
     */
    public Optional<StepRef> placedBy(MineDefinition mine, Predicate<String> regionContains) {
        for (int i = steps.size() - 1; i >= 0; i--) {
            StepRef ref = steps.get(i);
            Optional<Step> step = ref.resolve(mine);
            if (step.isPresent() && regionContains.test(step.get().region()))
                return Optional.of(ref);
        }
        return Optional.empty();
    }

    /**
     * Where a broken block most likely came from, for its rules. Usually the step that placed it ({@link #placedBy}),
     * but with {@code replace: air} blocks can be left over from earlier steps or earlier resets. So the first step
     * that contains the block and could have placed its type wins, looking at:
     * <ol>
     * <li>this plan's steps, last first (an earlier step's block survives a later {@code replace: air} step);</li>
     * <li>the other steps of this plan's variants, then the steps of every other variant in file order, last step
     * first (left over from an earlier reset);</li>
     * <li>if none could have placed it, the step that placed it by position, so its step, variant and mine rules
     * still fire.</li>
     * </ol>
     *
     * @param regionContains whether the named region contains the block
     * @param couldPlace whether a step could have placed the broken block's type (steps with a pattern or schematic
     *            always could)
     */
    public Optional<StepRef> sourceOf(MineDefinition mine, Predicate<String> regionContains,
            Predicate<StepRef> couldPlace) {
        for (int i = steps.size() - 1; i >= 0; i--) {
            if (matches(steps.get(i), mine, regionContains, couldPlace))
                return Optional.of(steps.get(i));
        }
        Set<String> order = new LinkedHashSet<>(variants());
        order.addAll(mine.variants().keySet());
        for (String name : order) {
            Variant variant = mine.variants().get(name);
            if (variant == null)
                continue;
            for (int i = variant.steps().size() - 1; i >= 0; i--) {
                StepRef ref = new StepRef(name, i);
                if (!steps.contains(ref) && matches(ref, mine, regionContains, couldPlace))
                    return Optional.of(ref);
            }
        }
        return placedBy(mine, regionContains);
    }

    private static boolean matches(StepRef ref, MineDefinition mine, Predicate<String> regionContains,
            Predicate<StepRef> couldPlace) {
        Optional<Step> step = ref.resolve(mine);
        return step.isPresent() && regionContains.test(step.get().region()) && couldPlace.test(ref);
    }

    /** Variants that take part in this reset, in order, without duplicates. */
    public List<String> variants() {
        return steps.stream().map(StepRef::variant).distinct().toList();
    }
}
