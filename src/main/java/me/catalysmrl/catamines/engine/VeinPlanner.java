package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.VeinSize;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Decides where the ore veins of a reset go ({@code vein:} of a block). Every block keeps its share of the area: veins
 * are placed until the block has as many blocks as its weight says.
 */
public final class VeinPlanner {

    /** How often to look for a free spot for the next vein before giving up (the area is full or very thin). */
    private static final int TRIES = 2000;

    /** What gets filled: a box, the positions in it that belong to the area, and how many those are. */
    public interface Area {

        int minX();

        int minY();

        int minZ();

        int maxX();

        int maxY();

        int maxZ();

        boolean contains(int x, int y, int z);

        /** The number of positions that belong to it. */
        long size();
    }

    /** Which positions belong to a vein. Doesn't change once made, so any thread can read it. */
    public static final class Layout {

        private final Area area;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;
        /** The entry of the vein at each position of the box + 1, or 0. */
        private final short[] entries;

        private Layout(Area area) {
            this.area = area;
            sizeX = area.maxX() - area.minX() + 1;
            sizeY = area.maxY() - area.minY() + 1;
            sizeZ = area.maxZ() - area.minZ() + 1;
            long volume = (long) sizeX * sizeY * sizeZ;
            entries = new short[volume > Integer.MAX_VALUE - 8 ? 0 : (int) volume];
        }

        /** The index of the block entry whose vein is here, or -1 for none. */
        public int at(int x, int y, int z) {
            int index = index(x, y, z);
            return index < 0 ? -1 : entries[index] - 1;
        }

        private int index(int x, int y, int z) {
            int dx = x - area.minX();
            int dy = y - area.minY();
            int dz = z - area.minZ();
            if (entries.length == 0 || dx < 0 || dy < 0 || dz < 0 || dx >= sizeX || dy >= sizeY || dz >= sizeZ)
                return -1;
            return (dy * sizeZ + dz) * sizeX + dx;
        }

        private boolean free(int x, int y, int z) {
            int index = index(x, y, z);
            return index >= 0 && entries[index] == 0 && area.contains(x, y, z);
        }
    }

    private VeinPlanner() {
    }

    /** Whether any of these blocks comes in veins. */
    public static boolean hasVeins(List<BlockEntry> entries) {
        return entries.stream().anyMatch(entry -> entry.vein() != null);
    }

    /**
     * The entries that fill what's left between the veins: those without a {@code vein}. If all have one, the most
     * common block: something has to be there.
     */
    public static Set<Integer> between(List<BlockEntry> entries) {
        Set<Integer> between = new HashSet<>();
        int heaviest = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).vein() == null)
                between.add(i);
            if (entries.get(i).weight() > entries.get(heaviest).weight())
                heaviest = i;
        }
        return between.isEmpty() ? Set.of(heaviest) : between;
    }

    public static Layout plan(List<BlockEntry> entries, Area area, long seed) {
        Layout layout = new Layout(area);
        if (layout.entries.length == 0 || area.size() == 0 || entries.size() >= Short.MAX_VALUE)
            return layout;
        SplittableRandom random = new SplittableRandom(seed);
        double total = entries.stream().mapToDouble(BlockEntry::weight).sum();
        Set<Integer> between = between(entries);
        List<Integer> veins = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++)
            if (!between.contains(i))
                veins.add(i);
        // Small veins first: big ones can still grow around them
        veins.sort(Comparator.comparingInt(i -> entries.get(i).vein().max()));
        for (int entry : veins) {
            double exact = area.size() * (entries.get(entry).weight() / total);
            long left = (long) exact;
            if (random.nextDouble() < exact - left)
                left++;
            VeinSize sizes = entries.get(entry).vein();
            while (left > 0) {
                int size = sizes.roll(random);
                // The last vein is more than what's left: a chance for a whole one, so it evens out over the resets
                if (size > left && random.nextDouble() >= (double) left / size)
                    break;
                int[] start = freeSpot(layout, random);
                if (start == null)
                    return layout;
                left -= grow(layout, start, size, entry, random);
            }
        }
        return layout;
    }

    private static int @Nullable [] freeSpot(Layout layout, SplittableRandom random) {
        Area area = layout.area;
        for (int i = 0; i < TRIES; i++) {
            int x = area.minX() + random.nextInt(layout.sizeX);
            int y = area.minY() + random.nextInt(layout.sizeY);
            int z = area.minZ() + random.nextInt(layout.sizeZ);
            if (layout.free(x, y, z))
                return new int[] {x, y, z};
        }
        return null;
    }

    /**
     * Grows a vein from a spot, each time by a random free neighbor of it, which gives uneven blobs.
     *
     * @return how many blocks it got; fewer than {@code size} if there's no more room
     */
    private static int grow(Layout layout, int[] start, int size, int entry, SplittableRandom random) {
        List<int[]> edge = new ArrayList<>();
        edge.add(start);
        int placed = 0;
        while (placed < size && !edge.isEmpty()) {
            int pick = random.nextInt(edge.size());
            int[] at = edge.get(pick);
            int[] last = edge.removeLast();
            if (pick < edge.size())
                edge.set(pick, last);
            if (!layout.free(at[0], at[1], at[2]))
                continue; // on the edge twice
            layout.entries[layout.index(at[0], at[1], at[2])] = (short) (entry + 1);
            placed++;
            for (int axis = 0; axis < 3; axis++) {
                for (int step = -1; step <= 1; step += 2) {
                    int[] next = at.clone();
                    next[axis] += step;
                    if (layout.free(next[0], next[1], next[2]))
                        edge.add(next);
                }
            }
        }
        return placed;
    }
}
