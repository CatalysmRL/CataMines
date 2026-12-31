package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.yaml.Durations;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * How a single question is answered: one {@link Field} and buttons for fixed answers.
 *
 * @param emptyAllowed whether an empty text is an answer (else it cancels)
 */
record Input(Field field, List<Quick> quicks, Colors colors, boolean emptyAllowed) {

    /** A button that answers with a fixed text, like {@code none}. */
    record Quick(Message label, String answer) {
    }

    /** Which color buttons a text field gets. */
    enum Colors {
        NONE,
        /** Minecraft's colors by name, and a mixer for others. */
        NAMES,
        /** All as hex codes, and a mixer that also has how solid the color is ({@code #aarrggbb}). */
        HEX_SOLID
    }

    static final String KEY = "answer";

    private static Input of(Field field) {
        return new Input(field, List.of(), Colors.NONE, false);
    }

    static Input text(@Nullable String current) {
        return of(new Field.Text(KEY, Message.GUI_WINDOW_VALUE, current == null ? "" : current));
    }

    static Input color(@Nullable String current) {
        return new Input(text(current).field, List.of(), Colors.NAMES, false);
    }

    static Input background(@Nullable String current) {
        return new Input(text(current).field, List.of(), Colors.HEX_SOLID, false);
    }

    static Input slider(double min, double max, double step, @Nullable String current) {
        return slider(min, max, step, "", current);
    }

    static Input slider(double min, double max, double step, String ending, @Nullable String current) {
        return of(Field.slider(KEY, Message.GUI_WINDOW_VALUE, min, max, step, ending, current));
    }

    static Input range(int min, int max, @Nullable String current) {
        return of(Field.range(KEY, Message.GUI_WINDOW_VALUE, min, max, current));
    }

    static Input time(boolean hours, @Nullable Duration current) {
        return of(Field.time(KEY, Message.GUI_WINDOW_VALUE, hours, current == null ? null
                : Durations.format(current)));
    }

    /** Adds a button that answers with {@code answer}. */
    Input or(Message label, String answer) {
        List<Quick> more = new ArrayList<>(quicks);
        more.add(new Quick(label, answer));
        return new Input(field, List.copyOf(more), colors, emptyAllowed);
    }

    Input orEmpty() {
        return new Input(field, quicks, colors, true);
    }
}
