package me.catalysmrl.catamines.model.yaml;

import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Times in ticks for rules ({@code delay}, {@code every}) and holograms: {@code 20} or {@code 20t} (ticks), {@code 1.5s}, {@code 2m}, {@code 1h}. */
public final class Ticks {

    private static final Pattern TIME = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(t|ticks?|s|sec|seconds?|m|min|minutes?|h|hours?)?");

    private Ticks() {
    }

    /** @return the time in ticks (rounded), or empty if it isn't a time */
    public static OptionalLong parse(String text) {
        Matcher m = TIME.matcher(text.trim().toLowerCase(Locale.ROOT));
        if (!m.matches())
            return OptionalLong.empty();
        double amount = Double.parseDouble(m.group(1));
        String unit = m.group(2) == null ? "t" : m.group(2);
        double factor = unit.startsWith("t") ? 1 : unit.startsWith("s") ? 20 : unit.startsWith("h") ? 72000 : 1200;
        return OptionalLong.of(Math.round(amount * factor));
    }
}
