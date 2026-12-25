package me.catalysmrl.catamines.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/**
 * Where a mine's glowing blocks are (in one world), and which of them to load for a player: the nearest ones.
 * <p>
 * Made for many blocks: they're kept in cells of 16x16x16 blocks, four bytes each, and a search goes through the cells
 * from near to far and stops as soon as nothing nearer can come. Each block has a kind, a small number that stands for
 * how it glows; what the kinds mean is up to the caller.
 */
public final class GlowSpots {

    /** A block that is loaded stays until it's this many blocks too far, so it doesn't come and go at the edge. */
    static final double SLACK = 2;

    /** Blocks in range first, then near to far. */
    private static final Comparator<Spot> ORDER = Comparator.comparing(Spot::early)
            .thenComparingDouble(Spot::distanceSquared);

    /**
     * @param distanceSquared from its middle to the place the search was for
     * @param early           not in range yet, only loaded early
     */
    public record Spot(int x, int y, int z, int kind, double distanceSquared, boolean early) {
    }

    /** The glowing blocks of one cell, sorted by their place in it. */
    private static final class Cell {
        final int x;
        final int y;
        final int z;
        short[] places = new short[8];
        short[] kinds = new short[8];
        int size;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        int find(short place) {
            return Arrays.binarySearch(places, 0, size, place);
        }

        void insert(int index, short place, short kind) {
            if (size == places.length) {
                places = Arrays.copyOf(places, size * 2);
                kinds = Arrays.copyOf(kinds, size * 2);
            }
            System.arraycopy(places, index, places, index + 1, size - index);
            System.arraycopy(kinds, index, kinds, index + 1, size - index);
            places[index] = place;
            kinds[index] = kind;
            size++;
        }

        void delete(int index) {
            size--;
            System.arraycopy(places, index + 1, places, index, size - index);
            System.arraycopy(kinds, index + 1, kinds, index, size - index);
        }

        /** The squared distance to the nearest point of the cell, 0 inside it. */
        double distanceSquared(double toX, double toY, double toZ) {
            return square(outside(toX, x << 4)) + square(outside(toY, y << 4)) + square(outside(toZ, z << 4));
        }

        private static double outside(double value, int min) {
            return Math.max(0, Math.max(min - value, value - (min + 16)));
        }
    }

    private record Near(Cell cell, double distanceSquared) {
    }

    private final Map<Long, Cell> cells = new HashMap<>();
    /** The box around all blocks there were so far. */
    private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
    private int size;

    public int size() {
        return size;
    }

    /**
     * @param kind 0 to {@link Short#MAX_VALUE}
     * @return false if there's one already
     */
    public boolean add(int x, int y, int z, int kind) {
        Cell cell = cells.computeIfAbsent(key(x >> 4, y >> 4, z >> 4), k -> new Cell(x >> 4, y >> 4, z >> 4));
        short place = place(x, y, z);
        int index = cell.find(place);
        if (index >= 0)
            return false;
        cell.insert(-index - 1, place, (short) kind);
        size++;
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        minZ = Math.min(minZ, z);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
        maxZ = Math.max(maxZ, z);
        return true;
    }

    /** Whether glowing blocks could be this close: a quick check of the box around them. */
    public boolean isNear(double x, double y, double z, double distance) {
        return size > 0 && x >= minX - distance && x <= maxX + 1 + distance && y >= minY - distance
                && y <= maxY + 1 + distance && z >= minZ - distance && z <= maxZ + 1 + distance;
    }

    /** The kind of the glowing block there, or -1 for none. */
    public int kind(int x, int y, int z) {
        Cell cell = cells.get(key(x >> 4, y >> 4, z >> 4));
        int index = cell == null ? -1 : cell.find(place(x, y, z));
        return index < 0 ? -1 : cell.kinds[index];
    }

    /** @return whether there was one */
    public boolean remove(int x, int y, int z) {
        long key = key(x >> 4, y >> 4, z >> 4);
        Cell cell = cells.get(key);
        int index = cell == null ? -1 : cell.find(place(x, y, z));
        if (index < 0)
            return false;
        cell.delete(index);
        if (cell.size == 0)
            cells.remove(key);
        size--;
        return true;
    }

    /** Forgets the blocks of a chunk. */
    public void removeChunk(int chunkX, int chunkZ) {
        cells.values().removeIf(cell -> {
            if (cell.x != chunkX || cell.z != chunkZ)
                return false;
            size -= cell.size;
            return true;
        });
    }

    /**
     * How close a block with this range must be to be loaded: a bit farther than it's seen, so it's there already when
     * a player comes in range.
     */
    public static double loadRange(double range) {
        return range + Math.clamp(range / 2, 6, 16);
    }

    /**
     * The blocks to load for someone at this place, at most {@code limit}: the nearest ones in range, then the nearest
     * ones that are almost in range ({@link #loadRange}).
     * <p>
     * Blocks that are loaded already are kept a little longer than new ones are added, so walking back and forth
     * doesn't switch the farthest ones on and off all the time.
     *
     * @param ranges how far each kind is seen, by its number; below 0 for kinds they don't see
     * @param loaded whether the block is loaded for them already
     */
    public List<Spot> visible(double x, double y, double z, double[] ranges, int limit, Predicate<Spot> loaded) {
        int margin = limit / 8;
        List<Spot> nearest = nearest(x, y, z, ranges, limit + margin, loaded);
        if (nearest.size() <= limit)
            return nearest;
        // The first ones for sure. For the last places, those that are loaded already go first
        List<Spot> visible = new ArrayList<>(nearest.subList(0, limit - margin));
        List<Spot> edge = new ArrayList<>(nearest.subList(limit - margin, nearest.size()));
        edge.sort(Comparator.comparing(Spot::early).thenComparing(spot -> !loaded.test(spot))); // else keeps the order
        visible.addAll(edge.subList(0, margin));
        return visible;
    }

    private List<Spot> nearest(double x, double y, double z, double[] ranges, int count, Predicate<Spot> loaded) {
        double farthest = Arrays.stream(ranges).max().orElse(-1);
        if (farthest < 0 || count <= 0)
            return List.of();
        double[] inRange = new double[ranges.length];
        double[] inLoadRange = new double[ranges.length];
        double[] inReach = new double[ranges.length];
        for (int i = 0; i < ranges.length; i++) {
            boolean theirs = ranges[i] >= 0;
            inRange[i] = theirs ? square(ranges[i]) : -1;
            inLoadRange[i] = theirs ? square(loadRange(ranges[i])) : -1;
            inReach[i] = theirs ? square(loadRange(ranges[i]) + SLACK) : -1;
        }
        List<Near> near = new ArrayList<>();
        for (Cell cell : cells.values()) {
            double distance = cell.distanceSquared(x, y, z);
            if (distance <= square(loadRange(farthest) + SLACK))
                near.add(new Near(cell, distance));
        }
        near.sort(Comparator.comparingDouble(Near::distanceSquared));

        // The best so far, the last of them on top
        PriorityQueue<Spot> found = new PriorityQueue<>(ORDER.reversed());
        for (Near next : near) {
            boolean full = found.size() == count;
            // Early ones still make room for farther blocks with a longer range
            if (full && !found.element().early() && next.distanceSquared() >= found.element().distanceSquared())
                break;
            Cell cell = next.cell();
            for (int i = 0; i < cell.size; i++) {
                int kind = cell.kinds[i];
                int blockX = (cell.x << 4) + (cell.places[i] >> 4 & 15);
                int blockY = (cell.y << 4) + (cell.places[i] >> 8 & 15);
                int blockZ = (cell.z << 4) + (cell.places[i] & 15);
                double distance = square(blockX + 0.5 - x) + square(blockY + 0.5 - y) + square(blockZ + 0.5 - z);
                if (distance > inReach[kind])
                    continue;
                Spot spot = new Spot(blockX, blockY, blockZ, kind, distance, distance > inRange[kind]);
                if (found.size() == count && ORDER.compare(spot, found.element()) >= 0)
                    continue;
                if (distance > inLoadRange[kind] && !loaded.test(spot))
                    continue;
                if (found.size() == count)
                    found.remove();
                found.add(spot);
            }
        }
        List<Spot> sorted = new ArrayList<>(found);
        sorted.sort(ORDER);
        return sorted;
    }

    private static double square(double value) {
        return value * value;
    }

    /** The place in its cell, 0 to 4095. */
    private static short place(int x, int y, int z) {
        return (short) ((y & 15) << 8 | (x & 15) << 4 | z & 15);
    }

    private static long key(int cellX, int cellY, int cellZ) {
        return (cellX & 0x3FFFFFL) << 42 | (cellZ & 0x3FFFFFL) << 20 | cellY & 0xFFFFFL;
    }
}
