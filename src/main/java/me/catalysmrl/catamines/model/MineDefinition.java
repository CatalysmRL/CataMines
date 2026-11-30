package me.catalysmrl.catamines.model;

import java.util.Map;
import java.util.Objects;

/**
 * A mine as described in its file (see {@code docs/mine-format.md}). Pure data: no Bukkit or WorldEdit types,
 * so it can be loaded, validated and saved without a server.
 *
 * @param regions  named shapes, in file order
 * @param variants named reset outcomes, in file order
 * @param flags    mine settings, not interpreted yet
 */
public record MineDefinition(
        String name,
        String displayName,
        Map<String, RegionDefinition> regions,
        Map<String, Variant> variants,
        RollMode variantsRoll,
        ResetConditions reset,
        Triggers triggers,
        Map<String, Object> flags) {

    public static final int FORMAT_VERSION = 1;

    public MineDefinition {
        Objects.requireNonNull(name);
        Objects.requireNonNull(displayName);
        regions = Collections2.orderedCopy(regions);
        variants = Collections2.orderedCopy(variants);
        Objects.requireNonNull(variantsRoll);
        Objects.requireNonNull(reset);
        Objects.requireNonNull(triggers);
        flags = Collections2.orderedCopy(flags);
    }

    public MineDefinition withName(String name) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, flags);
    }

    public MineDefinition withDisplayName(String displayName) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, flags);
    }

    /** Adds or replaces a region (keeping its position in the file). */
    public MineDefinition withRegion(String regionName, RegionDefinition region) {
        java.util.LinkedHashMap<String, RegionDefinition> copy = new java.util.LinkedHashMap<>(regions);
        copy.put(regionName, region);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, flags);
    }

    /** Adds or replaces a variant (keeping its position in the file). */
    public MineDefinition withVariant(String variantName, Variant variant) {
        java.util.LinkedHashMap<String, Variant> copy = new java.util.LinkedHashMap<>(variants);
        copy.put(variantName, variant);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, flags);
    }

    public MineDefinition withReset(ResetConditions reset) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, flags);
    }
}
