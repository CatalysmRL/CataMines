package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import me.catalysmrl.catamines.model.yaml.Durations;

import java.time.Duration;
import java.util.Locale;

/**
 * {@code regenerate:} what happens to a mined block until the next reset: it stays gone ({@link #NONE}), a new block
 * comes right away ({@link #INSTANT}) or after a time.
 *
 * @param after how long after the break the new block comes; null = never (until the next reset)
 */
public record Regenerate(@Nullable Duration after) {

    public static final Regenerate NONE = new Regenerate(null);
    public static final Regenerate INSTANT = new Regenerate(Duration.ZERO);

    /** {@code regenerate-placeholder} for "no placeholder". */
    public static final String NO_PLACEHOLDER = "none";

    /** The placeholder block of a {@code regenerate-placeholder} value, or null for none. */
    public static @Nullable String placeholder(@Nullable String value) {
        return value == null || value.isBlank() || value.trim().equalsIgnoreCase(NO_PLACEHOLDER) ? null : value.trim();
    }

    public Regenerate {
        if (after != null && after.isNegative())
            throw new IllegalArgumentException("negative time");
    }

    /** Which block comes back. */
    public enum Block {
        /** A new pick from the step's blocks, by their weights (a pattern block, or the schematic's own block). */
        ROLL,
        /** The block that was broken. */
        SAME
    }

    public boolean on() {
        return after != null;
    }

    /** The time in ticks (0 for instant). Only when {@link #on()}. */
    public long ticks() {
        return after == null ? 0 : after.toMillis() / 50;
    }

    /** {@code none}, {@code instant} or a time like {@code 5s}; null if it's none of them. */
    public static @Nullable Regenerate parse(String text) {
        String value = text.trim().toLowerCase(Locale.ROOT);
        if (value.equals("none") || value.equals("false"))
            return NONE;
        if (value.equals("instant") || value.equals("0") || value.equals("0s"))
            return INSTANT;
        return Durations.parse(value).map(Regenerate::new).orElse(null);
    }

    /** As written in mine files: {@code none}, {@code instant} or a time. */
    public String text() {
        if (after == null)
            return "none";
        if (after.isZero())
            return "instant";
        return Durations.format(after);
    }
}
