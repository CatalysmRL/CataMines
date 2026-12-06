package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.world.World;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.rules.ActionLine;
import me.catalysmrl.catamines.engine.rules.LineParser;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * All rules of one mine, compiled and indexed by where they're attached: block entry, step, variant, mine.
 */
public final class CompiledRules {

    /** Rules of one block entry, matched by the broken block's type id ({@code minecraft:beacon}). */
    private record EntryRules(String blockType, Map<String, List<CompiledRule>> rules, @Nullable CompiledDrops drops) {
    }

    /** Custom drops of the block entry of {@code step} matching the broken block's type, if it has any. */
    public @Nullable CompiledDrops drops(ResetPlan.StepRef step, String blockType) {
        for (EntryRules entry : entries.getOrDefault(step, List.of())) {
            if (entry.blockType().equals(blockType))
                return entry.drops();
        }
        return null;
    }

    private final Map<String, List<CompiledRule>> mine;
    private final Map<String, Map<String, List<CompiledRule>>> variants;
    private final Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps;
    private final Map<ResetPlan.StepRef, List<EntryRules>> entries;
    /** Block type ids each {@code blocks:} step places. Pattern and schematic steps aren't listed. */
    private final Map<ResetPlan.StepRef, Set<String>> blockTypes;
    /** Triggers with at least one rule somewhere in the mine. */
    private final Set<String> present;

    private CompiledRules(Map<String, List<CompiledRule>> mine, Map<String, Map<String, List<CompiledRule>>> variants,
            Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps,
            Map<ResetPlan.StepRef, List<EntryRules>> entries, Map<ResetPlan.StepRef, Set<String>> blockTypes) {
        this.mine = mine;
        this.variants = variants;
        this.steps = steps;
        this.entries = entries;
        this.blockTypes = blockTypes;
        Set<String> present = new HashSet<>(mine.keySet());
        variants.values().forEach(m -> present.addAll(m.keySet()));
        steps.values().forEach(m -> present.addAll(m.keySet()));
        entries.values().forEach(list -> list.forEach(e -> present.addAll(e.rules().keySet())));
        this.present = Set.copyOf(present);
    }

    /**
     * Whether {@code step} could have placed a block of this type ({@code minecraft:glass}). Pattern and schematic
     * steps always could.
     */
    public boolean couldPlace(ResetPlan.StepRef step, String blockType) {
        Set<String> types = blockTypes.get(step);
        return types == null || types.contains(blockType);
    }

    /** Rules for a broken block placed by {@code step}, most specific first. */
    public List<CompiledRule> forBlock(String trigger, ResetPlan.StepRef step, String blockType) {
        List<CompiledRule> rules = new ArrayList<>();
        for (EntryRules entry : entries.getOrDefault(step, List.of())) {
            if (entry.blockType().equals(blockType)) {
                rules.addAll(entry.rules().getOrDefault(trigger, List.of()));
                break;
            }
        }
        rules.addAll(steps.getOrDefault(step, Map.of()).getOrDefault(trigger, List.of()));
        rules.addAll(variants.getOrDefault(step.variant(), Map.of()).getOrDefault(trigger, List.of()));
        rules.addAll(mine.getOrDefault(trigger, List.of()));
        return rules;
    }

    /** Rules for a mine-wide event (like a reset): the plan's steps, then its variants, then the mine. */
    public List<CompiledRule> forPlan(String trigger, ResetPlan plan) {
        List<CompiledRule> rules = new ArrayList<>();
        for (ResetPlan.StepRef step : plan.steps())
            rules.addAll(steps.getOrDefault(step, Map.of()).getOrDefault(trigger, List.of()));
        for (String variant : plan.variants())
            rules.addAll(variants.getOrDefault(variant, Map.of()).getOrDefault(trigger, List.of()));
        rules.addAll(mine.getOrDefault(trigger, List.of()));
        return rules;
    }

    /** Seconds-before-reset at which {@code on-warning} rules fire. */
    public java.util.SortedSet<Long> warningSeconds() {
        java.util.SortedSet<Long> seconds = new java.util.TreeSet<>();
        for (CompiledRule rule : mine.getOrDefault("warning", List.of()))
            seconds.addAll(rule.atSeconds());
        return seconds;
    }

    /** The {@code on-warning} rules that fire {@code seconds} before a reset, in file order. */
    public List<CompiledRule> forWarning(long seconds) {
        return mine.getOrDefault("warning", List.of()).stream()
                .filter(rule -> rule.atSeconds().contains(seconds))
                .toList();
    }

    /** Compiles a rule of {@code rules.yml}; null if it has problems (added to {@code problems}). */
    public static @Nullable CompiledRule compileRule(Triggers.Rule rule, String path, RuleRegistry registry,
            Logger logger, List<String> problems) {
        return new Compiler(registry, logger, problems).rule(rule, path, null);
    }

    /** Compiles a list of condition lines, like {@code settings.break-requires}. */
    public static List<CompiledRule.Condition> compileConditions(List<String> lines, String path,
            RuleRegistry registry, Logger logger, List<String> problems) {
        Compiler c = new Compiler(registry, logger, problems);
        List<CompiledRule.Condition> conditions = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String linePath = path + "[" + i + "]";
            try {
                CompiledRule.Condition condition = c.condition(LineParser.parseCondition(lines.get(i)), linePath);
                if (condition != null)
                    conditions.add(condition);
            } catch (LineParser.ParseException e) {
                problems.add(linePath + ": " + e.getMessage());
            }
        }
        return conditions;
    }

    public boolean has(String trigger) {
        return present.contains(trigger);
    }

    /**
     * @param worldOfRegion world of each region, for steps' masks; {@code defaultWorld} for variant/mine masks
     */
    public static CompiledRules compile(MineDefinition definition, RuleRegistry registry,
            Function<String, @Nullable World> worldOfRegion, @Nullable World defaultWorld, Logger logger,
            List<String> problems) {
        Compiler c = new Compiler(registry, logger, problems);

        Map<String, List<CompiledRule>> mine = c.triggers(definition.triggers(), "", defaultWorld);
        Map<String, Map<String, List<CompiledRule>>> variants = new HashMap<>();
        Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps = new HashMap<>();
        Map<ResetPlan.StepRef, List<EntryRules>> entries = new HashMap<>();
        Map<ResetPlan.StepRef, Set<String>> blockTypes = new HashMap<>();

        definition.variants().forEach((variantName, variant) -> {
            String variantPath = "variants." + variantName;
            putIfAny(variants, variantName, c.triggers(variant.triggers(), variantPath, defaultWorld));
            compileSteps(c, variantName, variant, variantPath, worldOfRegion, defaultWorld, steps, entries,
                    blockTypes);
        });
        return new CompiledRules(mine, variants, steps, entries, blockTypes);
    }

    private static void compileSteps(Compiler c, String variantName, Variant variant, String variantPath,
            Function<String, @Nullable World> worldOfRegion, @Nullable World defaultWorld,
            Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps,
            Map<ResetPlan.StepRef, List<EntryRules>> entries, Map<ResetPlan.StepRef, Set<String>> blockTypes) {
        for (int i = 0; i < variant.steps().size(); i++) {
            Step step = variant.steps().get(i);
            ResetPlan.StepRef ref = new ResetPlan.StepRef(variantName, i);
            String stepPath = variantPath + ".steps[" + i + "]";
            World world = worldOfRegion.apply(step.region());
            putIfAny(steps, ref, c.triggers(step.triggers(), stepPath, world != null ? world : defaultWorld));

            if (!(step.content() instanceof Step.Blocks blocks))
                continue;
            List<EntryRules> list = new ArrayList<>();
            Set<String> types = new HashSet<>();
            for (int b = 0; b < blocks.entries().size(); b++) {
                BlockEntry entry = blocks.entries().get(b);
                String type = blockType(entry.block());
                if (type == null)
                    continue; // the invalid block itself is reported by CompiledMine
                types.add(type);
                if (entry.triggers().isEmpty() && entry.drops().isEmpty())
                    continue;
                String entryPath = stepPath + ".blocks[" + b + "]";
                list.add(new EntryRules(type, c.triggers(entry.triggers(), entryPath, null),
                        c.drops(entry.drops(), entryPath + ".drops")));
            }
            if (!list.isEmpty())
                entries.put(ref, list);
            blockTypes.put(ref, Set.copyOf(types));
        }
    }

    private static @Nullable String blockType(String block) {
        try {
            return BaseBlockParser.parse(block).getBlockType().id();
        } catch (InputParseException | IllegalArgumentException e) {
            return null;
        }
    }

    private static <K> void putIfAny(Map<K, Map<String, List<CompiledRule>>> map, K key,
            Map<String, List<CompiledRule>> rules) {
        if (!rules.isEmpty())
            map.put(key, rules);
    }

    /** Turns {@link Triggers} into compiled rules, collecting problems with their paths. */
    private record Compiler(RuleRegistry registry, Logger logger, List<String> problems) {

        Map<String, List<CompiledRule>> triggers(Triggers triggers, String path, @Nullable World world) {
            Map<String, List<CompiledRule>> result = new HashMap<>();
            triggers.rules().forEach((trigger, rules) -> {
                String triggerPath = (path.isEmpty() ? "" : path + ".") + "on-" + trigger;
                List<CompiledRule> compiled = new ArrayList<>();
                for (int i = 0; i < rules.size(); i++) {
                    CompiledRule rule = rule(rules.get(i), triggerPath + "[" + i + "]", world);
                    if (rule != null)
                        compiled.add(rule);
                }
                if (!compiled.isEmpty())
                    result.put(trigger, compiled);
            });
            return result;
        }

        private @Nullable CompiledRule rule(Triggers.Rule rule, String path, @Nullable World world) {
            int before = problems.size();

            Mask mask = null;
            if (rule.match() != null) {
                if (world == null) {
                    problems.add(path + ".match: not supported here (block entries and drops already match their block)");
                } else {
                    ParserContext context = new ParserContext();
                    context.setWorld(world);
                    context.setExtent(world);
                    context.setRestricted(false);
                    try {
                        mask = WorldEdit.getInstance().getMaskFactory().parseFromInput(rule.match(), context);
                    } catch (InputParseException | RuntimeException e) {
                        problems.add(path + ".match: '" + rule.match() + "' isn't a valid mask (" + e.getMessage() + ")");
                    }
                }
            }

            List<CompiledRule.Condition> conditions = new ArrayList<>();
            for (int i = 0; i < rule.conditions().size(); i++) {
                String conditionPath = path + (rule.shorthand() ? "" : ".if[" + i + "]");
                try {
                    ActionLine.InlineCondition parsed = LineParser.parseCondition(rule.conditions().get(i));
                    CompiledRule.Condition condition = condition(parsed, conditionPath);
                    if (condition != null)
                        conditions.add(condition);
                } catch (LineParser.ParseException e) {
                    problems.add(conditionPath + ": " + e.getMessage());
                }
            }

            List<CompiledRule.Line> lines = new ArrayList<>();
            boolean afterDelay = false;
            RuleComponents.Action cancelDrops = registry.action("canceldrops");
            for (int i = 0; i < rule.actions().size(); i++) {
                String linePath = rule.shorthand() ? path : path + ".do[" + i + "]";
                String source = rule.actions().get(i);
                try {
                    CompiledRule.Line line = line(source, LineParser.parseAction(source), linePath);
                    if (line != null) {
                        if (afterDelay && line.action() == cancelDrops)
                            problems.add(linePath + ": canceldrops can't come after a delay (the drops are out by then)");
                        afterDelay |= line.action() instanceof DelayAction;
                        lines.add(line);
                    }
                } catch (LineParser.ParseException e) {
                    problems.add(linePath + ": " + e.getMessage());
                }
            }

            if (problems.size() > before)
                return null;
            List<Long> at = rule.at().stream().map(java.time.Duration::toSeconds).toList();
            long cooldown = rule.cooldown() == null ? 0 : rule.cooldown().toMillis();
            long every = rule.every() == null ? 0 : Math.max(1, rule.every().toSeconds());
            return new CompiledRule(path, mask, conditions, lines, rule.isFinal(), at, rule.atPercent(), every, cooldown,
                    logger);
        }

        private @Nullable CompiledRule.Line line(String source, ActionLine parsed, String path) {
            RuleComponents.Action action = registry.action(parsed.action().name());
            if (action == null) {
                problems.add(path + ": unknown action '" + parsed.action().name() + "' ("
                        + String.join(", ", registry.actionNames()) + ")");
                return null;
            }
            if (action instanceof DelayAction && (parsed.targeter() != null || !parsed.conditions().isEmpty())) {
                problems.add(path + ": a delay takes no @targeter or ?conditions, it only waits");
                return null;
            }
            Args actionArgs = validated(new Args(parsed.action().args()), action::validate, path, parsed.action().name());

            ActionLine.Component targeterComponent = parsed.targeter() != null ? parsed.targeter()
                    : new ActionLine.Component("trigger", Map.of());
            RuleComponents.Targeter targeter = registry.targeter(targeterComponent.name());
            if (targeter == null) {
                problems.add(path + ": unknown targeter '@" + targeterComponent.name() + "' (@"
                        + String.join(", @", registry.targeterNames()) + ")");
                return null;
            }
            Args targeterArgs = validated(new Args(targeterComponent.args()), targeter::validate, path,
                    "@" + targeterComponent.name());

            List<CompiledRule.Condition> conditions = new ArrayList<>();
            for (ActionLine.InlineCondition inline : parsed.conditions()) {
                CompiledRule.Condition condition = condition(inline, path);
                if (condition != null)
                    conditions.add(condition);
            }
            if (actionArgs == null || targeterArgs == null)
                return null;
            return new CompiledRule.Line(source, action, actionArgs, targeter, targeterArgs, conditions);
        }

        @Nullable CompiledDrops drops(Drops drops, String path) {
            if (drops.isEmpty())
                return null;
            List<CompiledDrops.Item> items = new ArrayList<>();
            for (int i = 0; i < drops.items().size(); i++) {
                Drops.Item item = drops.items().get(i);
                // Same path as in the file: "drops[0]" for the list form, "drops.items[0]" otherwise
                String itemPath = path + (drops.replace() && drops.roll().equals(RollMode.EACH) ? "" : ".items") + "[" + i + "]";
                ItemStack stack = null;
                try {
                    stack = CataMines.getInstance().getItemLibrary().create(item.item());
                } catch (IllegalArgumentException e) {
                    problems.add(itemPath + ".item: '" + item.item() + "' isn't a valid item (" + e.getMessage() + ")");
                }
                List<CompiledRule.Condition> conditions = new ArrayList<>();
                for (int k = 0; k < item.conditions().size(); k++) {
                    String conditionPath = itemPath + ".if[" + k + "]";
                    try {
                        CompiledRule.Condition condition = condition(
                                LineParser.parseCondition(item.conditions().get(k)), conditionPath);
                        if (condition != null)
                            conditions.add(condition);
                    } catch (LineParser.ParseException e) {
                        problems.add(conditionPath + ": " + e.getMessage());
                    }
                }
                List<CompiledRule> rules = triggers(item.triggers(), itemPath, null)
                        .getOrDefault(Drops.Item.DROP, List.of());
                if (stack != null)
                    items.add(new CompiledDrops.Item(item, stack, conditions, rules));
            }
            return new CompiledDrops(drops.replace(), drops.roll(), items);
        }

        @Nullable CompiledRule.Condition condition(ActionLine.InlineCondition inline, String path) {
            String name = inline.condition().name();
            RuleComponents.Condition condition = registry.condition(name);
            if (condition == null) {
                problems.add(path + ": unknown condition '" + name + "' (" + String.join(", ", registry.conditionNames()) + ")");
                return null;
            }
            Args args = validated(new Args(inline.condition().args()), condition::validate, path, name);
            return args == null ? null : new CompiledRule.Condition(condition, args, inline.negated());
        }

        private @Nullable Args validated(Args args, java.util.function.Consumer<Args> validator, String path,
                String component) {
            try {
                validator.accept(args);
                return args;
            } catch (IllegalArgumentException e) {
                problems.add(path + ": " + component + ": " + e.getMessage());
                return null;
            }
        }
    }
}
