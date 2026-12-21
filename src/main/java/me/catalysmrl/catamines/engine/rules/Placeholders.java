package me.catalysmrl.catamines.engine.rules;

import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Replaces {@code <name.path>} placeholders. Unknown placeholders stay as written. */
public final class Placeholders {

    private static final Pattern PLACEHOLDER = Pattern.compile("<([A-Za-z][A-Za-z0-9_.-]*)>");

    private Placeholders() {
    }

    /** @param resolver placeholder name (lowercase) → value, or null if unknown */
    public static String apply(String text, Function<String, String> resolver) {
        if (text.indexOf('<') < 0)
            return text;
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String value = resolver.apply(m.group(1).toLowerCase(Locale.ROOT));
            m.appendReplacement(sb, Matcher.quoteReplacement(value == null ? m.group() : value));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
