package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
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
 * @param drops     extra drops of every block in the mine, on top of the blocks' own
 * @param blockSettings drops, rules, hits and the like for blocks that aren't in the step that placed them (from a
 *                  pattern, a schematic or a rule); their weight means nothing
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
        List<Hologram> holograms,
        Drops drops,
        List<BlockEntry> blockSettings) {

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
        Objects.requireNonNull(drops);
        blockSettings = List.copyOf(blockSettings);
    }

    /** Without an own icon: the menus pick one from the blocks. */
    public MineDefinition(String name, String displayName, Map<String, RegionDefinition> regions,
            Map<String, Variant> variants, RollMode variantsRoll, ResetConditions reset, Triggers triggers,
            MineSettings settings) {
        this(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, null, List.of());
    }

    public MineDefinition(String name, String displayName, Map<String, RegionDefinition> regions,
            Map<String, Variant> variants, RollMode variantsRoll, ResetConditions reset, Triggers triggers,
            MineSettings settings, @Nullable String icon, List<Hologram> holograms) {
        this(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon, holograms,
                Drops.NONE);
    }

    public MineDefinition(String name, String displayName, Map<String, RegionDefinition> regions,
            Map<String, Variant> variants, RollMode variantsRoll, ResetConditions reset, Triggers triggers,
            MineSettings settings, @Nullable String icon, List<Hologram> holograms, Drops drops) {
        this(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon, holograms, drops,
                List.of());
    }

    public MineDefinition withIcon(@Nullable String icon) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withName(String name) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withDisplayName(String displayName) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    /** Adds or replaces a region (keeping its position in the file). */
    public MineDefinition withRegion(String regionName, RegionDefinition region) {
        LinkedHashMap<String, RegionDefinition> copy = new LinkedHashMap<>(regions);
        copy.put(regionName, region);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    /** Adds or replaces a variant (keeping its position in the file). */
    public MineDefinition withVariant(String variantName, Variant variant) {
        LinkedHashMap<String, Variant> copy = new LinkedHashMap<>(variants);
        copy.put(variantName, variant);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    /** Renames a variant, keeping its position in the file, also where holograms name it. */
    public MineDefinition withVariantRenamed(String from, String to) {
        LinkedHashMap<String, Variant> copy = new LinkedHashMap<>();
        variants.forEach((variantName, variant) -> copy.put(variantName.equals(from) ? to : variantName, variant));
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms.stream().map(h -> h.withWhen(h.when().renamed(from, to))).toList(), drops, blockSettings);
    }

    /**
     * Renames a region, keeping its position in the file, with every step that fills it and every rule that names it
     * in {@code regions}.
     */
    public MineDefinition withRegionRenamed(String from, String to) {
        LinkedHashMap<String, RegionDefinition> regionsCopy = new LinkedHashMap<>();
        regions.forEach((regionName, region) -> regionsCopy.put(regionName.equals(from) ? to : regionName, region));
        LinkedHashMap<String, Variant> variantsCopy = new LinkedHashMap<>();
        variants.forEach((variantName, variant) -> variantsCopy.put(variantName, variant
                .withTriggers(variant.triggers().withRegionRenamed(from, to))
                .withSteps(variant.steps().stream()
                        .map(step -> step.region().equals(from) ? step.withRegion(to) : step).toList())));
        return new MineDefinition(name, displayName, regionsCopy, variantsCopy, variantsRoll, reset,
                triggers.withRegionRenamed(from, to), settings, icon, holograms, drops, blockSettings);
    }

    public MineDefinition withoutRegion(String regionName) {
        LinkedHashMap<String, RegionDefinition> copy = new LinkedHashMap<>(regions);
        copy.remove(regionName);
        return new MineDefinition(name, displayName, copy, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    /** With the variant one place earlier (-1) or later (1) in the file. */
    public MineDefinition withVariantMoved(String variantName, int by) {
        List<String> names = List.copyOf(variants.keySet());
        LinkedHashMap<String, Variant> copy = new LinkedHashMap<>();
        Collections2.moved(names, names.indexOf(variantName), by).forEach(n -> copy.put(n, variants.get(n)));
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    /** With the block one place earlier (-1) or later (1) in {@code block-settings:}. */
    public MineDefinition withBlockSettingMoved(String block, int by) {
        return withBlockSettings(Collections2.moved(blockSettings, blockSettingIndex(block), by));
    }

    /** Whether it's equal and has its variants in the same order ({@code equals} ignores the order). */
    public boolean sameAs(MineDefinition other) {
        return equals(other) && sameVariantOrder(other);
    }

    public boolean sameVariantOrder(MineDefinition other) {
        return List.copyOf(variants.keySet()).equals(List.copyOf(other.variants.keySet()));
    }

    public MineDefinition withoutVariant(String variantName) {
        LinkedHashMap<String, Variant> copy = new LinkedHashMap<>(variants);
        copy.remove(variantName);
        return new MineDefinition(name, displayName, regions, copy, variantsRoll, reset, triggers, settings, icon,
                holograms.stream().map(h -> h.withWhen(h.when().without(variantName))).toList(), drops, blockSettings);
    }

    public MineDefinition withReset(ResetConditions reset) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withSettings(MineSettings settings) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withVariantsRoll(RollMode variantsRoll) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withTriggers(Triggers triggers) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withHolograms(List<Hologram> holograms) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withDrops(Drops drops) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    public MineDefinition withBlockSettings(List<BlockEntry> blockSettings) {
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings, icon,
                holograms, drops, blockSettings);
    }

    /** The index of a block in {@code block-settings} (written the same, ignoring case), or -1. */
    public int blockSettingIndex(String block) {
        for (int i = 0; i < blockSettings.size(); i++) {
            if (blockSettings.get(i).block().equalsIgnoreCase(block))
                return i;
        }
        return -1;
    }
}
