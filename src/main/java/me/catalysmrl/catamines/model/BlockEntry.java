package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * One block in a step's block list.
 *
 * @param block   WorldEdit block input incl. states and NBT, kept exactly as written
 * @param weight  relative weight within the step (how common it is compared to the other blocks)
 * @param drops   custom drops when the block is broken
 * @param matchBy  how a broken block is recognized as this entry
 * @param hardness how long one hit takes compared to normal: 2 = twice as long, 0.5 = half
 * @param hits     how many times the block must be mined before it breaks
 * @param xp       the experience it drops; null = the mine's {@code xp} setting
 * @param glow     a glowing outline on the blocks of this entry, seen through walls; null for none
 */
public record BlockEntry(String block, double weight, Triggers triggers, Drops drops, MatchBy matchBy,
        double hardness, int hits, @Nullable Xp xp, @Nullable Glow glow, @Nullable VeinSize vein) {

    public static final double DEFAULT_HARDNESS = 1;
    public static final int DEFAULT_HITS = 1;

    public BlockEntry(String block, double weight, Triggers triggers, Drops drops, MatchBy matchBy,
            double hardness, int hits, @Nullable Xp xp) {
        this(block, weight, triggers, drops, matchBy, hardness, hits, xp, null, null);
    }

    /**
     * A glowing outline on the blocks of an entry.
     *
     * @param color  {@code true} (white) or a color
     * @param range  how close players must be to see it, in blocks; null for the mine's {@code glow-range}
     * @param inMine only players inside the mine see it; null for the mine's {@code glow-in-mine}
     */
    public record Glow(String color, @Nullable Double range, @Nullable Boolean inMine) {
        public Glow {
            Objects.requireNonNull(color);
        }
    }

    /** How a broken block is recognized as an entry (for its rules, drops and the blocks-left count). */
    public enum MatchBy {
        /** By block type only: redstone ore stays redstone ore when it lights up. */
        TYPE,
        /** By type and the block states written in the entry; states not written there don't matter. */
        STATES,
        /** Like {@link #STATES}, and the NBT written in the entry must be on the block (more may be). */
        NBT
    }

    public BlockEntry {
        Objects.requireNonNull(block);
        Objects.requireNonNull(triggers);
        Objects.requireNonNull(drops);
        Objects.requireNonNull(matchBy);
    }

    public BlockEntry(String block, double weight, Triggers triggers, Drops drops, MatchBy matchBy) {
        this(block, weight, triggers, drops, matchBy, DEFAULT_HARDNESS, DEFAULT_HITS, null, null, null);
    }

    public BlockEntry(String block, double weight, Triggers triggers, Drops drops) {
        this(block, weight, triggers, drops, MatchBy.TYPE);
    }

    public BlockEntry(String block, double weight, Triggers triggers) {
        this(block, weight, triggers, Drops.NONE);
    }

    public BlockEntry withBlock(String block) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withWeight(double weight) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withDrops(Drops drops) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withTriggers(Triggers triggers) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withMatchBy(MatchBy matchBy) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withHardness(double hardness) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withHits(int hits) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withXp(@Nullable Xp xp) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withGlow(@Nullable Glow glow) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    public BlockEntry withVein(@Nullable VeinSize vein) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }
}
