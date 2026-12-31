package me.catalysmrl.catamines.gui;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The names a typed value can start with, like block ids or rule actions, to offer similar ones for a name that
 * doesn't exist. No Bukkit, so it can be unit tested.
 *
 * @param names    what's offered
 * @param known    other names that work too, like aliases
 * @param format   finds the {@code name} in what was typed; other values are left alone
 * @param rules    for actions and conditions, null if a name alone is an answer (like a block)
 */
record Suggestions(List<String> names, Collection<String> known, Pattern format,
        @Nullable RuleCatalog.Kind rules) {

    /** {@code diamond_ore}, {@code furnace[lit=true]}, {@code @key}; not {@code nexo:ruby}. */
    static final Pattern ID = Pattern.compile("(?:minecraft:)?(?<name>@?[\\w -]+)(?:[\\[{|].*)?", Pattern.DOTALL);
    /** {@code message{m=hi} @trigger}. */
    static final Pattern ACTION = Pattern.compile("(?<name>[\\w-]+)(?:[{\\s@].*)?", Pattern.DOTALL);
    /** {@code !permission{p=vip}}; not comparisons like {@code level > 5}. */
    static final Pattern CONDITION = Pattern.compile("!?\\s*(?<name>[\\w-]+)(?:\\{.*)?", Pattern.DOTALL);

    private static final int MAX = 12;

    /** What was typed with similar names instead of the unknown one; empty if it's known or nothing is similar. */
    List<String> similar(String typed) {
        Matcher matcher = format.matcher(typed);
        if (!matcher.matches())
            return List.of();
        String name = matcher.group("name").toLowerCase(Locale.ROOT);
        if (names.contains(name) || known.contains(name))
            return List.of();
        String wanted = name.strip().replace(' ', '_');
        record Match(String name, int rank) {
        }
        return names.stream().map(n -> new Match(n, rank(n, wanted))).filter(match -> match.rank() >= 0)
                .sorted(Comparator.comparingInt(Match::rank).thenComparingInt(match -> match.name().length())
                        .thenComparing(Match::name))
                .limit(MAX).map(match -> typed.substring(0, matcher.start("name")) + match.name()
                        + typed.substring(matcher.end("name"))).toList();
    }

    /** How well a name fits, 0 is best; -1 if it doesn't. */
    private static int rank(String name, String wanted) {
        if (name.equals(wanted))
            return 0;
        if (name.startsWith(wanted))
            return 1;
        if (name.contains(wanted))
            return 2;
        if (Arrays.stream(wanted.split("_")).allMatch(name::contains))
            return 3;
        int typos = typos(name, wanted, wanted.length() < 5 ? 1 : 2);
        return typos < 0 ? -1 : 3 + typos;
    }

    /** How many letters are wrong, missing or too many; -1 if more than {@code max}. */
    private static int typos(String a, String b, int max) {
        if (Math.abs(a.length() - b.length()) > max)
            return -1;
        int[] row = new int[b.length() + 1];
        for (int j = 0; j < row.length; j++)
            row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j < row.length; j++) {
                int above = row[j];
                row[j] = Math.min(Math.min(above, row[j - 1]) + 1,
                        diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diagonal = above;
            }
        }
        return row[b.length()] <= max ? row[b.length()] : -1;
    }

    /** What a line is about, null if it isn't a built-in action or condition. */
    @Nullable RuleCatalog.Entry entry(String typed) {
        if (rules == null)
            return null;
        Matcher matcher = format.matcher(typed.strip());
        if (matcher.matches())
            return RuleCatalog.find(rules, matcher.group("name"));
        return rules == RuleCatalog.Kind.CONDITION && !typed.isBlank() ? RuleCatalog.find(rules, "compare") : null;
    }

    /** {@link #similar}, but nothing for a value that was already asked about: then it's meant that way. */
    List<String> similar(String typed, @Nullable String askedAbout) {
        return typed.equals(askedAbout) ? List.of() : similar(typed);
    }
}
