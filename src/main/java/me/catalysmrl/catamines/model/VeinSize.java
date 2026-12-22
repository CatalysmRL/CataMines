package me.catalysmrl.catamines.model;

import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** {@code vein:} of a block: how many blocks one patch of it has. */
public record VeinSize(int min, int max) {

    public static final int MAX = 10000;

    private static final Pattern RANGE = Pattern.compile("(\\d{1,6})(?:\\s*-\\s*(\\d{1,6}))?");

    public int roll(RandomGenerator random) {
        return min == max ? min : random.nextInt(min, max + 1);
    }

    /**
     * {@code 8} or {@code 6-14}.
     *
     * @throws IllegalArgumentException with a short reason
     */
    public static VeinSize parse(String value) {
        Matcher m = RANGE.matcher(value.trim());
        if (!m.matches())
            throw new IllegalArgumentException("must be a number like 8 or a range like 6-14");
        int min = Integer.parseInt(m.group(1));
        int max = m.group(2) == null ? min : Integer.parseInt(m.group(2));
        if (max < min)
            throw new IllegalArgumentException("the range " + value.trim() + " goes down");
        if (min < 1 || max > MAX)
            throw new IllegalArgumentException("must be between 1 and " + MAX);
        return new VeinSize(min, max);
    }

    @Override
    public String toString() {
        return min == max ? String.valueOf(min) : min + "-" + max;
    }
}
