package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;

import java.util.List;
import java.util.Optional;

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
    public Optional<StepRef> placedBy(MineDefinition mine, java.util.function.Predicate<String> regionContains) {
        for (int i = steps.size() - 1; i >= 0; i--) {
            StepRef ref = steps.get(i);
            Optional<Step> step = ref.resolve(mine);
            if (step.isPresent() && regionContains.test(step.get().region()))
                return Optional.of(ref);
        }
        return Optional.empty();
    }

    /** Variants that take part in this reset, in order, without duplicates. */
    public List<String> variants() {
        return steps.stream().map(StepRef::variant).distinct().toList();
    }
}
