package me.catalysmrl.catamines.model.yaml;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Durations like {@code 90s}, {@code 10m}, {@code 1h30m}, {@code 2d}. */
public final class Durations {

    private static final Pattern FULL = Pattern.compile("(?:\\d+[smhd])+");
    private static final Pattern PART = Pattern.compile("(\\d+)([smhd])");

    private Durations() {
    }

    public static Optional<Duration> parse(String input) {
        String s = input.trim().toLowerCase(Locale.ROOT);
        if (!FULL.matcher(s).matches())
            return Optional.empty();
        Duration total = Duration.ZERO;
        Matcher m = PART.matcher(s);
        while (m.find()) {
            long amount = Long.parseLong(m.group(1));
            total = total.plus(switch (m.group(2)) {
                case "s" -> Duration.ofSeconds(amount);
                case "m" -> Duration.ofMinutes(amount);
                case "h" -> Duration.ofHours(amount);
                default -> Duration.ofDays(amount);
            });
        }
        return Optional.of(total);
    }

    /** The shortest form, e.g. 5400 seconds → {@code 1h30m}. */
    public static String format(Duration duration) {
        long seconds = duration.getSeconds();
        if (seconds == 0)
            return "0s";
        StringBuilder sb = new StringBuilder();
        long[] sizes = { 86400, 3600, 60, 1 };
        char[] units = { 'd', 'h', 'm', 's' };
        for (int i = 0; i < sizes.length; i++) {
            if (seconds >= sizes[i]) {
                sb.append(seconds / sizes[i]).append(units[i]);
                seconds %= sizes[i];
            }
        }
        return sb.toString();
    }
}
