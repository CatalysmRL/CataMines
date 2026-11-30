package me.catalysmrl.catamines.lang;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        Map<String, Object> merged = merge(load(bundledYaml), load(userYaml));
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setWidth(Integer.MAX_VALUE);
        options.setAllowUnicode(true);
        return new Yaml(options).dump(merged);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> merge(Map<String, Object> bundled, Map<String, Object> user) {
        Map<String, Object> result = new LinkedHashMap<>();
        bundled.forEach((key, value) -> {
            Object own = user.get(key);
            if (value instanceof Map<?, ?> bundledSection && own instanceof Map<?, ?> userSection)
                result.put(key, merge((Map<String, Object>) bundledSection, (Map<String, Object>) userSection));
            else
                result.put(key, own != null ? own : value);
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
