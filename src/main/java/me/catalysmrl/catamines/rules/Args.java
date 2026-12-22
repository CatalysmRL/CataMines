package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.rules.Expression;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /** Every argument as written. */
    Map<String, String> all() {
        return raw;
    }

    public boolean has(String... names) {
        return raw(names) != null;
    }

    /** The value with placeholders resolved. */
    public @Nullable String text(RuleContext ctx, @Nullable RuleContext.Target target, String... names) {
        String value = raw(names);
        return value == null ? null : ctx.resolve(value, target);
    }

    /** A text shown to players, as MiniMessage for {@code Lang.parseResolved} (see {@link RuleContext#resolveText}). */
    public @Nullable String message(RuleContext ctx, @Nullable RuleContext.Target target, String... names) {
        String value = raw(names);
        return value == null ? null : ctx.resolveText(value, target);
    }

    /**
     * A number, placeholders resolved, math like {@code <var.mine.jackpot> * 0.1} worked out; {@code fallback} if
     * missing or not a number.
     */
    public double number(RuleContext ctx, @Nullable RuleContext.Target target, double fallback, String... names) {
        String value = text(ctx, target, names);
        if (value == null)
            return fallback;
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            Double math = math(raw(names), ctx, target);
            return math == null ? fallback : math;
        }
    }

    /**
     * How many items: a random whole number of a range like {@code 1-3} (rolled on every call, 0 with {@code 0-2}),
     * else a number, placeholder or math, at least 1. 1 if it's missing. Only a range written as numbers counts:
     * {@code <var.a>-<var.b>} is math.
     */
    public int amount(RuleContext ctx, @Nullable RuleContext.Target target, RandomGenerator random, String... names) {
        double[] range = range(raw(names));
        if (range != null)
            return random.nextInt((int) range[0], (int) range[1] + 1);
        return (int) Math.max(1, number(ctx, target, 1, names));
    }

    /** {@code value} worked out as math with placeholders, or null if it isn't that. */
    public static @Nullable Double math(String value, RuleContext ctx, @Nullable RuleContext.Target target) {
        try {
            return Expression.parse(value).number(placeholder -> ctx.resolve(placeholder, target));
        } catch (Expression.ExpressionException e) {
            return null;
        }
    }

    private static final Pattern RANGE =
            Pattern.compile("(-?\\d+(?:\\.\\d+)?)(?:\\s*-\\s*(-?\\d+(?:\\.\\d+)?))?");

    /** {@code 10}, {@code 2.5}, {@code 5-20} or {@code -10} as {min, max}; null if it isn't one. */
    public static double @Nullable [] range(@Nullable String value) {
        if (value == null)
            return null;
        Matcher m = RANGE.matcher(value.trim());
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
            double d = parseNumberOrMath(value);
            if (d < min || d > max)
                throw new IllegalArgumentException("'" + names[0] + "' must be between " + min + " and " + max);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + names[0] + "' must be a number, got '" + value + "'");
        }
    }

    /**
     * For {@link #amount}.
     *
     * @throws IllegalArgumentException if the value is given and is neither a number from 1 to {@code max}, a range
     *                                  of whole numbers up to {@code max}, math nor a placeholder
     */
    public void requireAmount(int max, String... names) {
        String value = raw(names);
        double[] range = range(value);
        if (range == null || value.trim().indexOf('-', 1) < 0) {
            requireNumber(1, max, names);
            return;
        }
        if (range[0] < 0 || range[1] < 1 || range[1] > max || range[0] % 1 != 0 || range[1] % 1 != 0)
            throw new IllegalArgumentException("'" + names[0] + "' must be a range of whole numbers from 0 to " + max
                    + ", like 1-3, got '" + value + "'");
    }

    /** A plain number, or math without placeholders like {@code 60 * 5}. */
    private static double parseNumberOrMath(String value) {
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            try {
                return Expression.parse(value).number(p -> p);
            } catch (Expression.ExpressionException ex) {
                throw e;
            }
        }
    }

    /**
     * @throws IllegalArgumentException if the value is given and isn't valid math or a comparison (with
     *                                  {@code condition})
     */
    public void requireExpression(boolean condition, String... names) {
        String value = raw(names);
        if (value == null)
            return;
        Expression expression;
        try {
            expression = Expression.parse(value);
        } catch (Expression.ExpressionException e) {
            throw new IllegalArgumentException("'" + value + "': " + e.getMessage());
        }
        if (condition && !expression.isCondition())
            throw new IllegalArgumentException("'" + value + "' doesn't compare anything, like <var.player.blocks> >= 100");
    }

    /** @throws IllegalArgumentException for arguments not in {@code allowed} (catches typos like {@code mesage=}) */
    public void allowOnly(Set<String> allowed) {
        for (String key : raw.keySet()) {
            if (!allowed.contains(key))
                throw new IllegalArgumentException("unknown argument '" + key + "' (" + String.join(", ", allowed) + ")");
        }
    }
}
