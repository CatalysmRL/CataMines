package me.catalysmrl.catamines.engine.rules;

import java.util.List;

/**
 * A condition line with logic: {@code permission{p=vip} || <var.player.level> >= 10}, {@code a && (b || !c)}.
 * {@code &&} binds tighter than {@code ||}.
 */
public sealed interface ConditionTree {

    /** One condition, like {@code permission{p=vip}} or a comparison. */
    record Leaf(ActionLine.InlineCondition condition) implements ConditionTree {
    }

    /** All must hold. */
    record All(List<ConditionTree> parts) implements ConditionTree {
        public All {
            parts = List.copyOf(parts);
        }
    }

    /** At least one must hold. */
    record Any(List<ConditionTree> parts) implements ConditionTree {
        public Any {
            parts = List.copyOf(parts);
        }
    }

    /** Must not hold. */
    record Not(ConditionTree part) implements ConditionTree {
    }
}
