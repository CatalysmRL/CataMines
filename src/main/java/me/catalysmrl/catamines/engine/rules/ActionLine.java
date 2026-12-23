package me.catalysmrl.catamines.engine.rules;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A parsed MythicMobs-style line: {@code action{args} @targeter{args} ?condition{args} ?!condition{args}
 * ?~condition{args}}.
 *
 * @param targeter   null means the default ({@code @trigger})
 * @param conditions inline conditions, checked per target or for the trigger
 */
public record ActionLine(Component action, @Nullable Component targeter, List<InlineCondition> conditions) {

    public ActionLine {
        Objects.requireNonNull(action);
        conditions = List.copyOf(conditions);
    }

    /** A name with arguments. Names are lowercase; argument keys are lowercase, values kept as written. */
    public record Component(String name, Map<String, String> args) {
        public Component {
            Objects.requireNonNull(name);
            args = Map.copyOf(args);
        }
    }

    /** @param ofTrigger {@code ?~}: checked once for the trigger instead of for each target */
    public record InlineCondition(Component condition, boolean negated, boolean ofTrigger) {
        public InlineCondition(Component condition, boolean negated) {
            this(condition, negated, false);
        }
    }
}
