package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Triggers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognizes WorldEdit patterns that are just {@code N%block,N%block,...} so they can be shown and edited as a
 * block list. Anything else (tags, masks, clipboard, ...) is left alone.
 */
public final class PercentPattern {

    // A plain block: id, optional [states], optional {nbt}. Rejects #tags, ^, *, = and other pattern syntax.
    private static final Pattern ENTRY = Pattern.compile(
            "\\s*(\\d+(?:\\.\\d+)?)%([A-Za-z0-9_:\\-]+(?:\\[[^\\]]*])?(?:\\{.*})?)\\s*", Pattern.DOTALL);

    private PercentPattern() {
    }

    public static Optional<List<BlockEntry>> toBlocks(String pattern) {
        List<BlockEntry> entries = new ArrayList<>();
        for (String token : splitTopLevel(pattern)) {
            Matcher m = ENTRY.matcher(token);
            if (!m.matches())
                return Optional.empty();
            double chance = Double.parseDouble(m.group(1));
            if (chance <= 0)
                return Optional.empty();
            entries.add(new BlockEntry(m.group(2), chance, Triggers.NONE));
        }
        return entries.isEmpty() ? Optional.empty() : Optional.of(entries);
    }

    /** Splits on commas outside of [...], {...} and quotes (block states and NBT contain commas). */
    static List<String> splitTopLevel(String input) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (quote != 0) {
                if (c == '\\')
                    i++;
                else if (c == quote)
                    quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '[' || c == '{') {
                depth++;
            } else if (c == ']' || c == '}') {
                depth--;
            } else if (c == ',' && depth == 0) {
                parts.add(input.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(input.substring(start));
        return parts;
    }
}
