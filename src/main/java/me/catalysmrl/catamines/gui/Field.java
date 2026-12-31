package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.yaml.Durations;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Something to fill in: a text, sliders, a switch, a choice or who gets something. The answer is always a text, written
 * like a player would type it ({@code 1-3}, {@code 5m}, {@code true}), so it's checked the same way no matter how it was
 * entered.
 */
sealed interface Field {

    String key();

    Message label();

    /** The answer if nothing is changed. */
    String current();

    record Text(String key, Message label, String current) implements Field {
    }

    /** A color, typed or picked. @param quicks fixed answers besides the colors, like {@code none} */
    record Color(String key, Message label, String current, List<Input.Quick> quicks) implements Field {
    }

    record Toggle(String key, Message label, boolean on) implements Field {
        @Override
        public String current() {
            return String.valueOf(on);
        }
    }

    record Choice(String key, Message label, String current, List<Option> options) implements Field {
    }

    record Option(String id, Component text) {
    }

    /**
     * Who gets something: a list with the common choices and a slider for how near is near, or typed as a targeter.
     *
     * @param current the targeter
     * @param typed   whether it's typed; always the case for targeters the list doesn't have
     */
    record Audience(String key, Message label, String current, boolean typed) implements Field {

        static final int MAX_DISTANCE = 100;
        private static final Pattern NEAR = Pattern.compile("@playersNearMine\\{d=(\\d{1,3})}");

        enum Who {
            IN_MINE, NEAR, WORLD, SERVER
        }

        public Audience {
            typed |= who(current) == null;
        }

        /** What the list has for a targeter; null if it's another one. */
        static @Nullable Who who(String targeter) {
            return switch (targeter) {
                case "@playersInMine" -> Who.IN_MINE;
                case "@world" -> Who.WORLD;
                case "@server" -> Who.SERVER;
                default -> {
                    Matcher near = NEAR.matcher(targeter);
                    yield near.matches() && Integer.parseInt(near.group(1)) >= 1
                            && Integer.parseInt(near.group(1)) <= MAX_DISTANCE ? Who.NEAR : null;
                }
            };
        }

        /** How near is near; the default if it's for others. */
        static int distance(String targeter) {
            Matcher near = NEAR.matcher(targeter);
            return near.matches() ? Integer.parseInt(near.group(1)) : distance(MineSettings.NEAR_DEFAULT);
        }

        static String targeter(Who who, int distance) {
            return switch (who) {
                case IN_MINE -> "@playersInMine";
                case NEAR -> "@playersNearMine{d=" + distance + "}";
                case WORLD -> "@world";
                case SERVER -> "@server";
            };
        }

        /** The answer for a choice of the list. Moving only the slider also means near. */
        String picked(Who who, int distance) {
            return targeter(who == who(current) && distance != distance(current) ? Who.NEAR : who, distance);
        }

        Audience asList() {
            return new Audience(key, label, who(current) == null ? MineSettings.NEAR_DEFAULT : current, false);
        }
    }

    /** The same field with another answer, which is typed if it was a slider. */
    default Field with(String answer) {
        return switch (this) {
            case Text text -> new Text(text.key, text.label, answer);
            case Color color -> new Color(color.key, color.label, answer, color.quicks);
            case Toggle toggle -> new Toggle(toggle.key, toggle.label, answer.equals("true"));
            case Choice choice -> new Choice(choice.key, choice.label, answer, choice.options);
            case Audience audience -> new Audience(audience.key, audience.label, answer, audience.typed);
            case Sliders sliders -> new Text(sliders.key, sliders.label, answer);
        };
    }

    /** One or more sliders that make up one value. */
    record Sliders(String key, Message label, List<Bar> bars, Function<double[], String> join) implements Field {
        @Override
        public String current() {
            return join.apply(bars.stream().mapToDouble(Bar::initial).toArray());
        }
    }

    /** @param label null for the label of the field */
    record Bar(@Nullable Message label, double min, double max, double step, double initial) {
    }

    Pattern RANGE = Pattern.compile("(\\d{1,6})(?:\\s*-\\s*(\\d{1,6}))?");

    /**
     * A number with an ending like {@code %}.
     *
     * @param current null starts at {@code min}; a value the slider can't show gives a text field
     */
    static Field slider(String key, Message label, double min, double max, double step, String ending,
            @Nullable String current) {
        double value = min;
        if (current != null) {
            try {
                if (!current.endsWith(ending))
                    return new Text(key, label, current);
                value = Double.parseDouble(current.substring(0, current.length() - ending.length()));
            } catch (NumberFormatException e) {
                return new Text(key, label, current);
            }
        }
        return fits(value, min, max, step) ? new Sliders(key, label, List.of(new Bar(null, min, max, step, value)),
                values -> number(values[0]) + ending) : new Text(key, label, current);
    }

    /** A whole number or a range of them, like {@code 3} or {@code 1-3}: a slider for each end. */
    static Field range(String key, Message label, int min, int max, @Nullable String current) {
        int from = min;
        int to = min;
        if (current != null) {
            Matcher matcher = RANGE.matcher(current);
            if (!matcher.matches())
                return new Text(key, label, current);
            from = Integer.parseInt(matcher.group(1));
            to = matcher.group(2) == null ? from : Integer.parseInt(matcher.group(2));
            if (from < min || to > max || from > to)
                return new Text(key, label, current);
        }
        return new Sliders(key, label, List.of(new Bar(Message.GUI_WINDOW_AT_LEAST, min, max, 1, from),
                new Bar(Message.GUI_WINDOW_AT_MOST, min, max, 1, to)), values -> {
                    // Either slider may be the higher one
                    String low = number(Math.min(values[0], values[1]));
                    String high = number(Math.max(values[0], values[1]));
                    return low.equals(high) ? low : low + "-" + high;
                });
    }

    /** A time like {@code 1h30m}: minutes and seconds, and hours if wanted. */
    static Field time(String key, Message label, boolean hours, @Nullable String current) {
        long seconds = 0;
        if (current != null) {
            Optional<Duration> parsed = Durations.parse(current);
            if (parsed.isEmpty() || parsed.get().toSeconds() >= (hours ? 86400 : 3600))
                return new Text(key, label, current);
            seconds = parsed.get().toSeconds();
        }
        List<Bar> bars = new ArrayList<>();
        if (hours)
            bars.add(new Bar(Message.GUI_WINDOW_HOURS, 0, 23, 1, seconds / 3600));
        bars.add(new Bar(Message.GUI_WINDOW_MINUTES, 0, 59, 1, seconds % 3600 / 60));
        bars.add(new Bar(Message.GUI_WINDOW_SECONDS, 0, 59, 1, seconds % 60));
        return new Sliders(key, label, bars, values -> {
            double total = 0;
            for (double value : values)
                total = total * 60 + value;
            return Durations.format(Duration.ofSeconds(Math.round(total)));
        });
    }

    private static boolean fits(double value, double min, double max, double step) {
        double steps = (value - min) / step;
        return value >= min && value <= max && Math.abs(steps - Math.rint(steps)) < 1e-6;
    }

    /** A slider's number without the noise of its float: 0.3, not 0.30000001. */
    static String number(double value) {
        double rounded = Math.round(value * 1000) / 1000.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded)
                : BigDecimal.valueOf(rounded).stripTrailingZeros().toPlainString();
    }
}
