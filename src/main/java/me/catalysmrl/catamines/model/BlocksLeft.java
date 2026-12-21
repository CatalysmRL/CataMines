package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * An amount of blocks left in a mine: a percent of its blocks ({@code 25%}) or a number of blocks ({@code 100}).
 * Used by {@code reset.remaining} and the {@code at:} of {@code on-remaining} rules. Reached when the blocks left are
 * at or below it, so {@code 0} and {@code 0%} mean "fully mined".
 *
 * @param amount  the percent (0 to below 100) or the number of blocks (a whole number, 0 or more)
 * @param percent whether {@code amount} is a percent
 */
public record BlocksLeft(double amount, boolean percent) {

    /** Percents first, then block counts, highest first: the order they're reached in (and written). */
    public static final Comparator<BlocksLeft> ORDER = Comparator.comparing((BlocksLeft b) -> !b.percent())
            .thenComparing(Comparator.comparingDouble(BlocksLeft::amount).reversed());

    public BlocksLeft {
        if (percent ? !(amount >= 0 && amount < 100) : !(amount >= 0 && amount == Math.rint(amount)))
            throw new IllegalArgumentException("not an amount of blocks left: " + amount + (percent ? "%" : ""));
    }

    public static BlocksLeft percent(double percent) {
        return new BlocksLeft(percent, true);
    }

    public static BlocksLeft blocks(long blocks) {
        return new BlocksLeft(blocks, false);
    }

    /**
     * {@code 25%} or {@code 100}; null if it's neither (or out of range). A YAML number without {@code %} is a number of
     * blocks too.
     */
    public static @Nullable BlocksLeft parse(@Nullable Object raw) {
        if (raw == null)
            return null;
        String s = String.valueOf(raw).trim();
        boolean percent = s.endsWith("%");
        if (percent)
            s = s.substring(0, s.length() - 1).trim();
        try {
            double value = Double.parseDouble(s);
            if (percent ? value >= 0 && value < 100 : value >= 0 && value == Math.rint(value))
                return new BlocksLeft(value, percent);
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    /** {@code 50%, 100, 0}: amounts in {@link #ORDER} without duplicates; null if any part isn't one or there's none. */
    public static @Nullable List<BlocksLeft> parseList(String text) {
        TreeSet<BlocksLeft> result = new TreeSet<>(ORDER);
        for (String part : text.split("[,\\s]+")) {
            if (part.isBlank())
                continue;
            BlocksLeft parsed = parse(part);
            if (parsed == null)
                return null;
            result.add(parsed);
        }
        return result.isEmpty() ? null : List.copyOf(result);
    }

    /** Whether {@code left} blocks ({@code leftPercent} percent of the mine) are at or below this amount. */
    public boolean reached(long left, double leftPercent) {
        return percent ? leftPercent <= amount : left <= amount;
    }

    /** Whether a break that took the blocks left from {@code before} to {@code after} reached this amount just now. */
    public boolean crossed(long before, double beforePercent, long after, double afterPercent) {
        return !reached(before, beforePercent) && reached(after, afterPercent);
    }

    /** {@code 25%} or {@code 100}, as written in mine files. */
    @Override
    public String toString() {
        String number = amount == Math.rint(amount) ? String.valueOf((long) amount) : String.valueOf(amount);
        return percent ? number + "%" : number;
    }

    /** {@code [50%, 100]} as text: {@code 50%, 100}. */
    public static String join(List<BlocksLeft> amounts) {
        return String.join(", ", amounts.stream().map(BlocksLeft::toString).toList());
    }
}
