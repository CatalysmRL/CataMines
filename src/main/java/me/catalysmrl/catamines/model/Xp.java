package me.catalysmrl.catamines.model;

import java.util.Locale;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The experience a mine block drops: what vanilla drops ({@link #VANILLA}), or a fixed amount or range of points
 * ({@code 0} drops none).
 */
public record Xp(int min, int max) {

    public static final Xp VANILLA = new Xp(-1, -1);
    public static final int MAX = 100000;

    private static final Pattern RANGE = Pattern.compile("(\\d{1,6})(?:\\s*-\\s*(\\d{1,6}))?");

    public boolean vanilla() {
        return min < 0;
    }

    /** A random amount in the range. Not for {@link #VANILLA}. */
    public int roll(RandomGenerator random) {
        return min == max ? min : random.nextInt(min, max + 1);
    }

    /**
     * {@code vanilla}, {@code 5} or {@code 2-6}.
     *
     * @throws IllegalArgumentException with a short reason
     */
    public static Xp parse(String value) {
        String s = value.trim().toLowerCase(Locale.ROOT);
        if (s.equals("vanilla"))
            return VANILLA;
        Matcher m = RANGE.matcher(s);
        if (!m.matches())
            throw new IllegalArgumentException("must be vanilla, a number like 5 or a range like 2-6");
        int min = Integer.parseInt(m.group(1));
        int max = m.group(2) == null ? min : Integer.parseInt(m.group(2));
        if (max < min)
            throw new IllegalArgumentException("the range " + s + " goes down");
        if (max > MAX)
            throw new IllegalArgumentException("must be at most " + MAX);
        return new Xp(min, max);
    }

    @Override
    public String toString() {
        return vanilla() ? "vanilla" : min == max ? String.valueOf(min) : min + "-" + max;
    }
}
