package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * "Fill region X with this content."
 *
 * @param region  name of a region of the same mine
 * @param chance  0-100, only used when steps roll {@code each}
 */
public record Step(String region, Content content, double chance, Triggers triggers) {

    public static final double DEFAULT_CHANCE = 100;

    public Step {
        Objects.requireNonNull(region);
        Objects.requireNonNull(content);
        Objects.requireNonNull(triggers);
    }

    public Step withContent(Content content) {
        return new Step(region, content, chance, triggers);
    }

    /** What a step places. */
    public sealed interface Content {
    }

    /** A list of blocks with relative chances. Editable in the GUI; entries can have their own triggers. */
    public record Blocks(List<BlockEntry> entries) implements Content {
        public Blocks {
            entries = Collections2.copy(entries);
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
