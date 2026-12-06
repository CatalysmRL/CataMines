package me.catalysmrl.catamines.engine;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The comparisons behind {@code match-by}: block states written in an entry, and NBT written in an entry against the
 * NBT a block has. NBT is compared as plain values: compounds as maps, lists and typed arrays as lists, numbers,
 * strings.
 */
public final class BlockMatching {

    private BlockMatching() {
    }

    /**
     * The block states written in a block input, names and values in lower case:
     * {@code oak_log[axis=y]} → {@code {axis=y}}. NBT and {@code |extra} after the block are skipped.
     */
    public static Map<String, String> writtenStates(String input) {
        Map<String, String> states = new LinkedHashMap<>();
        String trimmed = input.trim();
        int open = -1;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '[') {
                open = i;
                break;
            }
            if (c == '{' || c == '|')
                return states;
        }
        if (open < 0)
            return states;
        int close = trimmed.indexOf(']', open);
        if (close < 0)
            return states;
        for (String part : trimmed.substring(open + 1, close).split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0)
                continue;
            states.put(part.substring(0, eq).trim().toLowerCase(Locale.ROOT),
                    part.substring(eq + 1).trim().toLowerCase(Locale.ROOT));
        }
        return states;
    }

    /** Whether every wanted state has the wanted value (case ignored); other states don't matter. */
    public static boolean statesMatch(Map<String, String> wanted, Map<String, String> actual) {
        for (Map.Entry<String, String> state : wanted.entrySet()) {
            String value = actual.get(state.getKey());
            if (value == null || !value.equalsIgnoreCase(state.getValue()))
                return false;
        }
        return true;
    }

    /**
     * Whether {@code actual} has everything of {@code wanted}: compounds need each wanted key (more keys are fine),
     * lists need each wanted element somewhere in the list, numbers are compared by value (a byte {@code 1b} equals
     * an int {@code 1}), everything else must be equal.
     */
    public static boolean nbtContains(@Nullable Object actual, @Nullable Object wanted) {
        if (wanted == null)
            return true;
        if (actual == null)
            return false;
        if (wanted instanceof Map<?, ?> w) {
            if (!(actual instanceof Map<?, ?> a))
                return false;
            for (Map.Entry<?, ?> entry : w.entrySet()) {
                if (!a.containsKey(entry.getKey()) || !nbtContains(a.get(entry.getKey()), entry.getValue()))
                    return false;
            }
            return true;
        }
        if (wanted instanceof List<?> w) {
            if (!(actual instanceof List<?> a))
                return false;
            for (Object element : w) {
                if (a.stream().noneMatch(candidate -> nbtContains(candidate, element)))
                    return false;
            }
            return true;
        }
        if (wanted instanceof Number w) {
            if (!(actual instanceof Number a))
                return false;
            if (integral(w) && integral(a))
                return w.longValue() == a.longValue();
            return Math.abs(w.doubleValue() - a.doubleValue()) <= 1e-6 * Math.max(1, Math.abs(w.doubleValue()));
        }
        return wanted.equals(actual);
    }

    private static boolean integral(Number n) {
        return n instanceof Byte || n instanceof Short || n instanceof Integer || n instanceof Long;
    }
}
