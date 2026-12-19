package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.rules.Ticks;

import java.util.OptionalLong;
import java.util.Set;

/**
 * {@code delay 20} / {@code delay{t=2s}}: the rest of the rule's lines run that much later. {@link CompiledRule}
 * handles it; as an action it does nothing.
 */
final class DelayAction implements RuleComponents.Action {

    static final String[] TIME = { "t", "time", "ticks" };

    @Override
    public void run(RuleContext ctx, RuleContext.Target target, Args args) {
        // Handled by CompiledRule
    }

    /** @return the delay in ticks; 0 if the time (from a placeholder) isn't one */
    long ticks(RuleContext ctx, Args args) {
        RuleContext.Target trigger = ctx.triggerTarget();
        OptionalLong ticks = Ticks.parse(args.text(ctx, trigger, TIME));
        if (ticks.isPresent())
            return ticks.getAsLong();
        Double math = Args.math(args.raw(TIME), ctx, trigger); // like <param.seconds> * 20
        return math == null ? 0 : Math.max(0, Math.round(math));
    }

    @Override
    public void validate(Args args) {
        args.allowOnly(Set.of(TIME));
        args.require(TIME);
        String time = args.raw(TIME);
        if (time.contains("<") || time.contains("%")) {
            args.requireExpression(false, TIME);
            return;
        }
        OptionalLong ticks = Ticks.parse(time);
        if (ticks.isEmpty())
            throw new IllegalArgumentException("'" + time + "' isn't a time, like 20 (ticks), 2s, 1m or 1h");
        if (ticks.getAsLong() <= 0)
            throw new IllegalArgumentException("the delay must be longer than 0");
    }
}
