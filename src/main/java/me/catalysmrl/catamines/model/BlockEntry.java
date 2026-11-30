package me.catalysmrl.catamines.model;

import java.util.Objects;

/**
 * One block in a step's block list.
 *
 * @param block  WorldEdit block input incl. states and NBT, kept exactly as written
 * @param chance relative weight within the step
 */
public record BlockEntry(String block, double chance, Triggers triggers) {

    public BlockEntry {
        Objects.requireNonNull(block);
        Objects.requireNonNull(triggers);
    }
}
