package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.engine.GlowSpots.Spot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GlowSpotsTest {

    private static List<Spot> visible(GlowSpots spots, double x, double[] reach, int limit, Set<Integer> seen) {
        return spots.visible(x, 0.5, 0.5, reach, limit, spot -> seen.contains(spot.x()));
    }

    private static Set<Integer> xs(List<Spot> spots) {
        Set<Integer> xs = new HashSet<>();
        spots.forEach(spot -> xs.add(spot.x()));
        return xs;
    }

    private static GlowSpots row(int from, int to) {
        GlowSpots spots = new GlowSpots();
        for (int x = from; x < to; x++)
            assertTrue(spots.add(x, 0, 0, 0));
        return spots;
    }

    @Test
    void remembersBlocks() {
        GlowSpots spots = new GlowSpots();
        assertTrue(spots.add(-1, -64, 17, 3));
        assertFalse(spots.add(-1, -64, 17, 4));
        assertTrue(spots.add(-1, 319, 17, 5));
        assertTrue(spots.add(-17, 0, 17, 6));
        assertEquals(3, spots.kind(-1, -64, 17));
        assertEquals(5, spots.kind(-1, 319, 17));
        assertEquals(-1, spots.kind(-1, 0, 17));
        assertEquals(3, spots.size());
        assertTrue(spots.remove(-1, -64, 17));
        assertFalse(spots.remove(-1, -64, 17));
        spots.removeChunk(-1, 1);
        assertEquals(1, spots.size());
        assertEquals(6, spots.kind(-17, 0, 17));
    }

    @Test
    void knowsWhetherItIsNear() {
        assertFalse(new GlowSpots().isNear(0, 0, 0, 100));
        GlowSpots spots = row(10, 20);
        assertTrue(spots.isNear(0, 0, 0, 10));
        assertFalse(spots.isNear(0, 0, 0, 9));
        assertTrue(spots.isNear(25, 0, 0, 5));
        assertFalse(spots.isNear(15, 20, 0, 5));
    }

    /** Against the plain way: sort all blocks by distance. */
    @Test
    void findsTheNearest() {
        Random random = new Random(7);
        GlowSpots spots = new GlowSpots();
        List<int[]> all = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            int[] at = { random.nextInt(160) - 80, random.nextInt(80) - 40, random.nextInt(160) - 80, random.nextInt(3) };
            if (spots.add(at[0], at[1], at[2], at[3]))
                all.add(at);
        }
        double[] reach = { 60, 20, -1 }; // the third kind isn't for this player
        for (int limit : new int[] { 1, 40, 300, 5000 }) {
            double x = random.nextDouble(160) - 80;
            double y = random.nextDouble(80) - 40;
            double z = random.nextDouble(160) - 80;
            // In range (60 or 20 blocks) near to far, then what is loaded early (up to 76 or 30)
            List<Double> expected = new ArrayList<>(all.stream()
                    .filter(at -> reach[at[3]] >= 0 && Math.sqrt(distance(at, x, y, z)) <= reach[at[3]])
                    .map(at -> distance(at, x, y, z)).sorted().toList());
            expected.addAll(all.stream()
                    .filter(at -> reach[at[3]] >= 0 && Math.sqrt(distance(at, x, y, z)) > reach[at[3]]
                            && Math.sqrt(distance(at, x, y, z)) <= (at[3] == 0 ? 76 : 30))
                    .map(at -> distance(at, x, y, z)).sorted().toList());
            List<Double> found = spots.visible(x, y, z, reach, limit, spot -> false).stream()
                    .map(Spot::distanceSquared).toList();
            assertEquals(expected.subList(0, Math.min(limit, expected.size())), found);
        }
    }

    private static double distance(int[] at, double x, double y, double z) {
        double dx = at[0] + 0.5 - x;
        double dy = at[1] + 0.5 - y;
        double dz = at[2] + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }

    @Test
    void staysWithinTheLimitAndFollows() {
        GlowSpots spots = row(0, 200);
        double[] reach = { 64 };
        Set<Integer> seen = xs(visible(spots, 0.5, reach, 16, Set.of()));
        assertEquals(xs(visible(row(0, 16), 0.5, reach, 16, Set.of())), seen);
        // One step: the farthest ones that are seen stay
        assertEquals(seen, xs(visible(spots, 1.5, reach, 16, seen)));
        // Far away: the new nearest ones, never more than the limit
        List<Spot> later = visible(spots, 100.5, reach, 16, seen);
        assertEquals(16, later.size());
        assertTrue(later.stream().allMatch(spot -> Math.abs(spot.x() - 100) <= 8));
    }

    @Test
    void loadsBlocksEarlyAndKeepsThemALittle() {
        GlowSpots spots = row(0, 1);
        double[] range = { 10 }; // loaded from 16 blocks on
        assertFalse(visible(spots, 10.5, range, 5, Set.of()).getFirst().early());
        assertTrue(visible(spots, 16.5, range, 5, Set.of()).getFirst().early());
        assertEquals(0, visible(spots, 17.5, range, 5, Set.of()).size());
        assertEquals(1, visible(spots, 17.5, range, 5, Set.of(0)).size());
        assertEquals(0, visible(spots, 19, range, 5, Set.of(0)).size());
        assertEquals(0, visible(spots, 0.5, new double[] { -1 }, 5, Set.of(0)).size());
        assertEquals(0, visible(new GlowSpots(), 0.5, new double[0], 5, Set.of()).size());
    }

    /** Blocks with a short range that are only almost in range don't take the place of ones that can be seen. */
    @Test
    void blocksInRangeGoFirst() {
        GlowSpots spots = row(12, 16); // range 10
        for (int x = 40; x < 60; x++)
            spots.add(x, 0, 0, 1); // range 64
        double[] ranges = { 10, 64 };
        Set<Integer> early = Set.of(12, 13, 14, 15);
        List<Spot> loaded = visible(spots, 0.5, ranges, 16, early);
        assertEquals(16, loaded.size());
        assertTrue(loaded.stream().noneMatch(Spot::early));
        // With room for all of them, they're loaded too
        assertEquals(24, visible(spots, 0.5, ranges, 100, Set.of()).size());
    }
}
