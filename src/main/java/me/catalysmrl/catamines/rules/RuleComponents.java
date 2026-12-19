package me.catalysmrl.catamines.rules;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The three kinds of rule components. Implementations are registered in {@link RuleRegistry}; other plugins can
 * add their own through the API ({@code CataMinesApi#registerAction} etc., see {@code apiimpl/Api}).
 * <p>
 * {@code validate} runs when a mine is compiled, so mistakes are reported up front. Throw
 * {@link IllegalArgumentException} with a short message.
 */
public final class RuleComponents {

    private RuleComponents() {
    }

    /** Does something, once per target. */
    public interface Action {
        void run(RuleContext ctx, RuleContext.Target target, Args args);

        default void validate(Args args) {
        }
    }

    /** Picks targets. */
    public interface Targeter {
        List<RuleContext.Target> targets(RuleContext ctx, Args args);

        default void validate(Args args) {
        }
    }

    /**
     * {@code <prefix.key>} placeholders from another plugin. Returns the raw value (null: not one), inserted as plain
     * text.
     */
    public interface Placeholder {
        @Nullable String value(RuleContext ctx, @Nullable RuleContext.Target target, String key);
    }

    /** A check. {@code target} is the action's target for inline conditions, the trigger for {@code if:}. */
    public interface Condition {
        boolean test(RuleContext ctx, @Nullable RuleContext.Target target, Args args);

        default void validate(Args args) {
        }
    }
}
