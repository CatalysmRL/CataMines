package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * "Fill region X with this content."
 *
 * @param region  name of a region of the same mine
 * @param chance  0-100: how often the step runs (100 = every reset); the weight when steps roll {@code weighted}
 * @param replace which blocks of the region get replaced
 */
public record Step(String region, Content content, double chance, Replace replace, Triggers triggers) {

    public static final double DEFAULT_CHANCE = 100;

    public enum Replace {
        /** Every block of the region. */
        ALL,
        /** Only air: refills mined-out spots, keeps what's still there. */
        AIR
    }

    public Step {
        Objects.requireNonNull(region);
        Objects.requireNonNull(content);
        Objects.requireNonNull(replace);
        Objects.requireNonNull(triggers);
    }

    public Step(String region, Content content, double chance, Triggers triggers) {
        this(region, content, chance, Replace.ALL, triggers);
    }

    public Step withContent(Content content) {
        return new Step(region, content, chance, replace, triggers);
    }

    public Step withRegion(String region) {
        return new Step(region, content, chance, replace, triggers);
    }

    public Step withChance(double chance) {
        return new Step(region, content, chance, replace, triggers);
    }

    public Step withTriggers(Triggers triggers) {
        return new Step(region, content, chance, replace, triggers);
    }

    public Step withReplace(Replace replace) {
        return new Step(region, content, chance, replace, triggers);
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

        /** Sets a block's chance, keeping its rules and drops; adds the block if it isn't in the list. */
        public Blocks withChance(String block, double chance) {
            java.util.List<BlockEntry> copy = new java.util.ArrayList<>(entries);
            int index = indexOf(block);
            if (index >= 0)
                copy.set(index, copy.get(index).withChance(chance));
            else
                copy.add(new BlockEntry(block, chance, Triggers.NONE));
            return new Blocks(copy);
        }

        /** Changes an entry's block (a state, the NBT, ...), keeping its chance, drops, rules and the rest. */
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

        public double totalChance() {
            return entries.stream().mapToDouble(BlockEntry::chance).sum();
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
