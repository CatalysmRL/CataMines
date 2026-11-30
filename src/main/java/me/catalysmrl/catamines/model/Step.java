package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * "Fill region X with this content."
 *
 * @param region  name of a region of the same mine
 * @param chance  0-100, only used when steps roll {@code each}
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
