package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * The {@code on-<trigger>} lists of one level (mine, variant, step or block entry).
 *
 * @param rules trigger name ({@code break}, {@code reset}, {@code warning}) → rules, in file order
 */
public record Triggers(Map<String, List<Rule>> rules) {

    /** Triggers that exist. Unknown {@code on-*} keys are errors, so typos like {@code on-brake} are caught. */
    public static final List<String> KNOWN = List.of("break", "reset", "warning");

    /** Triggers that only make sense on the mine itself (before a reset, no variant has been rolled yet). */
    public static final List<String> MINE_ONLY = List.of("warning");

    public static final Triggers NONE = new Triggers(Map.of());

    public Triggers {
        rules = Collections2.orderedCopy(rules);
    }

    public List<Rule> get(String trigger) {
        return rules.getOrDefault(trigger, List.of());
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /** With the rules of {@code trigger} replaced; an empty list removes the trigger. */
    public Triggers with(String trigger, List<Rule> list) {
        java.util.LinkedHashMap<String, List<Rule>> copy = new java.util.LinkedHashMap<>(rules);
        if (list.isEmpty())
            copy.remove(trigger);
        else
            copy.put(trigger, List.copyOf(list));
        return new Triggers(copy);
    }

    /**
     * Actions that run when the conditions hold. Lines are kept as written here and parsed by the rule engine.
     *
     * @param match      WorldEdit mask the block must match
     * @param conditions all must hold
     * @param actions    MythicMobs-style action lines, in order
     * @param isFinal    stop evaluating further rules if this one ran
     * @param at         {@code on-warning} only: how long before the reset the rule runs
     * @param cooldown   after running, the rule waits this long before it runs again (per player; for triggers
     *                   without a player, for the mine); null for none
     * @param shorthand  written as a single string in the file (kept when saving)
     */
    public record Rule(@Nullable String match, List<String> conditions, List<String> actions, boolean isFinal,
            List<Duration> at, @Nullable Duration cooldown, boolean shorthand) {

        public Rule {
            conditions = List.copyOf(conditions);
            actions = List.copyOf(actions);
            at = List.copyOf(at);
        }

        public static Rule shorthand(String action) {
            return new Rule(null, List.of(), List.of(action), false, List.of(), null, true);
        }

        public Rule withMatch(@Nullable String match) {
            return new Rule(match, conditions, actions, isFinal, at, cooldown, shorthand);
        }

        public Rule withConditions(List<String> conditions) {
            return new Rule(match, conditions, actions, isFinal, at, cooldown, shorthand);
        }

        public Rule withActions(List<String> actions) {
            return new Rule(match, conditions, actions, isFinal, at, cooldown, shorthand);
        }

        public Rule withFinal(boolean isFinal) {
            return new Rule(match, conditions, actions, isFinal, at, cooldown, shorthand);
        }

        public Rule withAt(List<Duration> at) {
            return new Rule(match, conditions, actions, isFinal, at, cooldown, shorthand);
        }

        public Rule withCooldown(@Nullable Duration cooldown) {
            return new Rule(match, conditions, actions, isFinal, at, cooldown, shorthand);
        }
    }
}
