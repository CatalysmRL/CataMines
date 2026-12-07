package me.catalysmrl.catamines.lang;

/**
 * Values put into text that is then read as MiniMessage (rule messages with {@code <trigger.name>},
 * {@code %placeholders%}, ...). A value can be written by a player (an item renamed in an anvil, a nickname, a chat
 * message another plugin keeps), so its tags must stay plain text: otherwise a player could add click events that
 * run commands as whoever clicks them.
 */
public final class SafeText {

    private SafeText() {
    }

    /**
     * A value as plain text: every {@code <} is escaped, also of tags only CataMines knows ({@code <prefix>},
     * {@code <lang:...>}); its {@code &} codes stay as they are.
     */
    public static String plain(String value) {
        if (value.indexOf('<') < 0 && value.indexOf('\\') < 0)
            return value;
        return value.replace("\\", "\\\\").replace("<", "\\<");
    }

    /**
     * A PlaceholderAPI value put into a command or an item string: without quotes, brackets, backslashes and line
     * breaks, so it stays one plain argument. Otherwise a value a player wrote could add JSON to a {@code tellraw},
     * components to an item (a book with click events) or close a quoted text early.
     */
    public static String inArgument(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ("\"'`\\{}[]\n\r".indexOf(c) < 0)
                sb.append(c);
        }
        return sb.toString();
    }

    /**
     * A PlaceholderAPI value: its tags are escaped, but its color codes ({@code &c}, {@code §c}, like in rank
     * prefixes) still color it.
     */
    public static String colored(String value) {
        return LegacyColors.toMiniMessage(plain(value));
    }
}
