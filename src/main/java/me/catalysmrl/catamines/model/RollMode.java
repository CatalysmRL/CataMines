package me.catalysmrl.catamines.model;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How entries of a group are picked: {@code weighted}, {@code weighted{count=N}}, {@code weighted{count=N-M}},
 * {@code each}, {@code all}, {@code cycle}.
 *
 * @param count    for {@code weighted}: how many entries are picked, or the fewest for a range
 * @param maxCount for {@code weighted}: the most entries picked (equal to {@code count} for a fixed number)
 */
public record RollMode(Kind kind, int count, int maxCount) {

    public enum Kind {
        /** {@code count} (to {@code maxCount}) different entries, picked by weight. */
        WEIGHTED,
        /** Every entry rolls its own chance. */
        EACH,
        /** Every entry, in order. */
        ALL,
        /** The next entry each time, round-robin. */
        CYCLE
    }

    public static final RollMode WEIGHTED = new RollMode(Kind.WEIGHTED, 1);
    public static final RollMode EACH = new RollMode(Kind.EACH, 1);
    public static final RollMode ALL = new RollMode(Kind.ALL, 1);
    public static final RollMode CYCLE = new RollMode(Kind.CYCLE, 1);

    /** The most a count can be. */
    public static final int MAX_COUNT = 1000;

    private static final Pattern SYNTAX = Pattern
            .compile("(weighted|each|all|cycle)(?:\\{count=(\\d{1,4})(?:\\s*-\\s*(\\d{1,4}))?})?");

    public RollMode {
        if (maxCount < count)
            throw new IllegalArgumentException("the most must be at least the fewest");
        if (count < (maxCount > count ? 0 : 1) || maxCount > MAX_COUNT)
            throw new IllegalArgumentException("count must be from 1 to " + MAX_COUNT + " (a range may start at 0)");
        if (maxCount != 1 && kind != Kind.WEIGHTED)
            throw new IllegalArgumentException("count is only supported for weighted");
    }

    /** A fixed count. */
    public RollMode(Kind kind, int count) {
        this(kind, count, count);
    }

    public boolean isRange() {
        return maxCount != count;
    }

    public static Optional<RollMode> parse(String input) {
        Matcher m = SYNTAX.matcher(input.trim().toLowerCase(Locale.ROOT));
        if (!m.matches())
            return Optional.empty();
        Kind kind = Kind.valueOf(m.group(1).toUpperCase(Locale.ROOT));
        int count = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
        int max = m.group(3) == null ? count : Integer.parseInt(m.group(3));
        try {
            return Optional.of(new RollMode(kind, count, max));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public String toString() {
        String name = kind.name().toLowerCase(Locale.ROOT);
        if (isRange())
            return name + "{count=" + count + "-" + maxCount + "}";
        return count == 1 ? name : name + "{count=" + count + "}";
    }
}
