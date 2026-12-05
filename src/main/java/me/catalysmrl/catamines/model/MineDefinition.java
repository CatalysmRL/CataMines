package me.catalysmrl.catamines.model;

import java.util.Map;
import java.util.Objects;

/**
 * A mine as described in its file (see {@code docs/mine-format.md}). Pure data: no Bukkit or WorldEdit types,
 * so it can be loaded, validated and saved without a server.
 *
 * @param regions  named shapes, in file order
 * @param variants named reset outcomes, in file order
 */
public record MineDefinition(
        String name,
        String displayName,
        Map<String, RegionDefinition> regions,
        Map<String, Variant> variants,
        RollMode variantsRoll,
        ResetConditions reset,
        Triggers triggers,
        MineSettings settings) {

    public static final int FORMAT_VERSION = 1;

    public MineDefinition {
        Objects.requireNonNull(name);
        Objects.requireNonNull(displayName);
        regions = Collections2.orderedCopy(regions);
        variants = Collections2.orderedCopy(variants);
        Objects.requireNonNull(variantsRoll);
        Objects.requireNonNull(reset);
        Objects.requireNonNull(triggers);
        Objects.requireNonNull(settings);
    }

    public MineDefinition withName(String name) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withDisplayName(String displayName) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings);
    }

    /** Adds or replaces a region (keeping its position in the file). */
    public MineDefinition withRegion(String regionName, RegionDefinition region) {
        java.util.LinkedHashMap<String, RegionDefinition> copy = new java.util.LinkedHashMap<>(regions);
        copy.put(regionName, region);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, settings);
    }

    /** Adds or replaces a variant (keeping its position in the file). */
    public MineDefinition withVariant(String variantName, Variant variant) {
        java.util.LinkedHashMap<String, Variant> copy = new java.util.LinkedHashMap<>(variants);
        copy.put(variantName, variant);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withoutRegion(String regionName) {
        java.util.LinkedHashMap<String, RegionDefinition> copy = new java.util.LinkedHashMap<>(regions);
        copy.remove(regionName);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withoutVariant(String variantName) {
        java.util.LinkedHashMap<String, Variant> copy = new java.util.LinkedHashMap<>(variants);
        copy.remove(variantName);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withReset(ResetConditions reset) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withSettings(MineSettings settings) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withVariantsRoll(RollMode variantsRoll) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings);
    }

    public MineDefinition withTriggers(Triggers triggers) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings);
    }
}
