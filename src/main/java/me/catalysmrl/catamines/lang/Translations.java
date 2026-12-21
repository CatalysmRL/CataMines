package me.catalysmrl.catamines.lang;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * All loaded texts, by language code ({@code en}, {@code de}, {@code pt_br}). A text is looked up in the requested
 * language, then the server's default language, then English: the server's file first, then the bundled one each
 * time. So a missing or broken text never shows up as a raw key. No Bukkit, so it can be unit tested.
 *
 * @param files   texts from the files in {@code plugins/CataMines/lang/}
 * @param bundled texts bundled with the plugin
 * @param defaultLanguage the server's {@code language} (not {@code auto})
 */
public record Translations(Map<String, Map<String, Object>> files, Map<String, Map<String, Object>> bundled,
        String defaultLanguage) {

    public static final String ENGLISH = "en";

    public Translations {
        files = Map.copyOf(files);
        bundled = Map.copyOf(bundled);
    }

    /** Languages that have a file. */
    public Set<String> languages() {
        return files.keySet();
    }

    /**
     * The best language for a client locale ({@code de_DE}): an exact file ({@code de_de}), else the language alone
     * ({@code de}), else null.
     */
    public @Nullable String match(Locale locale) {
        String full = locale.toString().toLowerCase(Locale.ROOT);
        if (files.containsKey(full) || bundled.containsKey(full))
            return full;
        String language = locale.getLanguage().toLowerCase(Locale.ROOT);
        return files.containsKey(language) || bundled.containsKey(language) ? language : null;
    }

    /** A single-line text; a multi-line one is joined with newlines. */
    public String text(String language, String key) {
        Object value = lookup(language, key);
        if (value instanceof List<?> lines)
            return String.join("\n", lines.stream().map(String::valueOf).toList());
        return value != null ? (String) value : "<red>Missing text: " + key;
    }

    /** A multi-line text; a single-line one becomes one line. */
    public List<String> lines(String language, String key) {
        Object value = lookup(language, key);
        if (value instanceof List<?> lines)
            return lines.stream().map(String::valueOf).toList();
        return List.of(value != null ? (String) value : "<red>Missing text: " + key);
    }

    /**
     * The texts under {@code prefix} ({@code time.long.minute} → {@code 1}, {@code other}, ...) from the first
     * language in the lookup order that has any, so forms of one language are never mixed with another's.
     */
    public Map<String, String> section(String language, String prefix) {
        String start = prefix + ".";
        for (String lang : List.of(language, defaultLanguage, ENGLISH)) {
            for (Map<String, Map<String, Object>> source : List.of(files, bundled)) {
                Map<String, Object> file = source.get(lang);
                if (file == null)
                    continue;
                Map<String, String> section = new LinkedHashMap<>();
                file.forEach((key, value) -> {
                    if (key.startsWith(start) && value instanceof String text)
                        section.put(key.substring(start.length()), text);
                });
                if (!section.isEmpty())
                    return section;
            }
        }
        return Map.of();
    }

    public boolean has(String key) {
        return lookup(ENGLISH, key) != null;
    }

    private @Nullable Object lookup(String language, String key) {
        for (String lang : List.of(language, defaultLanguage, ENGLISH)) {
            Object value = get(files, lang, key);
            if (value == null)
                value = get(bundled, lang, key);
            if (value != null)
                return value;
        }
        return null;
    }

    private static @Nullable Object get(Map<String, Map<String, Object>> texts, String language, String key) {
        Map<String, Object> file = texts.get(language);
        return file == null ? null : file.get(key);
    }
}
