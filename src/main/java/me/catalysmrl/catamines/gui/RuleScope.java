package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Where rules are kept: the mine, a variant, a step or a block entry of a {@code blocks:} step. Finds and replaces
 * that level's triggers in a mine definition.
 *
 * @param step  index of the step in the variant (step and block levels)
 * @param block the block entry (block and drop levels); for drops null means the mine's own {@code drops:}
 * @param drop  index of the drop in the block entry's (or mine's) drops (drop level)
 */
record RuleScope(Level level, @Nullable String variant, int step, @Nullable String block, int drop) {

    enum Level { MINE, VARIANT, STEP, BLOCK, DROP }

    static RuleScope mine() {
        return new RuleScope(Level.MINE, null, -1, null, -1);
    }

    static RuleScope variant(String variant) {
        return new RuleScope(Level.VARIANT, variant, -1, null, -1);
    }

    static RuleScope step(String variant, int step) {
        return new RuleScope(Level.STEP, variant, step, null, -1);
    }

    static RuleScope block(String variant, int step, String block) {
        return new RuleScope(Level.BLOCK, variant, step, block, -1);
    }

    static RuleScope drop(String variant, int step, String block, int drop) {
        return new RuleScope(Level.DROP, variant, step, block, drop);
    }

    /** A drop of the mine's own {@code drops:} (for every block). */
    static RuleScope mineDrop(int drop) {
        return new RuleScope(Level.DROP, null, -1, null, drop);
    }

    /** This level's triggers, or null if it doesn't exist (anymore). */
    @Nullable Triggers get(MineDefinition mine) {
        return switch (level) {
            case MINE -> mine.triggers();
            case VARIANT -> {
                Variant v = mine.variants().get(variant);
                yield v == null ? null : v.triggers();
            }
            case STEP -> {
                Step s = step(mine, variant, step);
                yield s == null ? null : s.triggers();
            }
            case BLOCK -> {
                BlockEntry entry = entry(mine, variant, step, block);
                yield entry == null ? null : entry.triggers();
            }
            case DROP -> {
                Drops drops = DropsMenu.Where.of(variant, step, block).get(mine);
                yield drops == null || drop >= drops.items().size() ? null : drops.items().get(drop).triggers();
            }
        };
    }

    /** {@code mine} with this level's triggers replaced (unchanged if the level doesn't exist anymore). */
    MineDefinition set(MineDefinition mine, Triggers triggers) {
        return switch (level) {
            case MINE -> mine.withTriggers(triggers);
            case VARIANT -> {
                Variant v = mine.variants().get(variant);
                yield v == null ? mine : mine.withVariant(variant, v.withTriggers(triggers));
            }
            case STEP -> withStep(mine, variant, step, s -> s.withTriggers(triggers));
            case BLOCK -> withEntry(mine, variant, step, block, e -> e.withTriggers(triggers));
            case DROP -> DropsMenu.Where.of(variant, step, block).with(mine, d -> drop >= d.items().size() ? d
                    : d.withItem(drop, d.items().get(drop).withTriggers(triggers)));
        };
    }

    /**
     * The rules of a trigger that run at this level, or null if it doesn't exist (anymore). A mine without own ones
     * has the ones from {@code mine-defaults}.
     */
    @Nullable List<Triggers.Rule> rules(MineDefaults defaults, MineDefinition mine, String trigger) {
        if (level == Level.MINE)
            return defaults.rules(mine, trigger);
        Triggers triggers = get(mine);
        return triggers == null ? null : triggers.get(trigger);
    }

    /** {@code mine} with the rules of a trigger replaced at this level (unchanged if it doesn't exist anymore). */
    MineDefinition withRules(MineDefaults defaults, MineDefinition mine, String trigger, List<Triggers.Rule> rules) {
        if (level == Level.MINE)
            return defaults.withRules(mine, trigger, rules);
        Triggers triggers = get(mine);
        return triggers == null ? mine : set(mine, triggers.with(trigger, rules));
    }

    /** This level as the model knows it; null for drops (they only have {@code on-drop}). */
    @Nullable Triggers.Level triggerLevel() {
        return switch (level) {
            case MINE -> Triggers.Level.MINE;
            case VARIANT -> Triggers.Level.VARIANT;
            case STEP -> Triggers.Level.STEP;
            case BLOCK -> Triggers.Level.BLOCK;
            case DROP -> null;
        };
    }

    /** Where the rules are, for the undo history: "variant rare step 2". */
    String describe() {
        return switch (level) {
            case MINE -> "rules";
            case VARIANT -> "variant " + variant + " rules";
            case STEP -> "variant " + variant + " step " + (step + 1) + " rules";
            case BLOCK -> entryName(variant, step, block) + " rules";
            case DROP -> DropsMenu.Where.of(variant, step, block).describe() + " " + (drop + 1) + " rules";
        };
    }

    static @Nullable Step step(MineDefinition mine, String variant, int step) {
        Variant v = mine.variants().get(variant);
        return v == null || step < 0 || step >= v.steps().size() ? null : v.steps().get(step);
    }

    /** For the undo history: "variant main step 1 diamond_ore", or "block-settings sculk" without a variant. */
    static String entryName(@Nullable String variant, int step, String block) {
        return variant == null ? "block-settings " + block : "variant " + variant + " step " + (step + 1) + " " + block;
    }

    /** A block entry of a step, or of the mine's {@code block-settings:} when {@code variant} is null. */
    static @Nullable BlockEntry entry(MineDefinition mine, @Nullable String variant, int step, String block) {
        if (variant == null) {
            int index = mine.blockSettingIndex(block);
            return index < 0 ? null : mine.blockSettings().get(index);
        }
        if (!(step(mine, variant, step) instanceof Step s) || !(s.content() instanceof Step.Blocks blocks))
            return null;
        int index = blocks.indexOf(block);
        return index < 0 ? null : blocks.entries().get(index);
    }

    static MineDefinition withStep(MineDefinition mine, String variant, int step, UnaryOperator<Step> change) {
        Step s = step(mine, variant, step);
        return s == null ? mine : mine.withVariant(variant, mine.variants().get(variant).withStep(step, change.apply(s)));
    }

    static MineDefinition withEntry(MineDefinition mine, @Nullable String variant, int step, String block,
            UnaryOperator<BlockEntry> change) {
        if (variant == null) {
            int index = mine.blockSettingIndex(block);
            if (index < 0)
                return mine;
            List<BlockEntry> settings = new ArrayList<>(mine.blockSettings());
            settings.set(index, change.apply(settings.get(index)));
            return mine.withBlockSettings(settings);
        }
        return withStep(mine, variant, step, s -> {
            if (!(s.content() instanceof Step.Blocks blocks) || blocks.indexOf(block) < 0)
                return s;
            List<BlockEntry> entries = new ArrayList<>(blocks.entries());
            int index = blocks.indexOf(block);
            entries.set(index, change.apply(entries.get(index)));
            return s.withContent(new Step.Blocks(entries));
        });
    }
}
