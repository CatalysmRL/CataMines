package me.catalysmrl.catamines.rules;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;

/**
 * A component's arguments. Each argument can have aliases ({@code m}, {@code msg}, {@code message}); getters take
 * all accepted names. Values may contain placeholders, resolved per target when the rule runs.
 */
public final class Args {

    private final Map<String, String> raw;

    public Args(Map<String, String> raw) {
        this.raw = Map.copyOf(raw);
    }

    public @Nullable String raw(String... names) {
        for (String name : names) {
            String value = raw.get(name);
            if (value != null)
                return value;
        }
        return null;
    }

    public boolean has(String... names) {
        return raw(names) != null;
    }

    /** The value with placeholders resolved. */
    public @Nullable String text(RuleContext ctx, @Nullable RuleContext.Target target, String... names) {
        String value = raw(names);
        return value == null ? null : ctx.resolve(value, target);
    }

    /** A number, placeholders resolved; {@code fallback} if missing or not a number. */
    public double number(RuleContext ctx, @Nullable RuleContext.Target target, double fallback, String... names) {
        String value = text(ctx, target, names);
        if (value == null)
            return fallback;
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static final java.util.regex.Pattern RANGE =
            java.util.regex.Pattern.compile("(-?\\d+(?:\\.\\d+)?)(?:\\s*-\\s*(-?\\d+(?:\\.\\d+)?))?");

    /** {@code 10}, {@code 2.5}, {@code 5-20} or {@code -10} as {min, max}; null if it isn't one. */
    public static double @Nullable [] range(@Nullable String value) {
        if (value == null)
            return null;
        java.util.regex.Matcher m = RANGE.matcher(value.trim());
        if (!m.matches())
            return null;
        double min = Double.parseDouble(m.group(1));
        double max = m.group(2) == null ? min : Double.parseDouble(m.group(2));
        return max < min ? null : new double[] { min, max };
    }

    // ---- Validation, used when a mine is compiled ----

    /** @throws IllegalArgumentException if none of the names is given */
    public void require(String... names) {
        if (!has(names))
            throw new IllegalArgumentException("needs argument '" + names[0] + "'");
    }

    /** @throws IllegalArgumentException if the value is given, has no placeholders and isn't a number in range */
    public void requireNumber(double min, double max, String... names) {
        String value = raw(names);
        if (value == null || value.contains("<") || value.contains("%"))
            return;
        try {
            double d = Double.parseDouble(value.trim());
            if (d < min || d > max)
                throw new IllegalArgumentException("'" + names[0] + "' must be between " + min + " and " + max);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + names[0] + "' must be a number, got '" + value + "'");
        }
    }

    /** @throws IllegalArgumentException for arguments not in {@code allowed} (catches typos like {@code mesage=}) */
    public void allowOnly(Set<String> allowed) {
        for (String key : raw.keySet()) {
            if (!allowed.contains(key))
                throw new IllegalArgumentException("unknown argument '" + key + "' (" + String.join(", ", allowed) + ")");
        }
    }
}
