package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.RollMode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/** Picks entries of a group according to a {@link RollMode}. */
public final class Roller {

    private Roller() {
    }

    /**
     * @param indices     picked entry indices, in the order they should run
     * @param nextCycle   cycle position to store for next time (unchanged unless the mode is {@code cycle})
     */
    public record Result(List<Integer> indices, int nextCycle) {
    }

    /**
     * @param weight  for {@code weighted}: relative weight; for {@code each}: chance 0-100. Entries {@code <= 0}
     *                are never picked.
     * @param cycle   the stored cycle position (only used by {@code cycle})
     */
    public static <T> Result roll(RollMode mode, List<T> entries, ToDoubleFunction<T> weight, int cycle,
            RandomGenerator random) {
        int n = entries.size();
        if (n == 0)
            return new Result(List.of(), cycle);

        return switch (mode.kind()) {
            case ALL -> new Result(range(n), cycle);
            case CYCLE -> {
                int index = Math.floorMod(cycle, n);
                yield new Result(List.of(index), (index + 1) % n);
            }
            case EACH -> {
                List<Integer> picked = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    double chance = weight.applyAsDouble(entries.get(i));
                    if (chance > 0 && random.nextDouble() * 100 < chance)
                        picked.add(i);
                }
                yield new Result(picked, cycle);
            }
            case WEIGHTED -> {
                int count = mode.isRange() ? mode.count() + random.nextInt(mode.maxCount() - mode.count() + 1)
                        : mode.count();
                yield new Result(weightedWithoutReplacement(entries, weight, count, random), cycle);
            }
        };
    }

    /** Picks up to {@code count} different entries by weight; results keep the entries' original order. */
    private static <T> List<Integer> weightedWithoutReplacement(List<T> entries, ToDoubleFunction<T> weight,
            int count, RandomGenerator random) {
        double[] weights = new double[entries.size()];
        for (int i = 0; i < weights.length; i++)
            weights[i] = Math.max(0, weight.applyAsDouble(entries.get(i)));

        List<Integer> picked = new ArrayList<>();
        for (int round = 0; round < count; round++) {
            double total = 0;
            for (double w : weights)
                total += w;
            if (total <= 0)
                break;
            double roll = random.nextDouble() * total;
            for (int i = 0; i < weights.length; i++) {
                if (weights[i] <= 0)
                    continue;
                roll -= weights[i];
                if (roll < 0) {
                    picked.add(i);
                    weights[i] = 0;
                    break;
                }
            }
        }
        picked.sort(null);
        return picked;
    }

    private static List<Integer> range(int n) {
        List<Integer> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
            list.add(i);
        return list;
    }
}
