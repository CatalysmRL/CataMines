package me.catalysmrl.catamines.lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Times as text, in three styles. No Bukkit, so it can be unit tested.
 * <ul>
 *   <li>{@link #clock}: {@code 7:45}, {@code 1:02:03}, {@code 5} under a minute; the same in every language.</li>
 *   <li>{@link #compact}: {@code 7m45s}, with the unit letters from {@code time.short.*}.</li>
 *   <li>{@link #words}: {@code 7 minutes 45 seconds}, with the forms from {@code time.long.<unit>.*}: a form per
 *   number ({@code 1}), per range ({@code 2-4}) or {@code other}; {@code <n>} is the number. Ranges let languages
 *   with more than two plural forms translate it.</li>
 * </ul>
 */
public final class TimeFormat {

    private static final String[] UNITS = { "day", "hour", "minute", "second" };
    private static final long[] SIZES = { 86400, 3600, 60, 1 };

    private TimeFormat() {
    }

    /** {@code m:ss}, or {@code h:mm:ss} from an hour on (hours keep counting past a day). */
    public static String clock(long seconds) {
        seconds = Math.max(0, seconds);
        long hours = seconds / 3600;
        long minutes = seconds % 3600 / 60;
        long secs = seconds % 60;
        if (hours > 0)
            return String.format("%d:%02d:%02d", hours, minutes, secs);
        return minutes > 0 ? String.format("%d:%02d", minutes, secs) : String.valueOf(secs); // "5", not "0:05"
    }

    public static String compact(Translations t, String language, long seconds) {
        seconds = Math.max(0, seconds);
        Map<String, String> letters = t.section(language, "time.short");
        if (seconds == 0)
            return "0" + letters.getOrDefault("second", "s");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < UNITS.length; i++) {
            long amount = seconds / SIZES[i];
            seconds %= SIZES[i];
            if (amount > 0)
                sb.append(amount).append(letters.getOrDefault(UNITS[i], UNITS[i].substring(0, 1)));
        }
        return sb.toString();
    }

    public static String words(Translations t, String language, long seconds) {
        seconds = Math.max(0, seconds);
        String separator = t.text(language, "time.long.separator");
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < UNITS.length; i++) {
            long amount = seconds / SIZES[i];
            seconds %= SIZES[i];
            if (amount > 0)
                parts.add(form(t.section(language, "time.long." + UNITS[i]), amount));
        }
        if (parts.isEmpty())
            parts.add(form(t.section(language, "time.long.second"), 0));
        return String.join(separator, parts);
    }

    /** The form for {@code n}: an exact number key, else the first range containing it, else {@code other}. */
    static String form(Map<String, String> forms, long n) {
        String text = forms.get(String.valueOf(n));
        if (text == null) {
            for (Map.Entry<String, String> entry : forms.entrySet()) {
                String[] range = entry.getKey().split("-");
                if (range.length == 2 && isNumber(range[0]) && isNumber(range[1])
                        && n >= Long.parseLong(range[0]) && n <= Long.parseLong(range[1])) {
                    text = entry.getValue();
                    break;
                }
            }
        }
        if (text == null)
            text = forms.getOrDefault("other", "<n>");
        return text.replace("<n>", String.valueOf(n));
    }

    private static boolean isNumber(String s) {
        return !s.isEmpty() && s.chars().allMatch(Character::isDigit);
    }
}
