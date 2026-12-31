package me.catalysmrl.catamines.lang;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reading and updating language files. No Bukkit, so it can be unit tested. */
public final class LangFiles {

    private LangFiles() {
    }

    /**
     * The texts of a language file by dotted key ({@code command.reset.success}): a String, or a List of Strings
     * for multi-line texts.
     *
     * @throws org.yaml.snakeyaml.error.YAMLException if the YAML is invalid
     */
    public static Map<String, Object> read(String yaml) {
        Map<String, Object> texts = new LinkedHashMap<>();
        flatten("", load(yaml), texts);
        return texts;
    }

    /** Keys in {@code bundled} that {@code user} doesn't have. */
    public static List<String> missingKeys(Map<String, Object> bundled, Map<String, Object> user) {
        return bundled.keySet().stream().filter(key -> !user.containsKey(key)).toList();
    }

    /**
     * The user's file with the keys it's missing added from the bundled file, in the bundled file's order; the
     * user's texts and their own keys are kept.
     */
    public static String addMissing(String bundledYaml, String userYaml) {
        return update(bundledYaml, userYaml, Map.of()).yaml();
    }

    /**
     * What {@link #update} did.
     *
     * @param yaml       the new file
     * @param added      keys that were missing
     * @param updated    texts nobody changed, now the new default
     * @param customized texts the admin changed whose default changed too: kept as they are
     * @param removed    texts nobody changed that aren't used anymore
     */
    public record Update(String yaml, List<String> added, List<String> updated, List<String> customized,
            List<String> removed) {

        public boolean changed() {
            return !added.isEmpty() || !updated.isEmpty() || !removed.isEmpty();
        }
    }

    /**
     * Brings a server's copy of a bundled language file up to date. Missing keys are added; a text that still
     * is the default it was given ({@code previousDefaults}, the bundled texts of the last update) gets the new
     * default; a text the admin changed is kept. Without a previous default (unknown) a text is kept too. A text
     * that isn't used anymore is removed if nobody changed it.
     */
    public static Update update(String bundledYaml, String userYaml, Map<String, Object> previousDefaults) {
        Map<String, Object> bundledTexts = read(bundledYaml);
        Map<String, Object> userTexts = read(userYaml);
        List<String> added = new ArrayList<>();
        List<String> updated = new ArrayList<>();
        List<String> customized = new ArrayList<>();
        bundledTexts.forEach((key, text) -> {
            Object own = userTexts.get(key);
            Object previous = previousDefaults.get(key);
            if (own == null)
                added.add(key);
            else if (own.equals(text) || previous == null || previous.equals(text))
                return; // already the default, unknown, or the default didn't change
            else if (own.equals(previous))
                updated.add(key);
            else
                customized.add(key);
        });
        List<String> removed = userTexts.keySet().stream().filter(key -> !bundledTexts.containsKey(key)
                && userTexts.get(key).equals(previousDefaults.get(key))).toList();
        Map<Object, Object> merged = merge(load(bundledYaml), without(load(userYaml), "", Set.copyOf(removed)), "",
                Set.copyOf(updated));
        return new Update(header(bundledYaml) + dump(merged), List.copyOf(added), List.copyOf(updated),
                List.copyOf(customized), removed);
    }

    /** The comment lines at the top of a file (how to use it), which saving would lose otherwise. */
    private static String header(String yaml) {
        StringBuilder header = new StringBuilder();
        for (String line : yaml.split("\\R")) {
            if (!line.isBlank() && !line.startsWith("#"))
                break;
            header.append(line).append('\n');
        }
        return header.toString();
    }

    /** A flat map of texts by dotted key as YAML, readable with {@link #read}. */
    public static String dumpFlat(Map<String, Object> texts) {
        return dump(new LinkedHashMap<>(texts));
    }

    private static String dump(Map<?, ?> map) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setWidth(Integer.MAX_VALUE);
        options.setAllowUnicode(true);
        return new Yaml(options).dump(map);
    }

    /** The texts without the ones with these dotted keys, and without sections that get empty by that. */
    private static Map<Object, Object> without(Map<?, ?> texts, String prefix, Set<String> keys) {
        Map<Object, Object> result = new LinkedHashMap<>();
        texts.forEach((key, value) -> {
            String path = prefix.isEmpty() ? String.valueOf(key) : prefix + "." + key;
            if (value instanceof Map<?, ?> section) {
                Map<Object, Object> kept = without(section, path, keys);
                if (!kept.isEmpty() || section.isEmpty())
                    result.put(key, kept);
            } else if (!keys.contains(path)) {
                result.put(key, value);
            }
        });
        return result;
    }

    /** @param replace dotted keys whose text is taken from the bundled file even though the user has one */
    private static Map<Object, Object> merge(Map<?, ?> bundled, Map<?, ?> user, String prefix,
            Set<String> replace) {
        // Keys aren't always strings: YAML reads "1:" (time words) as a number
        Map<Object, Object> result = new LinkedHashMap<>();
        bundled.forEach((key, value) -> {
            String path = prefix.isEmpty() ? String.valueOf(key) : prefix + "." + key;
            Object own = user.get(key);
            if (value instanceof Map<?, ?> bundledSection && own instanceof Map<?, ?> userSection)
                result.put(key, merge(bundledSection, userSection, path,
                        replace));
            else
                result.put(key, own != null && !replace.contains(path) ? own : value);
        });
        user.forEach(result::putIfAbsent); // the user's own keys (custom texts)
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> load(String yaml) {
        Object root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        return root instanceof Map<?, ?> map ? (Map<String, Object>) map : new LinkedHashMap<>();
    }

    private static void flatten(String prefix, Map<?, ?> map, Map<String, Object> into) {
        map.forEach((k, value) -> {
            String key = prefix.isEmpty() ? String.valueOf(k) : prefix + "." + k;
            if (value instanceof Map<?, ?> section) {
                flatten(key, section, into);
            } else if (value instanceof List<?> list) {
                List<String> lines = new ArrayList<>();
                list.forEach(line -> lines.add(line == null ? "" : String.valueOf(line)));
                into.put(key, List.copyOf(lines));
            } else if (value != null) {
                into.put(key, String.valueOf(value));
            }
        });
    }
}
