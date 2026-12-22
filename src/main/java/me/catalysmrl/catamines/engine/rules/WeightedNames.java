package me.catalysmrl.catamines.engine.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/** Names with weights, like {@code "treasure:10, trap:30, nothing"}. A name without a weight has weight 1. */
public final class WeightedNames {

    /** @param weight a number, math or a placeholder, worked out when picking */
    public record Entry(String name, String weight) {
    }

    private WeightedNames() {
    }

    /** @throws IllegalArgumentException if it's empty or an entry has no name or an empty weight */
    public static List<Entry> parse(String text) {
        List<Entry> entries = new ArrayList<>();
        for (String part : text.split(",", -1)) {
            int colon = part.indexOf(':');
            String name = (colon < 0 ? part : part.substring(0, colon)).trim();
            String weight = colon < 0 ? "1" : part.substring(colon + 1).trim();
            if (name.isEmpty() || weight.isEmpty())
                throw new IllegalArgumentException("'" + text + "' must be names with weights, like \"treasure:10, trap:30\"");
            entries.add(new Entry(name, weight));
        }
        return entries;
    }

    /** One of the entries by weight, or null if no weight is above 0. */
    public static Entry pick(List<Entry> entries, ToDoubleFunction<String> weightOf, RandomGenerator random) {
        double[] weights = entries.stream().mapToDouble(e -> Math.max(0, weightOf.applyAsDouble(e.weight()))).toArray();
        double total = 0;
        for (double weight : weights)
            total += weight;
        if (!(total > 0) || Double.isInfinite(total))
            return null;
        double roll = random.nextDouble() * total;
        Entry last = null;
        for (int i = 0; i < weights.length; i++) {
            if (weights[i] <= 0)
                continue;
            last = entries.get(i);
            roll -= weights[i];
            if (roll < 0)
                return last;
        }
        return last;
    }
}
