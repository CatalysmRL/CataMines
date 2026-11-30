package me.catalysmrl.catamines.model;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;

/**
 * How entries of a group are picked: {@code weighted}, {@code weighted{count=N}}, {@code each}, {@code all},
 * {@code cycle}.
 */
public record RollMode(Kind kind, int count) {

    public enum Kind {
        /** Exactly {@code count} different entries, picked by weight. */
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

    private static final java.util.regex.Pattern SYNTAX =
            java.util.regex.Pattern.compile("(weighted|each|all|cycle)(?:\\{count=(\\d+)})?");

    public RollMode {
        if (count < 1)
            throw new IllegalArgumentException("count must be at least 1");
        if (count != 1 && kind != Kind.WEIGHTED)
            throw new IllegalArgumentException("count is only supported for weighted");
    }

    public static Optional<RollMode> parse(String input) {
        Matcher m = SYNTAX.matcher(input.trim().toLowerCase(Locale.ROOT));
        if (!m.matches())
            return Optional.empty();
        Kind kind = Kind.valueOf(m.group(1).toUpperCase(Locale.ROOT));
        int count = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
        if (count < 1 || (count != 1 && kind != Kind.WEIGHTED))
            return Optional.empty();
        return Optional.of(new RollMode(kind, count));
    }

    @Override
    public String toString() {
        String name = kind.name().toLowerCase(Locale.ROOT);
        return count == 1 ? name : name + "{count=" + count + "}";
    }
}
