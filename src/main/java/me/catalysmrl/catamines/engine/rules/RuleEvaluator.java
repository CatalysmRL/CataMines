package me.catalysmrl.catamines.engine.rules;

import java.util.List;

/**
 * Runs rules in order: each rule whose match and conditions hold runs; a {@code final} rule that ran stops the
 * rest. The caller passes rules from most to least specific (block entry, step, variant, mine).
 */
public final class RuleEvaluator {

    /** A compiled rule for a context type {@code C}. */
    public interface Rule<C> {
        /** {@code match:} (a WorldEdit mask); true if the rule has none. */
        boolean matches(C context);

        /** {@code if:} conditions; true if the rule has none. */
        boolean conditionsHold(C context);

        void run(C context);

        boolean isFinal();
    }

    private RuleEvaluator() {
    }

    /** @return how many rules ran */
    public static <C> int run(List<? extends Rule<C>> rules, C context) {
        int ran = 0;
        for (Rule<C> rule : rules) {
            if (!rule.matches(context) || !rule.conditionsHold(context))
                continue;
            rule.run(context);
            ran++;
            if (rule.isFinal())
                break;
        }
        return ran;
    }
}
