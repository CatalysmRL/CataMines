package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A mine as described in its file (see {@code docs/mine-format.md}). Pure data: no Bukkit or WorldEdit types,
 * so it can be loaded, validated and saved without a server.
 *
 * @param regions  named shapes, in file order
 * @param variants named reset outcomes, in file order
 * @param icon     the item shown for it in the menus (/give syntax or @library-item), or null for one picked from
 *                 its blocks
 * @param holograms floating texts at the mine
 */
public record MineDefinition(
        String name,
        String displayName,
        Map<String, RegionDefinition> regions,
        Map<String, Variant> variants,
        RollMode variantsRoll,
        ResetConditions reset,
        Triggers triggers,
        MineSettings settings,
        @Nullable String icon,
        List<Hologram> holograms) {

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
        holograms = List.copyOf(holograms);
    }

    /** Without an own icon: the menus pick one from the blocks. */
    public MineDefinition(String name, String displayName, Map<String, RegionDefinition> regions,
            Map<String, Variant> variants, RollMode variantsRoll, ResetConditions reset, Triggers triggers,
            MineSettings settings) {
        this(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, null, List.of());
    }

    public MineDefinition withIcon(@Nullable String icon) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withName(String name) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withDisplayName(String displayName) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    /** Adds or replaces a region (keeping its position in the file). */
    public MineDefinition withRegion(String regionName, RegionDefinition region) {
        java.util.LinkedHashMap<String, RegionDefinition> copy = new java.util.LinkedHashMap<>(regions);
        copy.put(regionName, region);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    /** Adds or replaces a variant (keeping its position in the file). */
    public MineDefinition withVariant(String variantName, Variant variant) {
        java.util.LinkedHashMap<String, Variant> copy = new java.util.LinkedHashMap<>(variants);
        copy.put(variantName, variant);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    /** Renames a variant, keeping its position in the file. */
    public MineDefinition withVariantRenamed(String from, String to) {
        java.util.LinkedHashMap<String, Variant> copy = new java.util.LinkedHashMap<>();
        variants.forEach((variantName, variant) -> copy.put(variantName.equals(from) ? to : variantName, variant));
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withoutRegion(String regionName) {
        java.util.LinkedHashMap<String, RegionDefinition> copy = new java.util.LinkedHashMap<>(regions);
        copy.remove(regionName);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withoutVariant(String variantName) {
        java.util.LinkedHashMap<String, Variant> copy = new java.util.LinkedHashMap<>(variants);
        copy.remove(variantName);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withReset(ResetConditions reset) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withSettings(MineSettings settings) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withVariantsRoll(RollMode variantsRoll) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withTriggers(Triggers triggers) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }

    public MineDefinition withHolograms(List<Hologram> holograms) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms);
    }
}
