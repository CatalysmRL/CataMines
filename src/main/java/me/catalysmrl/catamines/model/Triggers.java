package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The {@code on-<trigger>} lists of one level (mine, variant, step or block entry).
 *
 * @param rules trigger name ({@code break}, {@code reset}, {@code warning}) → rules, in file order
 */
public record Triggers(Map<String, List<Rule>> rules) {

    /** Where rules are attached. */
    public enum Level {
        MINE, VARIANT, STEP, BLOCK;

        @Override
        public String toString() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What a trigger's rules need besides {@code do}. */
    public enum Timing {
        /** Nothing. */
        NONE,
        /** {@code at: [60s, 10s]}: how long before the reset. */
        BEFORE_RESET,
        /** {@code at: [50%, 100, 0]}: when the blocks left drop to these percents or counts. */
        BLOCKS_LEFT,
        /** {@code every: 30s}. */
        EVERY
    }

    /**
     * A trigger: its name ({@code on-<name>}), the levels it can be used on and what its rules need.
     *
     * @param block whether it's about a block (so {@code match:} works)
     */
    public record Kind(String name, Set<Level> levels, Timing timing, boolean block) {
    }

    private static final Set<Level> ALL_LEVELS = EnumSet.allOf(Level.class);
    /** Mine-wide events: variant rules run while that variant is the mine's current one. */
    private static final Set<Level> MINE_AND_VARIANT = EnumSet.of(Level.MINE, Level.VARIANT);

    /** Every trigger, in the order menus show them. */
    public static final List<Kind> KINDS = List.of(
            new Kind("break", ALL_LEVELS, Timing.NONE, true),
            // The mine's break-requires stopped a break: one check for the whole mine
            new Kind("break-denied", MINE_AND_VARIANT, Timing.NONE, true),
            new Kind("hit", ALL_LEVELS, Timing.NONE, true),
            new Kind("place", MINE_AND_VARIANT, Timing.NONE, true),
            new Kind("interact", ALL_LEVELS, Timing.NONE, true),
            new Kind("enter", MINE_AND_VARIANT, Timing.NONE, false),
            new Kind("leave", MINE_AND_VARIANT, Timing.NONE, false),
            new Kind("kill", MINE_AND_VARIANT, Timing.NONE, false),
            new Kind("death", MINE_AND_VARIANT, Timing.NONE, false),
            new Kind("remaining", MINE_AND_VARIANT, Timing.BLOCKS_LEFT, false),
            new Kind("timer", MINE_AND_VARIANT, Timing.EVERY, false),
            // On a variant: only while it's the one the next reset will fill (rolled ahead)
            new Kind("warning", MINE_AND_VARIANT, Timing.BEFORE_RESET, false),
            new Kind("reset", ALL_LEVELS, Timing.NONE, false));

    /** Triggers about where a player or mob is: their rules can have {@code distance} and {@code region}. */
    public static final List<String> WITH_AREA = List.of("enter", "leave", "kill", "death");

    /** Triggers that exist. Unknown {@code on-*} keys are errors, so typos like {@code on-brake} are caught. */
    public static final List<String> KNOWN = KINDS.stream().map(Kind::name).toList();

    public static @Nullable Kind kind(String name) {
        for (Kind kind : KINDS) {
            if (kind.name().equals(name))
                return kind;
        }
        return null;
    }

    /** The triggers that can be used on {@code level}. */
    public static List<Kind> kinds(Level level) {
        return KINDS.stream().filter(kind -> kind.levels().contains(level)).toList();
    }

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

    /** The same rules, with {@code from} in their {@code regions} lists renamed to {@code to}. */
    public Triggers withRegionRenamed(String from, String to) {
        LinkedHashMap<String, List<Rule>> copy = new LinkedHashMap<>();
        rules.forEach((trigger, list) -> copy.put(trigger, list.stream()
                .map(rule -> rule.regions().contains(from) ? rule.withRegions(rule.regions().stream()
                        .map(region -> region.equals(from) ? to : region).toList()) : rule)
                .toList()));
        return new Triggers(copy);
    }

    /** With {@code trigger} set to no rules, which turns the default ones off ({@code on-reset: []}). */
    public Triggers withOff(String trigger) {
        LinkedHashMap<String, List<Rule>> copy = new LinkedHashMap<>(rules);
        copy.put(trigger, List.of());
        return new Triggers(copy);
    }

    /** With the rules of {@code trigger} replaced; an empty list removes the trigger. */
    public Triggers with(String trigger, List<Rule> list) {
        LinkedHashMap<String, List<Rule>> copy = new LinkedHashMap<>(rules);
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
     * @param elseActions run instead when the match holds but the conditions (or the cooldown) don't; may be empty
     * @param isFinal    stop evaluating further rules if this one ran
     * @param at         {@code on-warning} only: how long before the reset the rule runs
     * @param atLeft     {@code on-remaining} only: the blocks left (percents or counts) at which the rule runs
     * @param every      {@code on-timer} only: how often the rule runs; null elsewhere
     * @param cooldown   after running, the rule waits this long before it runs again (per player; for triggers
     *                   without a player, for the mine); null for none
     * @param distance   {@link #WITH_AREA} only: blocks around the mine the rule watches instead of
     *                   the mine itself (it fires when the player comes that close or goes further away); null for
     *                   the mine itself
     * @param regions    {@link #WITH_AREA} only: the regions the rule watches; empty for the whole mine
     * @param shorthand  written as a single string in the file (kept when saving)
     */
    public record Rule(@Nullable String match, List<String> conditions, List<String> actions,
            List<String> elseActions, boolean isFinal,
            List<Duration> at, List<BlocksLeft> atLeft, @Nullable Duration every, @Nullable Duration cooldown,
            @Nullable Integer distance, List<String> regions, boolean shorthand) {

        public Rule {
            conditions = List.copyOf(conditions);
            actions = List.copyOf(actions);
            elseActions = List.copyOf(elseActions);
            at = List.copyOf(at);
            atLeft = List.copyOf(atLeft);
        }

        public static Rule shorthand(String action) {
            return new Rule(null, List.of(), List.of(action), List.of(), false, List.of(), List.of(), null, null, null, List.of(), true);
        }

        public Rule withMatch(@Nullable String match) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withConditions(List<String> conditions) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withActions(List<String> actions) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withElseActions(List<String> elseActions) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withFinal(boolean isFinal) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withAt(List<Duration> at) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withAtLeft(List<BlocksLeft> atLeft) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withEvery(@Nullable Duration every) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withCooldown(@Nullable Duration cooldown) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance, regions, shorthand);
        }

        public Rule withDistance(@Nullable Integer distance) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance,
                    regions, shorthand);
        }

        public Rule withRegions(List<String> regions) {
            return new Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown, distance,
                    regions, shorthand);
        }
    }
}
