package me.catalysmrl.catamines.engine.rules;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Small math and comparison expressions for rules: {@code <var.player.blocks> % 100 == 0},
 * {@code <var.mine.jackpot> * 0.1}, {@code <block.type> == diamond_ore || <var.player.level> >= 5}.
 * <p>
 * Operators, loosest first: {@code ||}, {@code &&}, comparisons ({@code == = != < <= > >=}), {@code + -},
 * {@code * / %}, unary {@code - !}, parentheses. Values are numbers, text or true/false. Placeholders
 * ({@code <...>}, PlaceholderAPI {@code %...%}) are read when the expression is evaluated; a value that looks like a
 * number counts as one. Bare words ({@code diamond_ore}) and quoted strings are text. Text compares with
 * {@code ==}/{@code !=} only, ignoring case.
 * <p>
 * Parsed once per distinct source text and cached.
 */
public final class Expression {

    /** A syntax or evaluation problem, with a short message. */
    public static final class ExpressionException extends RuntimeException {
        public ExpressionException(String message) {
            super(message);
        }
    }

    private static final Map<String, Expression> CACHE = new ConcurrentHashMap<>();

    private final String source;
    private final Node root;

    private Expression(String source, Node root) {
        this.source = source;
        this.root = root;
    }

    /** @throws ExpressionException if it isn't a valid expression */
    public static Expression parse(String source) {
        Expression cached = CACHE.get(source);
        if (cached != null)
            return cached;
        Parser parser = new Parser(source);
        Node root = parser.parseOr();
        if (parser.pos < parser.tokens.size())
            throw new ExpressionException("unexpected '" + parser.tokens.get(parser.pos).text + "'");
        Expression expression = new Expression(source, root);
        CACHE.put(source, expression);
        return expression;
    }

    public String source() {
        return source;
    }

    /** Whether it gives true/false (a comparison, {@code &&}, {@code ||}, {@code !} or true/false). */
    public boolean isCondition() {
        return root instanceof Binary b ? b.op.condition : root instanceof Not
                || root instanceof Literal l && l.value instanceof Boolean;
    }

    /** Whether it has placeholders (if not, its value is known up front). */
    public boolean hasPlaceholders() {
        return root.hasPlaceholders();
    }

    /**
     * @param placeholders gets a placeholder as written ({@code <var.x>} or {@code %papi%}) and returns its value
     * @return a {@link Double}, {@link Boolean} or {@link String}
     * @throws ExpressionException for math on text or similar
     */
    public Object evaluate(Function<String, String> placeholders) {
        return root.eval(placeholders);
    }

    /** {@link #evaluate} as true/false. */
    public boolean test(Function<String, String> placeholders) {
        Object value = evaluate(placeholders);
        if (value instanceof Boolean b)
            return b;
        throw new ExpressionException("'" + source + "' doesn't compare anything");
    }

    /** {@link #evaluate} as a number. */
    public double number(Function<String, String> placeholders) {
        Object value = evaluate(placeholders);
        if (value instanceof Double d)
            return d;
        throw new ExpressionException("'" + value + "' isn't a number");
    }

    /** A number as text: {@code 5} instead of {@code 5.0}, no exponent. */
    public static String format(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15)
            return Long.toString((long) value);
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    /** {@code value} as a number, true/false, or text. */
    public static Object value(String text) {
        String trimmed = text.trim();
        if (trimmed.equalsIgnoreCase("true"))
            return true;
        if (trimmed.equalsIgnoreCase("false"))
            return false;
        if (!trimmed.isEmpty() && (Character.isDigit(trimmed.charAt(0)) || trimmed.charAt(0) == '-'
                || trimmed.charAt(0) == '.')) {
            try {
                double d = Double.parseDouble(trimmed);
                if (Double.isFinite(d))
                    return d;
            } catch (NumberFormatException ignored) {
            }
        }
        return text;
    }

    /** A value as text, numbers without {@code .0}. */
    public static String text(Object value) {
        return value instanceof Double d ? format(d) : String.valueOf(value);
    }

    // ---- Tree ----

    private interface Node {
        Object eval(Function<String, String> placeholders);

        boolean hasPlaceholders();
    }

    private record Literal(Object value) implements Node {
        public Object eval(Function<String, String> placeholders) {
            return value;
        }

        public boolean hasPlaceholders() {
            return false;
        }
    }

    private record Placeholder(String written) implements Node {
        public Object eval(Function<String, String> placeholders) {
            String value = placeholders.apply(written);
            return value(value == null ? written : value);
        }

        public boolean hasPlaceholders() {
            return true;
        }
    }

    private record Negate(Node inner) implements Node {
        public Object eval(Function<String, String> placeholders) {
            return -number(inner.eval(placeholders));
        }

        public boolean hasPlaceholders() {
            return inner.hasPlaceholders();
        }
    }

    private record Not(Node inner) implements Node {
        public Object eval(Function<String, String> placeholders) {
            return !bool(inner.eval(placeholders));
        }

        public boolean hasPlaceholders() {
            return inner.hasPlaceholders();
        }
    }

    private enum Op {
        OR("||", true), AND("&&", true),
        EQ("==", true), NE("!=", true), LT("<", true), LE("<=", true), GT(">", true), GE(">=", true),
        ADD("+", false), SUB("-", false), MUL("*", false), DIV("/", false), MOD("%", false);

        final String symbol;
        final boolean condition;

        Op(String symbol, boolean condition) {
            this.symbol = symbol;
            this.condition = condition;
        }
    }

    private record Binary(Op op, Node left, Node right) implements Node {
        public Object eval(Function<String, String> placeholders) {
            switch (op) {
                case OR:
                    return bool(left.eval(placeholders)) || bool(right.eval(placeholders));
                case AND:
                    return bool(left.eval(placeholders)) && bool(right.eval(placeholders));
                default:
            }
            Object a = left.eval(placeholders);
            Object b = right.eval(placeholders);
            return switch (op) {
                case EQ -> same(a, b);
                case NE -> !same(a, b);
                case LT -> number(a) < number(b);
                case LE -> number(a) <= number(b);
                case GT -> number(a) > number(b);
                case GE -> number(a) >= number(b);
                case ADD -> number(a) + number(b);
                case SUB -> number(a) - number(b);
                case MUL -> number(a) * number(b);
                case DIV -> {
                    double divisor = number(b);
                    if (divisor == 0)
                        throw new ExpressionException("division by zero");
                    yield number(a) / divisor;
                }
                case MOD -> {
                    double divisor = number(b);
                    if (divisor == 0)
                        throw new ExpressionException("division by zero");
                    yield number(a) % divisor;
                }
                default -> throw new IllegalStateException();
            };
        }

        public boolean hasPlaceholders() {
            return left.hasPlaceholders() || right.hasPlaceholders();
        }
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Double x && b instanceof Double y)
            return x.doubleValue() == y.doubleValue();
        return text(a).equalsIgnoreCase(text(b));
    }

    private static double number(Object value) {
        if (value instanceof Double d)
            return d;
        throw new ExpressionException("'" + value + "' isn't a number");
    }

    private static boolean bool(Object value) {
        if (value instanceof Boolean b)
            return b;
        throw new ExpressionException("'" + text(value) + "' isn't true or false");
    }

    // ---- Parsing ----

    private record Token(Kind kind, String text) {
    }

    private enum Kind { NUMBER, TEXT, PLACEHOLDER, OPERATOR, OPEN, CLOSE }

    private static final class Parser {
        final List<Token> tokens;
        int pos;

        Parser(String source) {
            tokens = tokenize(source);
            if (tokens.isEmpty())
                throw new ExpressionException("is empty");
        }

        Node parseOr() {
            Node left = parseAnd();
            while (accept("||"))
                left = new Binary(Op.OR, left, parseAnd());
            return left;
        }

        Node parseAnd() {
            Node left = parseComparison();
            while (accept("&&"))
                left = new Binary(Op.AND, left, parseComparison());
            return left;
        }

        Node parseComparison() {
            Node left = parseSum();
            for (Op op : new Op[] { Op.EQ, Op.NE, Op.LE, Op.GE, Op.LT, Op.GT }) {
                if (accept(op.symbol) || op == Op.EQ && accept("="))
                    return new Binary(op, left, parseSum());
            }
            return left;
        }

        Node parseSum() {
            Node left = parseProduct();
            while (true) {
                if (accept("+"))
                    left = new Binary(Op.ADD, left, parseProduct());
                else if (accept("-"))
                    left = new Binary(Op.SUB, left, parseProduct());
                else
                    return left;
            }
        }

        Node parseProduct() {
            Node left = parseUnary();
            while (true) {
                if (accept("*"))
                    left = new Binary(Op.MUL, left, parseUnary());
                else if (accept("/"))
                    left = new Binary(Op.DIV, left, parseUnary());
                else if (accept("%"))
                    left = new Binary(Op.MOD, left, parseUnary());
                else
                    return left;
            }
        }

        Node parseUnary() {
            if (accept("-"))
                return new Negate(parseUnary());
            if (accept("!"))
                return new Not(parseUnary());
            return parsePrimary();
        }

        Node parsePrimary() {
            if (pos >= tokens.size())
                throw new ExpressionException("ends too early");
            Token token = tokens.get(pos++);
            return switch (token.kind) {
                case NUMBER -> new Literal(Double.parseDouble(token.text));
                case PLACEHOLDER -> new Placeholder(token.text);
                case TEXT -> new Literal(token.text.equalsIgnoreCase("true") ? (Object) true
                        : token.text.equalsIgnoreCase("false") ? (Object) false : token.text);
                case OPEN -> {
                    Node inner = parseOr();
                    if (pos >= tokens.size() || tokens.get(pos).kind != Kind.CLOSE)
                        throw new ExpressionException("missing ')'");
                    pos++;
                    yield inner;
                }
                default -> throw new ExpressionException("unexpected '" + token.text + "'");
            };
        }

        boolean accept(String operator) {
            if (pos < tokens.size() && tokens.get(pos).kind == Kind.OPERATOR && tokens.get(pos).text.equals(operator)) {
                pos++;
                return true;
            }
            return false;
        }
    }

    private static final Set<String> TWO_CHAR = Set.of("||", "&&", "==", "!=", "<=", ">=");

    private static List<Token> tokenize(String source) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '<' && i + 1 < n && Character.isLetter(source.charAt(i + 1))
                    && placeholderEnd(source, i, '>') > 0) {
                int end = placeholderEnd(source, i, '>');
                tokens.add(new Token(Kind.PLACEHOLDER, source.substring(i, end + 1)));
                i = end + 1;
            } else if (c == '%' && placeholderEnd(source, i, '%') > 0) {
                int end = placeholderEnd(source, i, '%');
                tokens.add(new Token(Kind.PLACEHOLDER, source.substring(i, end + 1)));
                i = end + 1;
            } else if (Character.isDigit(c) || c == '.' && i + 1 < n && Character.isDigit(source.charAt(i + 1))) {
                int start = i;
                while (i < n && (Character.isDigit(source.charAt(i)) || source.charAt(i) == '.'))
                    i++;
                String number = source.substring(start, i);
                try {
                    Double.parseDouble(number);
                } catch (NumberFormatException e) {
                    throw new ExpressionException("'" + number + "' isn't a number");
                }
                tokens.add(new Token(Kind.NUMBER, number));
            } else if (c == '"' || c == '\'') {
                int end = source.indexOf(c, i + 1);
                if (end < 0)
                    throw new ExpressionException("unclosed quote");
                tokens.add(new Token(Kind.TEXT, source.substring(i + 1, end)));
                i = end + 1;
            } else if (Character.isLetter(c) || c == '_' || c == '#') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(source.charAt(i)) || "_:.#/".indexOf(source.charAt(i)) >= 0))
                    i++;
                tokens.add(new Token(Kind.TEXT, source.substring(start, i)));
            } else if (c == '(') {
                tokens.add(new Token(Kind.OPEN, "("));
                i++;
            } else if (c == ')') {
                tokens.add(new Token(Kind.CLOSE, ")"));
                i++;
            } else if (i + 1 < n && TWO_CHAR.contains(source.substring(i, i + 2))) {
                tokens.add(new Token(Kind.OPERATOR, source.substring(i, i + 2)));
                i += 2;
            } else if ("+-*/%<>=!".indexOf(c) >= 0) {
                tokens.add(new Token(Kind.OPERATOR, String.valueOf(c)));
                i++;
            } else {
                throw new ExpressionException("unexpected '" + c + "'");
            }
        }
        return tokens;
    }

    /** End of a placeholder starting at {@code start} ({@code <a.b>} or {@code %a_b%}), or -1. */
    private static int placeholderEnd(String source, int start, char close) {
        for (int i = start + 1; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == close)
                return i > start + 1 ? i : -1;
            if (!Character.isLetterOrDigit(c) && "_.:-".indexOf(c) < 0)
                return -1;
        }
        return -1;
    }

    @Override
    public String toString() {
        return source;
    }
}
