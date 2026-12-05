package me.catalysmrl.catamines.model;

import java.util.Objects;

/**
 * One block in a step's block list.
 *
 * @param block  WorldEdit block input incl. states and NBT, kept exactly as written
 * @param chance relative weight within the step
 * @param drops  custom drops when the block is broken
 */
public record BlockEntry(String block, double chance, Triggers triggers, Drops drops) {

    public BlockEntry {
        Objects.requireNonNull(block);
        Objects.requireNonNull(triggers);
        Objects.requireNonNull(drops);
    }

    public BlockEntry(String block, double chance, Triggers triggers) {
        this(block, chance, triggers, Drops.NONE);
    }

    public BlockEntry withChance(double chance) {
        return new BlockEntry(block, chance, triggers, drops);
    }

    public BlockEntry withDrops(Drops drops) {
        return new BlockEntry(block, chance, triggers, drops);
    }

    public BlockEntry withTriggers(Triggers triggers) {
        return new BlockEntry(block, chance, triggers, drops);
    }
}
