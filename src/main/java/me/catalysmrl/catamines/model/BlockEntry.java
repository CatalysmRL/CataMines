package me.catalysmrl.catamines.model;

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
 */
public record BlockEntry(String block, double weight, Triggers triggers, Drops drops, MatchBy matchBy,
        double hardness, int hits) {

    public static final double DEFAULT_HARDNESS = 1;
    public static final int DEFAULT_HITS = 1;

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
        this(block, weight, triggers, drops, matchBy, DEFAULT_HARDNESS, DEFAULT_HITS);
    }

    public BlockEntry(String block, double weight, Triggers triggers, Drops drops) {
        this(block, weight, triggers, drops, MatchBy.TYPE);
    }

    public BlockEntry(String block, double weight, Triggers triggers) {
        this(block, weight, triggers, Drops.NONE);
    }

    public BlockEntry withBlock(String block) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }

    public BlockEntry withWeight(double weight) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }

    public BlockEntry withDrops(Drops drops) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }

    public BlockEntry withTriggers(Triggers triggers) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }

    public BlockEntry withMatchBy(MatchBy matchBy) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }

    public BlockEntry withHardness(double hardness) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }

    public BlockEntry withHits(int hits) {
        return new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits);
    }
}
