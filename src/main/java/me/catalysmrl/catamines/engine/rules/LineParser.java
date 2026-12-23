package me.catalysmrl.catamines.engine.rules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses rule lines.
 * <pre>
 * line      := component ( targeter | condition )*        separated by spaces
 * targeter  := '@' component                               at most one
 * condition := '?' '~'? '!'? component                     '~' checks the trigger instead of each target
 * component := name ( '{' key '=' value ( sep key '=' value )* '}' )?
 * sep       := ',' | ';'                                   either, like MythicMobs
 * value     := "quoted" | 'quoted' | bare                  bare ends at ',', ';' or '}' (nested {} and [] allowed)
 * </pre>
 * Names and keys are case-insensitive. Values keep their case; quotes support {@code \"} and {@code \\} escapes.
 */
public final class LineParser {

    /** The condition a bare comparison line becomes. */
    public static final String COMPARE = "compare";
    /** The action of {@code delay 20} / {@code wait 2s} lines, with the time as {@code t}. */
    public static final String DELAY = "delay";
    private static final Pattern DELAY_SHORT =
            Pattern.compile("\\s*(?i:delay|wait)\\s+([^{\\s].*)", Pattern.DOTALL);

    /** A syntax error with the position (0-based) in the line where it was found. */
    public static class ParseException extends Exception {
        private final int position;

        public ParseException(String message, int position) {
            super(message);
            this.position = position;
        }

        public int position() {
            return position;
        }

        @Override
        public String getMessage() {
            return super.getMessage() + " (at character " + (position + 1) + ")";
        }

        /** The same error in a longer line, where this part starts at {@code offset}. */
        ParseException shifted(int offset) {
            return new ParseException(super.getMessage(), position + offset);
        }
    }

    /**
     * A rule-level condition line with logic: conditions joined with {@code ||} (or) and {@code &&} (and),
     * {@code !} (not) and parentheses. {@code &&} binds tighter than {@code ||}. Each part is a condition or a
     * comparison, like in {@link #parseCondition}.
     */
    public static ConditionTree parseConditionTree(String line) throws ParseException {
        return tree(line, 0);
    }

    private static ConditionTree tree(String text, int offset) throws ParseException {
        for (String op : new String[] { "||", "&&" }) {
            List<Integer> cuts = topLevel(text, op);
            if (cuts.isEmpty())
                continue;
            List<ConditionTree> parts = new ArrayList<>();
            int start = 0;
            for (int cut : cuts) {
                parts.add(tree(text.substring(start, cut), offset + start));
                start = cut + op.length();
            }
            parts.add(tree(text.substring(start), offset + start));
            return op.equals("||") ? new ConditionTree.Any(parts) : new ConditionTree.All(parts);
        }
        int lead = 0;
        while (lead < text.length() && Character.isWhitespace(text.charAt(lead)))
            lead++;
        String t = text.strip();
        if (t.isEmpty())
            throw new ParseException("expected a condition", offset + lead);
        if (t.startsWith("!")) {
            int bang = 1;
            while (bang < t.length() && Character.isWhitespace(t.charAt(bang)))
                bang++;
            String rest = t.substring(bang);
            if (wrapped(rest))
                return new ConditionTree.Not(tree(rest, offset + lead + bang));
        }
        if (wrapped(t))
            return tree(t.substring(1, t.length() - 1), offset + lead + 1);
        try {
            return new ConditionTree.Leaf(parseCondition(t));
        } catch (ParseException e) {
            throw e.shifted(offset + lead);
        }
    }

    /** Positions of {@code op} outside quotes, braces and parentheses. */
    private static List<Integer> topLevel(String text, String op) {
        List<Integer> cuts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\')
                    i++;
                else if (c == quote)
                    quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '(' || c == '{' || c == '[') {
                depth++;
            } else if (c == ')' || c == '}' || c == ']') {
                depth--;
            } else if (depth == 0 && text.startsWith(op, i)) {
                cuts.add(i);
                i += op.length() - 1;
            }
        }
        return cuts;
    }

    /** Whether the whole text is one {@code ( ... )}. */
    private static boolean wrapped(String t) {
        if (!t.startsWith("(") || !t.endsWith(")"))
            return false;
        int depth = 0;
        char quote = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (quote != 0) {
                if (c == '\\')
                    i++;
                else if (c == quote)
                    quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '(' || c == '{' || c == '[') {
                depth++;
            } else if (c == ')' || c == '}' || c == ']') {
                depth--;
                if (depth == 0 && i < t.length() - 1)
                    return false; // closed before the end: (a) || (b) or (<a> + 1) > 2
            }
        }
        return depth == 0;
    }

    private final String input;
    private int pos;

    private LineParser(String input) {
        this.input = input;
    }

    /** An action line: {@code action{...} @targeter{...} ?condition{...}}. */
    public static ActionLine parseAction(String line) throws ParseException {
        Matcher delay = DELAY_SHORT.matcher(line);
        if (delay.matches()) // delay 20, wait 2s
            return new ActionLine(new ActionLine.Component(DELAY, Map.of("t", delay.group(1).trim())), null, List.of());
        LineParser p = new LineParser(line);
        p.skipSpaces();
        ActionLine.Component action = p.component("action");
        ActionLine.Component targeter = null;
        List<ActionLine.InlineCondition> conditions = new ArrayList<>();

        while (true) {
            boolean hadSpace = p.skipSpaces();
            if (p.atEnd())
                break;
            if (!hadSpace)
                throw new ParseException("expected a space before '" + p.peek() + "'", p.pos);
            char c = p.peek();
            if (c == '@') {
                if (targeter != null)
                    throw new ParseException("only one @targeter is allowed", p.pos);
                p.pos++;
                targeter = p.component("targeter");
            } else if (c == '?') {
                p.pos++;
                boolean ofTrigger = p.consume('~');
                boolean negated = p.consume('!');
                conditions.add(new ActionLine.InlineCondition(p.component("condition"), negated, ofTrigger));
            } else {
                throw new ParseException("expected @targeter or ?condition, found '" + c + "'", p.pos);
            }
        }
        return new ActionLine(action, targeter, conditions);
    }

    /**
     * A rule-level condition: {@code condition{...}}, optionally negated with a leading {@code !}. A line that
     * doesn't start with a name (like {@code <var.player.blocks> >= 100}) is a comparison: {@code compare{v=...}}.
     */
    public static ActionLine.InlineCondition parseCondition(String line) throws ParseException {
        LineParser p = new LineParser(line);
        p.skipSpaces();
        int first = p.pos < line.length() && line.charAt(p.pos) == '!' ? p.pos + 1 : p.pos;
        if (first < line.length() && !Character.isLetter(line.charAt(first)))
            return new ActionLine.InlineCondition(new ActionLine.Component(COMPARE, Map.of("v", line.trim())), false);
        boolean negated = p.consume('!');
        ActionLine.InlineCondition condition = new ActionLine.InlineCondition(p.component("condition"), negated);
        p.skipSpaces();
        if (!p.atEnd())
            throw new ParseException("unexpected '" + p.peek() + "' after the condition", p.pos);
        return condition;
    }

    private ActionLine.Component component(String what) throws ParseException {
        int start = pos;
        while (!atEnd() && isNameChar(peek()))
            pos++;
        if (pos == start)
            throw new ParseException("expected " + what + " name", pos);
        String name = input.substring(start, pos).toLowerCase(Locale.ROOT);
        if (!Character.isLetter(name.charAt(0)))
            throw new ParseException(what + " name must start with a letter", start);

        Map<String, String> args = new LinkedHashMap<>();
        if (consume('{')) {
            skipSpaces();
            if (!consume('}')) {
                do {
                    skipSpaces();
                    int keyStart = pos;
                    while (!atEnd() && isNameChar(peek()))
                        pos++;
                    if (pos == keyStart)
                        throw new ParseException("expected argument name", pos);
                    String key = input.substring(keyStart, pos).toLowerCase(Locale.ROOT);
                    skipSpaces();
                    if (!consume('='))
                        throw new ParseException("expected '=' after '" + key + "'", pos);
                    skipSpaces();
                    String value = value();
                    if (args.put(key, value) != null)
                        throw new ParseException("argument '" + key + "' given twice", keyStart);
                    skipSpaces();
                } while (consume(',') || consume(';'));
                if (!consume('}'))
                    throw new ParseException(atEnd() ? "missing '}'" : "expected ',', ';' or '}'", pos);
            }
        }
        return new ActionLine.Component(name, args);
    }

    private String value() throws ParseException {
        if (!atEnd() && (peek() == '"' || peek() == '\'')) {
            char quote = input.charAt(pos++);
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (atEnd())
                    throw new ParseException("missing closing " + quote, pos);
                char c = input.charAt(pos++);
                if (c == '\\' && !atEnd()) {
                    sb.append(input.charAt(pos++));
                } else if (c == quote) {
                    return sb.toString();
                } else {
                    sb.append(c);
                }
            }
        }
        int start = pos;
        int depth = 0;
        while (!atEnd()) {
            char c = peek();
            if (c == '{' || c == '[') {
                depth++; // item syntax: diamond_sword[enchantments={sharpness:5},unbreakable={}]
            } else if (c == '}' || c == ']') {
                if (depth == 0 && c == '}')
                    break;
                depth = Math.max(0, depth - 1);
            } else if ((c == ',' || c == ';') && depth == 0) {
                break;
            }
            pos++;
        }
        return input.substring(start, pos).trim();
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.';
    }

    private boolean skipSpaces() {
        int start = pos;
        while (!atEnd() && Character.isWhitespace(peek()))
            pos++;
        return pos > start;
    }

    private boolean consume(char c) {
        if (!atEnd() && peek() == c) {
            pos++;
            return true;
        }
        return false;
    }

    private boolean atEnd() {
        return pos >= input.length();
    }

    private char peek() {
        return input.charAt(pos);
    }
}
