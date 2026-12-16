package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Which features a server's mines use, for the bStats charts: names only, nothing about the mines themselves. */
public final class FeatureUsage {

    public static final String VARIANTS = "Variants";
    public static final String RULES = "Rules";
    public static final String DROPS = "Custom drops";
    public static final String BLOCK_HEALTH = "Hardness or hits";
    public static final String SCHEMATICS = "Schematics";
    public static final String PATTERNS = "Patterns";
    public static final String BREAK_REQUIREMENTS = "Break requirements";
    public static final String VARIABLES = "Variables";

    private FeatureUsage() {
    }

    /** The features (the constants of this class) at least one of the mines uses. */
    public static Set<String> of(Collection<MineDefinition> mines) {
        Set<String> used = new TreeSet<>();
        for (MineDefinition mine : mines) {
            if (mine.variants().size() > 1)
                used.add(VARIANTS);
            if (!mine.settings().breakRequiresOrEmpty().isEmpty())
                used.add(BREAK_REQUIREMENTS);
            for (RegionDefinition region : mine.regions().values())
                if (region instanceof RegionDefinition.Schematic)
                    used.add(SCHEMATICS);
            triggers(mine.triggers(), used);
            if (!mine.drops().isEmpty()) {
                used.add(DROPS);
                for (Drops.Item item : mine.drops().items())
                    triggers(item.triggers(), used);
            }
            for (Variant variant : mine.variants().values()) {
                triggers(variant.triggers(), used);
                for (Step step : variant.steps()) {
                    triggers(step.triggers(), used);
                    switch (step.content()) {
                        case Step.Pattern ignored -> used.add(PATTERNS);
                        case Step.Schematic ignored -> used.add(SCHEMATICS);
                        case Step.Blocks blocks -> {
                            for (BlockEntry entry : blocks.entries())
                                entry(entry, used);
                        }
                    }
                }
            }
        }
        return used;
    }

    private static void entry(BlockEntry entry, Set<String> used) {
        triggers(entry.triggers(), used);
        if (entry.hardness() != BlockEntry.DEFAULT_HARDNESS || entry.hits() != BlockEntry.DEFAULT_HITS)
            used.add(BLOCK_HEALTH);
        if (!entry.drops().isEmpty()) {
            used.add(DROPS);
            for (Drops.Item item : entry.drops().items())
                triggers(item.triggers(), used);
        }
    }

    private static void triggers(Triggers triggers, Set<String> used) {
        if (triggers.isEmpty())
            return;
        used.add(RULES);
        for (List<Triggers.Rule> rules : triggers.rules().values())
            for (Triggers.Rule rule : rules)
                if (usesVariables(rule.actions()) || usesVariables(rule.elseActions()))
                    used.add(VARIABLES);
    }

    private static boolean usesVariables(List<String> actions) {
        for (String action : actions) {
            String line = action.strip().toLowerCase(Locale.ROOT);
            if (line.startsWith("setvar") || line.startsWith("addvar") || line.startsWith("delvar"))
                return true;
        }
        return false;
    }

    /** The number of mines as a range, so the chart shows how big servers' setups are. */
    public static String countRange(int mines) {
        if (mines <= 1)
            return String.valueOf(Math.max(mines, 0));
        if (mines <= 5)
            return "2-5";
        if (mines <= 10)
            return "6-10";
        if (mines <= 25)
            return "11-25";
        if (mines <= 50)
            return "26-50";
        return "50+";
    }
}
