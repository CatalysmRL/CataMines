package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.RollMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class RollerTest {

    private static final List<Double> WEIGHTS = List.of(90.0, 10.0);

    private static Roller.Result roll(RollMode mode, List<Double> entries, int cycle, RandomGenerator random) {
        return Roller.roll(mode, entries, Double::doubleValue, cycle, random);
    }

    @Test
    void weightedFollowsWeights() {
        RandomGenerator random = new SplittableRandom(42);
        int[] counts = new int[2];
        for (int i = 0; i < 100_000; i++)
            counts[roll(RollMode.WEIGHTED, WEIGHTS, 0, random).indices().getFirst()]++;
        assertEquals(0.9, counts[0] / 100_000.0, 0.01);
        assertEquals(0.1, counts[1] / 100_000.0, 0.01);
    }

    @Test
    void weightedNeverPicksZeroWeights() {
        RandomGenerator random = new SplittableRandom(1);
        for (int i = 0; i < 1000; i++)
            assertEquals(List.of(1), roll(RollMode.WEIGHTED, List.of(0.0, 5.0, -3.0), 0, random).indices());
        assertEquals(List.of(), roll(RollMode.WEIGHTED, List.of(0.0, 0.0), 0, random).indices());
    }

    @Test
    void weightedCountPicksDistinctEntriesInOrder() {
        RandomGenerator random = new SplittableRandom(7);
        RollMode three = new RollMode(RollMode.Kind.WEIGHTED, 3);
        for (int i = 0; i < 1000; i++) {
            List<Integer> picked = roll(three, List.of(1.0, 1.0, 1.0, 1.0, 1.0), 0, random).indices();
            assertEquals(3, picked.size());
            assertEquals(3, picked.stream().distinct().count());
            assertEquals(picked.stream().sorted().toList(), picked);
        }
        // Asking for more than there are returns all of them
        assertEquals(List.of(0, 1), roll(three, List.of(1.0, 1.0), 0, random).indices());
    }

    @Test
    void eachRollsEveryEntryIndependently() {
        RandomGenerator random = new SplittableRandom(3);
        int always = 0, rare = 0, never = 0;
        for (int i = 0; i < 100_000; i++) {
            List<Integer> picked = roll(RollMode.EACH, List.of(100.0, 1.0, 0.0), 0, random).indices();
            if (picked.contains(0)) always++;
            if (picked.contains(1)) rare++;
            if (picked.contains(2)) never++;
        }
        assertEquals(100_000, always);
        assertEquals(0.01, rare / 100_000.0, 0.002);
        assertEquals(0, never);
    }

    @Test
    void allReturnsEverythingInOrder() {
        assertEquals(List.of(0, 1, 2), roll(RollMode.ALL, List.of(0.0, 1.0, 2.0), 0, new SplittableRandom()).indices());
    }

    @Test
    void cycleGoesRoundRobin() {
        RandomGenerator random = new SplittableRandom();
        List<Double> three = List.of(1.0, 1.0, 1.0);
        int cycle = 0;
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            Roller.Result result = roll(RollMode.CYCLE, three, cycle, random);
            order.append(result.indices().getFirst());
            cycle = result.nextCycle();
        }
        assertEquals("0120120", order.toString());
        // A stored position past the end (entries were removed) wraps around
        assertEquals(List.of(1), roll(RollMode.CYCLE, three, 7, random).indices());
    }

    @Test
    void emptyGroupPicksNothing() {
        for (RollMode mode : List.of(RollMode.WEIGHTED, RollMode.EACH, RollMode.ALL, RollMode.CYCLE))
            assertEquals(List.of(), roll(mode, List.of(), 0, new SplittableRandom()).indices());
    }

    @Test
    void weightedRangePicksARandomCount() {
        SplittableRandom random = new SplittableRandom(3);
        List<Double> five = List.of(1.0, 1.0, 1.0, 1.0, 1.0);
        int[] seen = new int[6];
        for (int i = 0; i < 30_000; i++)
            seen[roll(new RollMode(RollMode.Kind.WEIGHTED, 0, 2), five, 0, random).indices().size()]++;
        assertTrue(seen[0] > 9_000 && seen[1] > 9_000 && seen[2] > 9_000);
        assertEquals(0, seen[3]);
        // Never more than there are entries
        assertEquals(2, roll(new RollMode(RollMode.Kind.WEIGHTED, 3, 4), WEIGHTS, 0, random).indices().size());
    }
}
