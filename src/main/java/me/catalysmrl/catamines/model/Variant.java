package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * One possible outcome of a reset: steps that run together.
 *
 * @param weight relative weight when variants roll {@code weighted}
 */
public record Variant(double weight, List<Step> steps, RollMode stepsRoll, Triggers triggers) {

    public static final double DEFAULT_WEIGHT = 1;

    public Variant {
        steps = Collections2.copy(steps);
        Objects.requireNonNull(stepsRoll);
        Objects.requireNonNull(triggers);
    }

    public Variant withStep(int index, Step step) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        copy.set(index, step);
        return new Variant(weight, copy, stepsRoll, triggers);
    }

    public Variant withWeight(double weight) {
        return new Variant(weight, steps, stepsRoll, triggers);
    }

    /** With {@code step} added at the end (it runs last). */
    public Variant withAddedStep(Step step) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        copy.add(step);
        return new Variant(weight, copy, stepsRoll, triggers);
    }

    public Variant withoutStep(int index) {
        java.util.List<Step> copy = new java.util.ArrayList<>(steps);
        copy.remove(index);
        return new Variant(weight, copy, stepsRoll, triggers);
    }

    public Variant withStepsRoll(RollMode stepsRoll) {
        return new Variant(weight, steps, stepsRoll, triggers);
    }

    public Variant withTriggers(Triggers triggers) {
        return new Variant(weight, steps, stepsRoll, triggers);
    }
}
