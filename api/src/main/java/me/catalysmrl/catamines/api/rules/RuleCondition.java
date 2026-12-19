package me.catalysmrl.catamines.api.rules;

/**
 * A condition for rules, in {@code if:} or inline ({@code - give{...} @trigger ?mycondition{level=5}}). Register it
 * with {@link me.catalysmrl.catamines.api.CataMinesApi#registerCondition}.
 */
@FunctionalInterface
public interface RuleCondition {

    /** Whether it holds. {@link RuleCall#target()} is the action's target inline, the trigger in {@code if:}. */
    boolean test(RuleCall call);

    /** @throws IllegalArgumentException with a short message if the arguments are wrong (when a mine loads) */
    default void validate(RuleArguments args) {
    }
}
