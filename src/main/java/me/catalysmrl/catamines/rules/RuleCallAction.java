package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.model.LibraryRule;
import org.bukkit.Location;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code rule{r=name, param=value}}: runs a rule of {@code rules.yml} for each target. In the called rule,
 * {@code @trigger} is that target and {@code <param.x>} its parameters. Its {@code if:} and {@code cooldown} apply
 * as usual.
 */
final class RuleCallAction implements RuleComponents.Action {

    private static final String[] NAME = { "r", "rule" };
    /** Rules calling rules calling rules...: stop somewhere (a rule calling itself would never end). */
    private static final int MAX_DEPTH = 16;

    private int depth;
    private boolean warnedDepth;

    @Override
    public void run(RuleContext ctx, RuleContext.Target target, Args args) {
        RuleLibrary library = CataMines.getInstance().getRuleLibrary();
        String name = args.raw(NAME);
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
        extra.keySet().removeIf(key -> key.startsWith("param.")); // only this rule's parameters
        definition.params().forEach((param, fallback) -> {
            // Filled in now, for the caller's target: rule{r=x, finder=<trigger.name>} keeps the finder's name
            String value = args.has(param) ? args.text(ctx, target, param)
                    : fallback == null ? "" : ctx.resolve(fallback, target);
            extra.put("param." + param, value);
        });
        Location location = target.player() != null ? ctx.location() : target.location();
        RuleContext called = new RuleContext(ctx.trigger(), ctx.mine(), ctx.compiled(), ctx.variant(),
                target.player(), location, ctx.blockType(), ctx.breakEvent(), extra);
        depth++;
        try {
            RuleEvaluator.run(List.of(rule), called);
        } finally {
            depth--;
        }
    }

    @Override
    public void validate(Args args) {
        args.require(NAME);
        String name = args.raw(NAME);
        RuleLibrary library = CataMines.getInstance().getRuleLibrary();
        LibraryRule definition = library.get(name);
        if (definition == null) {
            List<String> names = library.names();
            throw new IllegalArgumentException("there's no rule '" + name + "' in rules.yml"
                    + (names.isEmpty() ? "" : " (" + String.join(", ", names) + ")"));
        }
        Set<String> allowed = new java.util.HashSet<>(definition.params().keySet());
        allowed.addAll(List.of(NAME));
        args.allowOnly(allowed);
        definition.params().forEach((param, fallback) -> {
            if (fallback == null && !args.has(param))
                throw new IllegalArgumentException("rule '" + name + "' needs '" + param + "'");
        });
    }
}
