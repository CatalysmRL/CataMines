package me.catalysmrl.catamines.reset;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.function.mask.AbstractMask;
import com.sk89q.worldedit.function.mask.ExistingBlockMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.Mask2D;
import com.sk89q.worldedit.function.mask.MaskIntersection;
import com.sk89q.worldedit.function.mask.Masks;
import com.sk89q.worldedit.function.mask.RegionMask;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import me.catalysmrl.catamines.model.MineSettings.ResetStyle;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A reset that fills the mine a piece at a time ({@code settings.reset-style}): layer after layer from one side, in shells
 * from the middle out (or the outside in), or block by block in random order. Every piece goes through all steps in order, so later steps still overwrite earlier
 * ones. Splitting the work into {@link Window}s and filling one is here; the timing is in {@link MineResetter}.
 */
final class StyledFill {

    /**
     * The part of the mine one tick fills: positions whose coordinate on {@code axis} is in {@code [min, max]}, (for
     * {@link ResetStyle#RANDOM}) whose rank is in {@code [from, to)}, or (for the shell styles, axis {@code 's'})
     * whose distance from the middle is in {@code [from, to)}. Distances are doubled, like {@code mid}: the sum of the
     * mine's lowest and highest corner, so a middle between two blocks stays a whole number.
     */
    record Window(char axis, int min, int max, double from, double to, long seed, @Nullable BlockVector3 mid) {

        boolean random() {
            return axis == 'r';
        }

        boolean shell() {
            return axis == 's';
        }

        /** Whether it isn't a box, so filling it needs its mask. */
        boolean masked() {
            return random() || shell();
        }

        /** A position's distance from the middle of the mine, doubled. */
        static double distance(BlockVector3 position, BlockVector3 mid) {
            long dx = 2L * position.x() - mid.x();
            long dy = 2L * position.y() - mid.y();
            long dz = 2L * position.z() - mid.z();
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        boolean contains(BlockVector3 position) {
            if (random()) {
                double rank = rank(position, seed);
                return rank >= from && rank < to;
            }
            if (shell()) {
                double distance = distance(position, mid);
                return distance >= from && distance < to;
            }
            int value = axis == 'x' ? position.x() : axis == 'y' ? position.y() : position.z();
            return value >= min && value <= max;
        }

        /** {@code box} cut down to this window, or null if they don't meet. */
        @Nullable CuboidRegion clamp(CuboidRegion box) {
            if (random())
                return box;
            BlockVector3 lo = box.getMinimumPoint();
            BlockVector3 hi = box.getMaximumPoint();
            if (shell()) {
                if (Double.isInfinite(to))
                    return box;
                // The cube around the shell's outer sphere
                int reach = (int) Math.ceil(to);
                BlockVector3 a = lo.getMaximum(BlockVector3.at(Math.floorDiv(mid.x() - reach, 2),
                        Math.floorDiv(mid.y() - reach, 2), Math.floorDiv(mid.z() - reach, 2)));
                BlockVector3 b = hi.getMinimum(BlockVector3.at(Math.floorDiv(mid.x() + reach + 1, 2),
                        Math.floorDiv(mid.y() + reach + 1, 2), Math.floorDiv(mid.z() + reach + 1, 2)));
                if (a.x() > b.x() || a.y() > b.y() || a.z() > b.z())
                    return null;
                return new CuboidRegion(box.getWorld(), a, b);
            }
            int a = Math.max(min, axis == 'x' ? lo.x() : axis == 'y' ? lo.y() : lo.z());
            int b = Math.min(max, axis == 'x' ? hi.x() : axis == 'y' ? hi.y() : hi.z());
            if (a > b)
                return null;
            return new CuboidRegion(box.getWorld(),
                    BlockVector3.at(axis == 'x' ? a : lo.x(), axis == 'y' ? a : lo.y(), axis == 'z' ? a : lo.z()),
                    BlockVector3.at(axis == 'x' ? b : hi.x(), axis == 'y' ? b : hi.y(), axis == 'z' ? b : hi.z()));
        }

        Mask mask() {
            return new WindowMask(this);
        }
    }

    /** Lets through the positions of a window. Immutable, so FAWE's threads can share it. */
    private static final class WindowMask extends AbstractMask {

        private final Window window;

        WindowMask(Window window) {
            this.window = window;
        }

        @Override
        public boolean test(BlockVector3 vector) {
            return window.contains(vector);
        }

        @Override
        public @Nullable Mask2D toMask2D() {
            return null;
        }

        /**
         * FAWE's masks have {@code copy()} (one per thread), WorldEdit's don't, so this can't be an {@code @Override}.
         * Without it, FAWE fails with an AbstractMethodError.
         */
        public Mask copy() {
            return this;
        }
    }

    private final List<CompiledMine.CompiledStep> steps;
    private final ResetStyle style;
    private final int ticks;
    private final long seed;
    /** The mine's extent on the axis the layers go along. */
    private final int low;
    private final int high;
    /** The sum of the mine's lowest and highest corner (its middle, doubled), and its farthest block from there. */
    private final BlockVector3 mid;
    private final double radius;

    /**
     * @param ticks how long the reset takes. It's filled every {@link #period()} ticks: FAWE sends every chunk a
     *              piece changed to the players again, and a layer or random share touches all of the mine's chunks.
     */
    StyledFill(List<CompiledMine.CompiledStep> steps, ResetStyle style, int ticks, long seed) {
        this.steps = steps;
        this.style = style;
        this.ticks = Math.max(1, ticks / period(style));
        this.seed = seed;
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        BlockVector3 corner1 = null;
        BlockVector3 corner2 = null;
        for (CompiledMine.CompiledStep step : steps) {
            if (!step.places())
                continue;
            BlockVector3 min = step.region().region().getMinimumPoint();
            BlockVector3 max = step.region().region().getMaximumPoint();
            lo = Math.min(lo, coordinate(min));
            hi = Math.max(hi, coordinate(max));
            corner1 = corner1 == null ? min : corner1.getMinimum(min);
            corner2 = corner2 == null ? max : corner2.getMaximum(max);
        }
        this.mid = corner1 == null ? BlockVector3.ZERO : corner1.add(corner2);
        this.radius = corner1 == null ? 0 : Window.distance(corner2, mid);
        this.low = lo == Integer.MAX_VALUE ? 0 : lo;
        this.high = hi == Integer.MIN_VALUE ? -1 : hi;
    }

    /** How many pieces it's filled in. */
    int ticks() {
        return ticks;
    }

    /** Ticks between two pieces: 5 per second at random, 10 for layers. */
    int period() {
        return period(style);
    }

    private static int period(ResetStyle style) {
        return style == ResetStyle.RANDOM ? 4 : 2;
    }

    ResetStyle style() {
        return style;
    }

    private char axis() {
        return switch (style) {
            case RISING, FALLING -> 'y';
            case FROM_EAST, FROM_WEST -> 'x';
            case FROM_NORTH, FROM_SOUTH -> 'z';
            case OUTWARD, INWARD -> 's';
            default -> 'r';
        };
    }

    private int coordinate(BlockVector3 position) {
        return switch (axis()) {
            case 'x' -> position.x();
            case 'y' -> position.y();
            case 'z' -> position.z();
            default -> 0;
        };
    }

    /** What tick {@code tick} (0 to {@link #ticks()} - 1) fills; null if nothing (fewer layers than ticks). */
    @Nullable Window window(int tick) {
        if (axis() == 'r')
            return new Window('r', 0, 0, tick / (double) ticks, (tick + 1) / (double) ticks, seed, null);
        if (axis() == 's') {
            // Outward fills the middle shell first, inward the outermost one, which reaches out to the corners
            int shell = style == ResetStyle.OUTWARD ? tick : ticks - 1 - tick;
            double from = shell == 0 ? Double.NEGATIVE_INFINITY : shell * radius / ticks;
            double to = shell == ticks - 1 ? Double.POSITIVE_INFINITY : (shell + 1) * radius / ticks;
            return new Window('s', 0, 0, from, to, seed, mid);
        }
        int layers = high - low + 1;
        int first = (int) ((long) tick * layers / ticks);
        int last = (int) ((long) (tick + 1) * layers / ticks) - 1;
        if (last < first)
            return null;
        // Rising, from the north (-z) and from the west (-x) start at the low end
        boolean fromLow = style == ResetStyle.RISING || style == ResetStyle.FROM_NORTH || style == ResetStyle.FROM_WEST;
        int a = fromLow ? low + first : high - last;
        int b = fromLow ? low + last : high - first;
        return new Window(axis(), a, b, 0, 0, seed, null);
    }

    /** Fills {@code window} of every step, in order. */
    void fill(Window window) throws WorldEditException {
        for (CompiledMine.CompiledStep step : steps) {
            CompiledMine.CompiledRegion region = step.region();
            if (!step.places())
                continue;
            try (EditSession session = WorldEdit.getInstance().newEditSessionBuilder()
                    .world(region.world()).maxBlocks(-1).build()) {
                if (step.paste() && region.schematic() != null) {
                    session.setMask(window.mask());
                    MineResetter.paste(session, region);
                } else if (step.pattern() != null && region.shape() != null) {
                    List<BlockVector3> positions = new ArrayList<>();
                    for (BlockVector3 position : region.shape())
                        if (window.contains(position))
                            positions.add(position);
                    MineResetter.fillShape(session, step, positions);
                } else if (step.pattern() != null) {
                    Region whole = region.region();
                    CuboidRegion area = window.clamp(new CuboidRegion(region.world(), whole.getMinimumPoint(),
                            whole.getMaximumPoint()));
                    if (area == null)
                        continue;
                    Mask mask = whole instanceof CuboidRegion ? null : new RegionMask(whole);
                    if (window.masked())
                        mask = mask == null ? window.mask() : new MaskIntersection(mask, window.mask());
                    if (step.refill() == Step.Refill.AIR) {
                        Mask air = Masks.negate(new ExistingBlockMask(session));
                        mask = mask == null ? air : new MaskIntersection(mask, air);
                    }
                    if (mask == null)
                        session.setBlocks((Region) area, step.pattern());
                    else
                        session.replaceBlocks(area, mask, step.pattern());
                }
            }
        }
    }

    /** A position's place in the random order, 0 (first) to 1, the same for the whole reset. */
    static double rank(BlockVector3 position, long seed) {
        long h = seed ^ (position.x() * 0x9E3779B97F4A7C15L) ^ (position.y() * 0xC2B2AE3D27D4EB4FL)
                ^ (position.z() * 0x165667B19E3779F9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
