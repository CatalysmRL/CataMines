package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.VeinSize;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeinPlannerTest {

    /** A box from (-5, 60, -5), or the ball in it. */
    private record Box(int x, int y, int z, boolean ball) implements VeinPlanner.Area {

        @Override
        public int minX() {
            return -5;
        }

        @Override
        public int minY() {
            return 60;
        }

        @Override
        public int minZ() {
            return -5;
        }

        @Override
        public int maxX() {
            return -5 + x - 1;
        }

        @Override
        public int maxY() {
            return 60 + y - 1;
        }

        @Override
        public int maxZ() {
            return -5 + z - 1;
        }

        @Override
        public boolean contains(int px, int py, int pz) {
            double dx = (px + 5.5) / x * 2 - 1;
            double dy = (py - 59.5) / y * 2 - 1;
            double dz = (pz + 5.5) / z * 2 - 1;
            return !ball || dx * dx + dy * dy + dz * dz <= 1;
        }

        @Override
        public long size() {
            return count(this, null, 0);
        }
    }

    /** Positions of the area with a vein of {@code entry}, or all without a layout. */
    private static long count(Box area, VeinPlanner.Layout layout, int entry) {
        long count = 0;
        for (int x = area.minX(); x <= area.maxX(); x++)
            for (int y = area.minY(); y <= area.maxY(); y++)
                for (int z = area.minZ(); z <= area.maxZ(); z++)
                    if (area.contains(x, y, z) && (layout == null || layout.at(x, y, z) == entry))
                        count++;
        return count;
    }

    private static BlockEntry entry(String block, double weight, String vein) {
        BlockEntry entry = new BlockEntry(block, weight, Triggers.NONE);
        return vein == null ? entry : entry.withVein(VeinSize.parse(vein));
    }

    private static final List<BlockEntry> ORES = List.of(entry("stone", 85, null), entry("andesite", 8, "20-40"),
            entry("coal_ore", 5, "6-14"), entry("diamond_ore", 2, "2-6"));

    @Test
    void keepsTheShares() {
        for (boolean ball : new boolean[] {false, true}) {
            Box area = new Box(40, 30, 40, ball);
            VeinPlanner.Layout layout = VeinPlanner.plan(ORES, area, 42);
            double size = area.size();
            assertEquals(0, count(area, layout, 0), "stone has no veins");
            // Off by less than one vein
            assertEquals(size * 0.08, count(area, layout, 1), 40);
            assertEquals(size * 0.05, count(area, layout, 2), 14);
            assertEquals(size * 0.02, count(area, layout, 3), 6);
        }
    }

    @Test
    void sharesAreRightOnAverageInSmallMines() {
        Box area = new Box(5, 5, 5, false);
        double coal = 0;
        for (int seed = 0; seed < 4000; seed++)
            coal += count(area, VeinPlanner.plan(ORES, area, seed), 2);
        assertEquals(125 * 0.05, coal / 4000, 0.4);
    }

    @Test
    void groupsBlocks() {
        Box area = new Box(40, 30, 40, false);
        List<BlockEntry> entries = List.of(entry("stone", 99, null), entry("coal_ore", 1, "12"));
        VeinPlanner.Layout layout = VeinPlanner.plan(entries, area, 7);
        int alone = 0;
        for (int x = area.minX(); x <= area.maxX(); x++)
            for (int y = area.minY(); y <= area.maxY(); y++)
                for (int z = area.minZ(); z <= area.maxZ(); z++)
                    if (layout.at(x, y, z) == 1 && layout.at(x + 1, y, z) != 1 && layout.at(x - 1, y, z) != 1
                            && layout.at(x, y + 1, z) != 1 && layout.at(x, y - 1, z) != 1
                            && layout.at(x, y, z + 1) != 1 && layout.at(x, y, z - 1) != 1)
                        alone++;
        assertEquals(0, alone, "every coal ore touches another one");
        assertEquals(480, count(area, layout, 1), 12);
    }

    @Test
    void staysInTheArea() {
        Box ball = new Box(20, 20, 20, true);
        VeinPlanner.Layout layout = VeinPlanner.plan(List.of(entry("stone", 1, null), entry("dirt", 1, "50")), ball, 3);
        for (int x = -10; x <= 20; x++)
            for (int y = 55; y <= 85; y++)
                for (int z = -10; z <= 20; z++)
                    if (!ball.contains(x, y, z))
                        assertEquals(-1, layout.at(x, y, z));
    }

    @Test
    void theMostCommonBlockFillsTheRestIfAllHaveVeins() {
        List<BlockEntry> entries = List.of(entry("dirt", 20, "5"), entry("stone", 70, "5"), entry("clay", 10, "5"));
        assertEquals(Set.of(1), VeinPlanner.between(entries));
        Box area = new Box(20, 20, 20, false);
        VeinPlanner.Layout layout = VeinPlanner.plan(entries, area, 1);
        assertEquals(0, count(area, layout, 1));
        assertEquals(1600, count(area, layout, 0), 5);
        assertTrue(VeinPlanner.hasVeins(entries));
        assertFalse(VeinPlanner.hasVeins(List.of(entry("stone", 1, null))));
    }

    @Test
    void fillsAlmostEverythingWithVeins() {
        Box area = new Box(20, 20, 20, false);
        VeinPlanner.Layout layout = VeinPlanner.plan(List.of(entry("stone", 3, null), entry("dirt", 97, "30-60")), area,
                9);
        assertEquals(7760, count(area, layout, 1), 60);
    }

    @Test
    void differsPerReset() {
        Box area = new Box(20, 20, 20, false);
        VeinPlanner.Layout a = VeinPlanner.plan(ORES, area, 1);
        VeinPlanner.Layout b = VeinPlanner.plan(ORES, area, 2);
        int moved = 0;
        for (int x = area.minX(); x <= area.maxX(); x++)
            for (int y = area.minY(); y <= area.maxY(); y++)
                for (int z = area.minZ(); z <= area.maxZ(); z++)
                    if (a.at(x, y, z) != b.at(x, y, z))
                        moved++;
        assertTrue(moved > 500, "only " + moved + " blocks differ");
    }
}
