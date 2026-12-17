package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * One possible outcome of a reset: steps that run together.
 *
 * @param weight relative weight when variants roll {@code weighted}
 * @param icon   the item shown for it in the menus, or null for one picked from its steps
 */
public record Variant(double weight, List<Step> steps, RollMode stepsRoll, Triggers triggers,
        @Nullable String icon) {

    public static final double DEFAULT_WEIGHT = 1;

    public Variant {
        steps = Collections2.copy(steps);
        Objects.requireNonNull(stepsRoll);
        Objects.requireNonNull(triggers);
    }

    /** Without an own icon: the menus pick one from its steps. */
    public Variant(double weight, List<Step> steps, RollMode stepsRoll, Triggers triggers) {
        this(weight, steps, stepsRoll, triggers, null);
    }

    public Variant withIcon(@Nullable String icon) {
        return new Variant(weight, steps, stepsRoll, triggers, icon);
    }

    public Variant withStep(int index, Step step) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        copy.set(index, step);
        return new Variant(weight, copy, stepsRoll, triggers, icon);
    }

    public Variant withWeight(double weight) {
        return new Variant(weight, steps, stepsRoll, triggers, icon);
    }

    /** With {@code step} added at the end (it runs last). */
    public Variant withAddedStep(Step step) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        copy.add(step);
        return new Variant(weight, copy, stepsRoll, triggers, icon);
    }

    /** With two steps swapped, to change the order they run in. */
    public Variant withStepsSwapped(int a, int b) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        java.util.Collections.swap(copy, a, b);
        return new Variant(weight, copy, stepsRoll, triggers, icon);
    }

    public Variant withoutStep(int index) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        copy.remove(index);
        return new Variant(weight, copy, stepsRoll, triggers, icon);
    }

    public Variant withStepsRoll(RollMode stepsRoll) {
        return new Variant(weight, steps, stepsRoll, triggers, icon);
    }

    public Variant withSteps(List<Step> steps) {
        return new Variant(weight, steps, stepsRoll, triggers, icon);
    }

    public Variant withTriggers(Triggers triggers) {
        return new Variant(weight, steps, stepsRoll, triggers, icon);
    }
}
