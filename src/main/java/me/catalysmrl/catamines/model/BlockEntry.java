package me.catalysmrl.catamines.model;

import java.util.Objects;

/**
 * One block in a step's block list.
 *
 * @param block   WorldEdit block input incl. states and NBT, kept exactly as written
 * @param chance  relative weight within the step
 * @param drops   custom drops when the block is broken
 * @param matchBy how a broken block is recognized as this entry
 */
public record BlockEntry(String block, double chance, Triggers triggers, Drops drops, MatchBy matchBy) {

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

    public BlockEntry(String block, double chance, Triggers triggers, Drops drops) {
        this(block, chance, triggers, drops, MatchBy.TYPE);
    }

    public BlockEntry(String block, double chance, Triggers triggers) {
        this(block, chance, triggers, Drops.NONE);
    }

    public BlockEntry withChance(double chance) {
        return new BlockEntry(block, chance, triggers, drops, matchBy);
    }

    public BlockEntry withDrops(Drops drops) {
        return new BlockEntry(block, chance, triggers, drops, matchBy);
    }

    public BlockEntry withTriggers(Triggers triggers) {
        return new BlockEntry(block, chance, triggers, drops, matchBy);
    }

    public BlockEntry withMatchBy(MatchBy matchBy) {
        return new BlockEntry(block, chance, triggers, drops, matchBy);
    }
}
