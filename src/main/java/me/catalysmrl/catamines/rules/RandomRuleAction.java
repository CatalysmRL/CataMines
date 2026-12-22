package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.rules.WeightedNames;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@code random{rules="treasure:10, trap:30, nothing:60"}}: runs one of these rules of {@code rules.yml}, picked by
 * weight for each target. {@code nothing} runs none. Other arguments are parameters for the rules that have them.
 */
final class RandomRuleAction implements RuleComponents.Action {

    private static final String[] RULES = { "rules", "r" };
    private static final String NOTHING = "nothing";

    private final RuleCallAction calls;

    RandomRuleAction(RuleCallAction calls) {
        this.calls = calls;
    }

    @Override
    public void run(RuleContext ctx, RuleContext.Target target, Args args) {
        WeightedNames.Entry picked = WeightedNames.pick(WeightedNames.parse(args.raw(RULES)), weight -> new Args(Map.of("weight", weight)).number(ctx, target, 0, "weight"),
                ThreadLocalRandom.current());
        if (picked != null && !picked.name().equalsIgnoreCase(NOTHING))
            calls.call(picked.name(), ctx, target, params(picked.name(), args));
    }

    /** The arguments that are parameters of the rule {@code name}. */
    private static Args params(String name, Args args) {
        Map<String, String> params = new HashMap<>();
        @Nullable Set<String> known = RuleCallAction.params(name);
        if (known != null) {
            for (String param : known)
                if (args.has(param))
                    params.put(param, args.raw(param));
        }
        return new Args(params);
    }

    @Override
    public void validate(Args args) {
        args.require(RULES);
        List<WeightedNames.Entry> entries = WeightedNames.parse(args.raw(RULES));
        Map<String, String> unused = new HashMap<>(args.all());
        for (String key : RULES)
            unused.remove(key);
        for (WeightedNames.Entry entry : entries) {
            new Args(Map.of("weight", entry.weight())).requireNumber(0, 1e9, "weight");
            if (entry.name().equalsIgnoreCase(NOTHING))
                continue;
            Args params = params(entry.name(), args);
            RuleCallAction.validateCall(entry.name(), params);
            unused.keySet().removeAll(params.all().keySet());
        }
        if (!unused.isEmpty())
            throw new IllegalArgumentException("none of the rules has a parameter '" + unused.keySet().iterator().next()
                    + "'");
    }
}
