package me.catalysmrl.catamines.engine.rules;

import java.util.List;

/**
 * Runs rules in order: each rule whose match and conditions hold runs its actions; if the match holds but the
 * conditions (or its cooldown) don't, its {@code else} actions run instead. A {@code final} rule that ran either
 * stops the rest. The caller passes rules from most to least specific (block entry, step, variant, mine).
 */
public final class RuleEvaluator {

    /** A compiled rule for a context type {@code C}. */
    public interface Rule<C> {
        /** {@code match:} (a WorldEdit mask); true if the rule has none. */
        boolean matches(C context);

        /** {@code if:} conditions; true if the rule has none. */
        boolean conditionsHold(C context);

        void run(C context);

        /** Runs the {@code else:} actions; false if there are none. */
        default boolean runOtherwise(C context) {
            return false;
        }

        boolean isFinal();
    }

    private RuleEvaluator() {
    }

    /** @return how many rules ran (their actions or their {@code else} actions) */
    public static <C> int run(List<? extends Rule<C>> rules, C context) {
        int ran = 0;
        for (Rule<C> rule : rules) {
            if (!rule.matches(context))
                continue;
            if (rule.conditionsHold(context))
                rule.run(context);
            else if (!rule.runOtherwise(context))
                continue;
            ran++;
            if (rule.isFinal())
                break;
        }
        return ran;
    }
}
