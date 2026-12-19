package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * "Fill region X with this content."
 *
 * @param region  name of a region of the same mine
 * @param chance  0-100: how often the step runs (100 = every reset); the weight when steps roll {@code weighted}
 * @param refill  which blocks of the region get refilled
 * @param regenerate      this step's own {@code regenerate} (null: the mine's)
 * @param regenerateBlock this step's own {@code regenerate-block} (null: the mine's)
 * @param regeneratePlaceholder this step's own {@code regenerate-placeholder} (null: the mine's)
 */
public record Step(String region, Content content, double chance, Refill refill, Triggers triggers,
        @org.jetbrains.annotations.Nullable Regenerate regenerate,
        @org.jetbrains.annotations.Nullable Regenerate.Block regenerateBlock,
        @org.jetbrains.annotations.Nullable String regeneratePlaceholder) {

    public static final double DEFAULT_CHANCE = 100;

    public enum Refill {
        /** Every block of the region. */
        ALL,
        /** Only air: refills mined-out spots, keeps what's still there. */
        AIR
    }

    public Step {
        Objects.requireNonNull(region);
        Objects.requireNonNull(content);
        Objects.requireNonNull(refill);
        Objects.requireNonNull(triggers);
    }

    public Step(String region, Content content, double chance, Refill refill, Triggers triggers) {
        this(region, content, chance, refill, triggers, null, null, null);
    }

    public Step(String region, Content content, double chance, Triggers triggers) {
        this(region, content, chance, Refill.ALL, triggers, null, null, null);
    }

    public Step withContent(Content content) {
        return new Step(region, content, chance, refill, triggers, regenerate, regenerateBlock, regeneratePlaceholder);
    }

    public Step withRegion(String region) {
        return new Step(region, content, chance, refill, triggers, regenerate, regenerateBlock, regeneratePlaceholder);
    }

    public Step withChance(double chance) {
        return new Step(region, content, chance, refill, triggers, regenerate, regenerateBlock, regeneratePlaceholder);
    }

    public Step withTriggers(Triggers triggers) {
        return new Step(region, content, chance, refill, triggers, regenerate, regenerateBlock, regeneratePlaceholder);
    }

    public Step withRefill(Refill refill) {
        return new Step(region, content, chance, refill, triggers, regenerate, regenerateBlock, regeneratePlaceholder);
    }

    public Step withRegenerate(@org.jetbrains.annotations.Nullable Regenerate regenerate,
            @org.jetbrains.annotations.Nullable Regenerate.Block regenerateBlock,
            @org.jetbrains.annotations.Nullable String regeneratePlaceholder) {
        return new Step(region, content, chance, refill, triggers, regenerate, regenerateBlock, regeneratePlaceholder);
    }

    /** What a step places. */
    public sealed interface Content {
    }

    /** A list of blocks with relative chances. Editable in the GUI; entries can have their own triggers. */
    public record Blocks(List<BlockEntry> entries) implements Content {
        public Blocks {
            entries = Collections2.copy(entries);
        }

        /** Index of the entry for {@code block} (case ignored), or -1. */
        public int indexOf(String block) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).block().equalsIgnoreCase(block))
                    return i;
            }
            return -1;
        }

        /** Sets a block's weight, keeping its rules and drops; adds the block if it isn't in the list. */
        public Blocks withWeight(String block, double weight) {
            java.util.List<BlockEntry> copy = new java.util.ArrayList<>(entries);
            int index = indexOf(block);
            if (index >= 0)
                copy.set(index, copy.get(index).withWeight(weight));
            else
                copy.add(new BlockEntry(block, weight, Triggers.NONE));
            return new Blocks(copy);
        }

        /** Changes an entry's block (a state, the NBT, ...), keeping its weight, drops, rules and the rest. */
        public Blocks withBlockChanged(String block, String changed) {
            java.util.List<BlockEntry> copy = new java.util.ArrayList<>(entries);
            int index = indexOf(block);
            if (index >= 0)
                copy.set(index, copy.get(index).withBlock(changed));
            return new Blocks(copy);
        }

        public Blocks without(String block) {
            java.util.List<BlockEntry> copy = new java.util.ArrayList<>(entries);
            copy.removeIf(entry -> entry.block().equalsIgnoreCase(block));
            return new Blocks(copy);
        }

        public double totalWeight() {
            return entries.stream().mapToDouble(BlockEntry::weight).sum();
        }
    }

    /** Any WorldEdit pattern, passed to WorldEdit as is. */
    public record Pattern(String pattern) implements Content {
        public Pattern {
            Objects.requireNonNull(pattern);
        }
    }

    /** For schematic regions: the schematic itself is the content. */
    public record Schematic() implements Content {
    }
}
