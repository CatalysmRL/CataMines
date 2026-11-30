package me.catalysmrl.catamines.lang;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns legacy {@code &} color codes into MiniMessage tags, so texts can mix both ({@code "&aHello <bold>world"}).
 * Like in legacy formatting, a color code also ends bold, italic and so on.
 */
public final class LegacyColors {

    private static final Pattern CODE = Pattern.compile("[&§](#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])");

    private static final Map<Character, String> TAGS = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"),
            Map.entry('3', "dark_aqua"), Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"), Map.entry('7', "gray"), Map.entry('8', "dark_gray"), Map.entry('9', "blue"),
            Map.entry('a', "green"), Map.entry('b', "aqua"), Map.entry('c', "red"), Map.entry('d', "light_purple"),
            Map.entry('e', "yellow"), Map.entry('f', "white"), Map.entry('k', "obfuscated"), Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"), Map.entry('n', "underlined"), Map.entry('o', "italic"),
            Map.entry('r', "reset"));

    private LegacyColors() {
    }

    public static String toMiniMessage(String text) {
        if (text.indexOf('&') < 0 && text.indexOf('§') < 0)
            return text;
        Matcher matcher = CODE.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String code = matcher.group(1);
            String replacement;
            if (code.startsWith("#")) {
                replacement = "<reset><" + code.toLowerCase() + ">";
            } else {
                char c = Character.toLowerCase(code.charAt(0));
                String tag = TAGS.get(c);
                // Colors reset formatting in legacy text; formats (bold, ...) add to it
                replacement = c == 'r' || (c >= 'k' && c <= 'o') ? "<" + tag + ">" : "<reset><" + tag + ">";
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
