package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.model.yaml.Ticks;
import me.catalysmrl.catamines.model.LibraryRule;
import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code rule{r=name, param=value}}: runs a rule of {@code rules.yml} for each target. In the called rule,
 * {@code @trigger} is that target and {@code <param.x>} its parameters. Its {@code if:} and {@code cooldown} apply
 * as usual. {@code repeat=5, every=1s} runs it several times, {@code <repeat.number>} counting up.
 */
final class RuleCallAction implements RuleComponents.Action {

    private static final String[] NAME = { "r", "rule" };
    private static final String[] REPEAT = { "repeat" };
    private static final String[] EVERY = { "every" };
    private static final int MAX_REPEAT = 1000;
    /** Rules calling rules calling rules...: stop somewhere (a rule calling itself would never end). */
    private static final int MAX_DEPTH = 16;

    private int depth;
    private boolean warnedDepth;

    @Override
    public void run(RuleContext ctx, RuleContext.Target target, Args args) {
        call(args.raw(NAME), ctx, target, args);
    }

    /** Runs the rule {@code name} for the target, with the parameters in {@code args}. */
    void call(String name, RuleContext ctx, RuleContext.Target target, Args args) {
        RuleLibrary library = CataMines.getInstance().getRuleLibrary();
        LibraryRule definition = library.get(name);
        CompiledRule rule = library.compiled(name);
        if (definition == null || rule == null)
            return; // removed from rules.yml since the mine was checked, or broken (logged)
        if (depth >= MAX_DEPTH) {
            if (!warnedDepth) {
                warnedDepth = true;
                CataMines.getInstance().getLogger().warning("rule{r=" + name + "}: rules call each other more than "
                        + MAX_DEPTH + " deep (a rule calling itself?), stopped there");
            }
            return;
        }

        Map<String, String> extra = new HashMap<>(ctx.extra());
        extra.keySet().removeIf(key -> key.startsWith("param.") || key.startsWith("repeat.")
                || key.startsWith("area.") // the caller's distance and region: the called rule has none
                || key.startsWith(RuleContext.TEXT_FORM)); // only this call's
        definition.params().forEach((param, fallback) -> {
            // Filled in now, for the caller's target: rule{r=x, finder=<trigger.name>} keeps the finder's name
            String value = args.has(param) ? args.text(ctx, target, param)
                    : fallback == null ? "" : ctx.resolve(fallback, target);
            extra.put("param." + param, value);
            // For messages: the admin's formatting works, values put in by placeholders stay plain text
            String text = args.has(param) ? args.message(ctx, target, param)
                    : fallback == null ? "" : ctx.resolveText(fallback, target);
            extra.put(RuleContext.TEXT_FORM + "param." + param, text);
        });
        int times = args.has(REPEAT) ? (int) Math.max(1, Math.min(MAX_REPEAT,
                Math.round(args.number(ctx, target, 1, REPEAT)))) : 1;
        long every = args.has(EVERY) ? ticks(args.text(ctx, target, EVERY)) : 0;
        extra.put("repeat.total", String.valueOf(times));

        Location location = target.player() != null ? ctx.location() : target.location();
        RuleContext called = new RuleContext(ctx.trigger(), ctx.mine(), ctx.compiled(), ctx.variant(),
                target.player(), location, ctx.blockType(), ctx.event(), extra);
        for (int i = 1; i <= times; i++) {
            RuleContext run = called.withExtra(Map.of("repeat.number", String.valueOf(i)));
            if (i == 1 || every <= 0) {
                runNow(rule, run);
            } else {
                RuleContext later = run.later();
                CataMines.getInstance().getRuleTasks().later(later, every * (i - 1), () -> runNow(rule, later));
            }
        }
    }

    private void runNow(CompiledRule rule, RuleContext called) {
        depth++;
        try {
            RuleEvaluator.run(List.of(rule), called);
        } finally {
            depth--;
        }
    }

    private static long ticks(@Nullable String time) {
        return time == null ? 0 : Ticks.parse(time).orElse(0);
    }

    @Override
    public void validate(Args args) {
        args.require(NAME);
        validateCall(args.raw(NAME), args);
    }

    /** The parameters of the rule {@code name}, null if there's no such rule. */
    static @Nullable Set<String> params(String name) {
        LibraryRule definition = CataMines.getInstance().getRuleLibrary().get(name);
        return definition == null ? null : definition.params().keySet();
    }

    /** @throws IllegalArgumentException if there's no rule {@code name} or {@code args} don't fit it */
    static void validateCall(String name, Args args) {
        RuleLibrary library = CataMines.getInstance().getRuleLibrary();
        LibraryRule definition = library.get(name);
        if (definition == null) {
            List<String> names = library.names();
            throw new IllegalArgumentException("there's no rule '" + name + "' in rules.yml"
                    + (names.isEmpty() ? "" : " (" + String.join(", ", names) + ")"));
        }
        Set<String> allowed = new HashSet<>(definition.params().keySet());
        allowed.addAll(List.of(NAME));
        allowed.addAll(List.of(REPEAT));
        allowed.addAll(List.of(EVERY));
        args.allowOnly(allowed);
        args.requireNumber(1, MAX_REPEAT, REPEAT);
        String every = args.raw(EVERY);
        if (every != null) {
            if (!args.has(REPEAT))
                throw new IllegalArgumentException("'every' needs 'repeat'");
            if (!every.contains("<") && !every.contains("%") && Ticks.parse(every).orElse(0) <= 0)
                throw new IllegalArgumentException("'every' must be a time, like 20 (ticks), 2s, 1m or 1h");
        }
        definition.params().forEach((param, fallback) -> {
            if (fallback == null && !args.has(param))
                throw new IllegalArgumentException("rule '" + name + "' needs '" + param + "'");
        });
    }
}
