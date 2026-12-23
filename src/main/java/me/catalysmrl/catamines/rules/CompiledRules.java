package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.world.World;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.rules.ActionLine;
import me.catalysmrl.catamines.engine.rules.ConditionTree;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.engine.rules.LineParser;
import me.catalysmrl.catamines.items.DropTables;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.Xp;
import me.catalysmrl.catamines.worldedit.BlockMatcher;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * All rules of one mine, compiled and indexed by where they're attached: block entry, step, variant, mine.
 */
public final class CompiledRules {

    /**
     * A block entry of a {@code blocks:} step: how broken blocks are recognized as it, its rules and drops.
     */
    public record Entry(BlockMatcher matcher, Map<String, List<CompiledRule>> rules, @Nullable CompiledDrops drops,
            double hardness, int hits, @Nullable Xp xp) {
    }

    private final Map<String, List<CompiledRule>> mine;
    private final Map<String, Map<String, List<CompiledRule>>> variants;
    private final Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps;
    /**
     * The entries of each {@code blocks:} step, the most specific first ({@code nbt}, {@code states}, {@code type}),
     * else in file order. Pattern and schematic steps aren't listed.
     */
    private final Map<ResetPlan.StepRef, List<Entry>> entries;
    /** {@code block-settings:}, most specific first: for blocks that aren't an entry of the step that placed them. */
    private final List<Entry> settings;
    /** Triggers with at least one rule somewhere in the mine. */
    private final Set<String> present;
    /** Whether an entry has a hardness other than 1. */
    private final boolean hasHardness;

    private CompiledRules(Map<String, List<CompiledRule>> mine, Map<String, Map<String, List<CompiledRule>>> variants,
            Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps,
            Map<ResetPlan.StepRef, List<Entry>> entries, List<Entry> settings) {
        this.mine = mine;
        this.variants = variants;
        this.steps = steps;
        this.entries = entries;
        this.settings = settings;
        Set<String> present = new HashSet<>(mine.keySet());
        variants.values().forEach(m -> present.addAll(m.keySet()));
        steps.values().forEach(m -> present.addAll(m.keySet()));
        entries.values().forEach(list -> list.forEach(e -> present.addAll(e.rules().keySet())));
        settings.forEach(e -> present.addAll(e.rules().keySet()));
        this.present = Set.copyOf(present);
        this.hasHardness = Stream.concat(entries.values().stream().flatMap(List::stream),
                settings.stream()).anyMatch(e -> e.hardness() != 1);
    }

    /** Whether a block entry of this mine has a {@code hardness} other than 1. */
    public boolean hasHardness() {
        return hasHardness;
    }

    /**
     * The entry a broken block is: one of {@code step}'s, else one of the mine's {@code block-settings:}. Null if
     * it's neither (a pattern/schematic step's blocks are only found in block-settings).
     */
    public @Nullable Entry entry(ResetPlan.StepRef step, BlockMatcher.Seen block) {
        Entry own = stepEntry(step, block);
        return own != null ? own : matching(settings, block);
    }

    private @Nullable Entry stepEntry(ResetPlan.StepRef step, BlockMatcher.Seen block) {
        return matching(entries.getOrDefault(step, List.of()), block);
    }

    private static @Nullable Entry matching(List<Entry> list, BlockMatcher.Seen block) {
        for (Entry entry : list) {
            if (entry.matcher().matches(block))
                return entry;
        }
        return null;
    }

    /** Whether {@code step} could have placed this block. Pattern and schematic steps always could. */
    public boolean couldPlace(ResetPlan.StepRef step, BlockMatcher.Seen block) {
        return !entries.containsKey(step) || stepEntry(step, block) != null;
    }

    /** Rules for a broken block placed by {@code step} ({@code entry} if it's one of its entries), most specific first. */
    public List<CompiledRule> forBlock(String trigger, ResetPlan.StepRef step, @Nullable Entry entry) {
        List<CompiledRule> rules = new ArrayList<>();
        if (entry != null)
            rules.addAll(entry.rules().getOrDefault(trigger, List.of()));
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

    /** Whether any {@code on-warning} rules exist, on the mine or a variant. */
    public boolean hasWarnings() {
        return mine.containsKey("warning")
                || variants.values().stream().anyMatch(rules -> rules.containsKey("warning"));
    }

    /** Seconds-before-reset at which {@code on-warning} rules fire, before a reset that fills {@code next}. */
    public SortedSet<Long> warningSeconds(ResetPlan next) {
        SortedSet<Long> seconds = new TreeSet<>();
        for (CompiledRule rule : warnings(next))
            seconds.addAll(rule.atSeconds());
        return seconds;
    }

    /**
     * The {@code on-warning} rules that fire {@code seconds} before a reset that fills {@code next}: those of its
     * variants, then the mine's.
     */
    public List<CompiledRule> forWarning(long seconds, ResetPlan next) {
        return warnings(next).stream().filter(rule -> rule.atSeconds().contains(seconds)).toList();
    }

    private List<CompiledRule> warnings(ResetPlan next) {
        List<CompiledRule> rules = new ArrayList<>();
        for (String variant : next.variants())
            rules.addAll(variants.getOrDefault(variant, Map.of()).getOrDefault("warning", List.of()));
        rules.addAll(mine.getOrDefault("warning", List.of()));
        return rules;
    }

    /** Compiles a rule of {@code rules.yml}; null if it has problems (added to {@code problems}). */
    public static @Nullable CompiledRule compileRule(Triggers.Rule rule, String path, RuleRegistry registry,
            Logger logger, List<String> problems) {
        return new Compiler(registry, logger, problems).rule(rule, path, null);
    }

    /**
     * Compiles drops that come on top of the blocks' own: a mine's {@code drops:} or {@code mine-defaults.drops}.
     *
     * @return null if there are none
     */
    public static @Nullable CompiledDrops compileDrops(Drops drops, String path, RuleRegistry registry,
            Logger logger, List<String> problems) {
        return new Compiler(registry, logger, problems).drops(drops, path, true, List.of());
    }

    /**
     * A table of {@code drop-tables.yml} on its own, for the {@code drop} and {@code give} actions.
     *
     * @return null if it can't be compiled (then {@code problems} says why)
     */
    public static @Nullable CompiledDrops compileTable(String name, RuleRegistry registry, Logger logger,
            List<String> problems) {
        return new Compiler(registry, logger, problems).table(name, "table", List.of());
    }

    /** A targeter on its own, like {@code settings.messages-to}: who something goes to. */
    public record Audience(RuleComponents.Targeter targeter, Args args) {

        public List<RuleContext.Target> targets(RuleContext ctx) {
            return targeter.targets(ctx, args);
        }
    }

    /**
     * Compiles a targeter like {@code @playersNearMine{d=10}} on its own.
     *
     * @return null if it can't be compiled (then {@code problems} says why)
     */
    public static @Nullable Audience compileTargeter(String text, String path, RuleRegistry registry, Logger logger,
            List<String> problems) {
        return new Compiler(registry, logger, problems).audience(text, path);
    }

    /** Compiles a list of condition lines, like {@code settings.break-requires}. */
    public static List<CompiledRule.Condition> compileConditions(List<String> lines, String path,
            RuleRegistry registry, Logger logger, List<String> problems) {
        return new Compiler(registry, logger, problems).conditionLines(lines, i -> path + "[" + i + "]");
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

        checkRegions(definition, definition.triggers(), "", problems);
        Map<String, List<CompiledRule>> mine = c.triggers(definition.triggers(), "", defaultWorld);
        Map<String, Map<String, List<CompiledRule>>> variants = new HashMap<>();
        Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps = new HashMap<>();
        Map<ResetPlan.StepRef, List<Entry>> entries = new HashMap<>();

        definition.variants().forEach((variantName, variant) -> {
            String variantPath = "variants." + variantName;
            checkRegions(definition, variant.triggers(), variantPath, problems);
            putIfAny(variants, variantName, c.triggers(variant.triggers(), variantPath, defaultWorld));
            compileSteps(c, variantName, variant, variantPath, worldOfRegion, defaultWorld, steps, entries);
        });
        List<Entry> settings = entries(c, definition.blockSettings(), "block-settings", "block-settings");
        return new CompiledRules(mine, variants, steps, entries, settings);
    }

    /** {@code region:} of rules must name regions of the mine. */
    private static void checkRegions(MineDefinition definition, Triggers triggers, String path, List<String> problems) {
        for (String trigger : Triggers.WITH_AREA) {
            List<Triggers.Rule> rules = triggers.get(trigger);
            for (int i = 0; i < rules.size(); i++) {
                for (String region : rules.get(i).regions()) {
                    if (!definition.regions().containsKey(region))
                        problems.add((path.isEmpty() ? "" : path + ".") + "on-" + trigger + "[" + i + "].region: "
                                + "unknown region '" + region + "' (regions: "
                                + String.join(", ", definition.regions().keySet()) + ")");
                }
            }
        }
    }

    private static void compileSteps(Compiler c, String variantName, Variant variant, String variantPath,
            Function<String, @Nullable World> worldOfRegion, @Nullable World defaultWorld,
            Map<ResetPlan.StepRef, Map<String, List<CompiledRule>>> steps,
            Map<ResetPlan.StepRef, List<Entry>> entries) {
        for (int i = 0; i < variant.steps().size(); i++) {
            Step step = variant.steps().get(i);
            ResetPlan.StepRef ref = new ResetPlan.StepRef(variantName, i);
            String stepPath = variantPath + ".steps[" + i + "]";
            World world = worldOfRegion.apply(step.region());
            putIfAny(steps, ref, c.triggers(step.triggers(), stepPath, world != null ? world : defaultWorld));

            if (!(step.content() instanceof Step.Blocks blocks))
                continue;
            entries.put(ref, entries(c, blocks.entries(), stepPath + ".blocks", "this step"));
        }
    }

    /**
     * Compiles block entries, most specific first.
     *
     * @param path  where they are, like {@code variants.main.steps[0].blocks}
     * @param where for problems: "this step" or "block-settings"
     */
    private static List<Entry> entries(Compiler c, List<BlockEntry> blocks, String path, String where) {
        List<Entry> list = new ArrayList<>();
        Map<String, Integer> typeEntries = new HashMap<>(); // type -> first entry with match-by: type
        for (int b = 0; b < blocks.size(); b++) {
            BlockEntry entry = blocks.get(b);
            String entryPath = path + "[" + b + "]";
            BlockMatcher matcher;
            try {
                matcher = BlockMatcher.of(entry);
            } catch (InputParseException | IllegalArgumentException e) {
                continue; // the invalid block itself is reported by CompiledMine
            }
            if (matcher.mode() == BlockEntry.MatchBy.TYPE) {
                Integer first = typeEntries.putIfAbsent(matcher.type(), b);
                if (first != null && (hasRulesOrDrops(entry) || hasRulesOrDrops(blocks.get(first))))
                    c.problems().add(entryPath + ": " + shortType(matcher.type()) + " is already in " + where
                            + " (" + path.substring(path.lastIndexOf('.') + 1) + "[" + first + "]), so a broken "
                            + shortType(matcher.type())
                            + " can't tell which one's rules and drops apply. Set match-by: states on both and "
                            + "write the states that tell them apart, or merge them");
            }
            list.add(new Entry(matcher, c.triggers(entry.triggers(), entryPath, null),
                    c.drops(entry.drops(), entryPath + ".drops", false, List.of()), entry.hardness(), entry.hits(),
                    entry.xp()));
        }
        // Most specific first: nbt, states, type, and within those the entries that name more states and NBT.
        // The sort is stable, so file order decides the rest.
        list.sort(Comparator.<Entry>comparingInt(e -> -e.matcher().mode().ordinal())
                .thenComparingInt(e -> -e.matcher().specificity()));
        return List.copyOf(list);
    }

    private static boolean hasRulesOrDrops(BlockEntry entry) {
        return !entry.triggers().isEmpty() || !entry.drops().isEmpty() || entry.xp() != null;
    }

    private static String shortType(String type) {
        return type.startsWith("minecraft:") ? type.substring("minecraft:".length()) : type;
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
                boolean afterDelay = false;
                for (int i = 0; i < rules.size(); i++) {
                    String rulePath = triggerPath + "[" + i + "]";
                    CompiledRule rule = rule(rules.get(i), rulePath, world);
                    if (rule == null)
                        continue;
                    if (afterDelay && rule.lines().stream().anyMatch(line -> line.action() == registry.action("cancel")
                            || line.action() == registry.action("canceldrops")))
                        problems.add(rulePath + ": cancel and canceldrops can't come after a delay (the block is "
                                + "broken and the drops are out by then)");
                    afterDelay |= rule.waits();
                    compiled.add(rule);
                }
                if (!compiled.isEmpty() && compiled.getLast().waits())
                    problems.add(triggerPath + "[" + (rules.size() - 1) + "]: a delay at the end of on-" + trigger
                            + " has nothing to wait for. Put the rules it should hold back after it");
                // A "- delay" line holds back the rules after it: they become its own
                List<CompiledRule> grouped = new ArrayList<>();
                for (int i = compiled.size() - 1; i >= 0; i--) {
                    CompiledRule rule = compiled.get(i);
                    if (rule.waits()) {
                        Collections.reverse(grouped);
                        CompiledRule delay = rule.withFollowing(grouped);
                        grouped = new ArrayList<>();
                        grouped.add(delay);
                    } else {
                        grouped.add(rule);
                    }
                }
                Collections.reverse(grouped);
                if (!grouped.isEmpty())
                    result.put(trigger, grouped);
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

            List<CompiledRule.Condition> conditions = conditionLines(rule.conditions(),
                    i -> path + (rule.shorthand() ? "" : ".if[" + i + "]"));
            List<CompiledRule.Line> lines = actionLines(rule.actions(),
                    i -> rule.shorthand() ? path : path + ".do[" + i + "]");
            List<CompiledRule.Line> elseLines = actionLines(rule.elseActions(), i -> path + ".else[" + i + "]");
            // Only a rule that is nothing but a delay holds back the rules after it
            boolean onlyDelay = lines.size() == 1 && lines.getFirst().action() instanceof DelayAction;
            if (onlyDelay && (mask != null || !conditions.isEmpty() || !elseLines.isEmpty()))
                problems.add(path + ": a rule that only waits does nothing. Put the lines it should hold back after "
                        + "the delay in its do: list, or write the delay as a line of its own in the list");
            if (elseLines.size() == 1 && elseLines.getFirst().action() instanceof DelayAction)
                problems.add(path + ".else: a delay alone does nothing. Put the lines it should hold back after it");

            if (problems.size() > before)
                return null;
            List<Long> at = rule.at().stream().map(Duration::toSeconds).toList();
            long cooldown = rule.cooldown() == null ? 0 : rule.cooldown().toMillis();
            long every = rule.every() == null ? 0 : Math.max(1, rule.every().toSeconds());
            return new CompiledRule(path, mask, conditions, lines, elseLines, rule.isFinal(), at, rule.atLeft(),
                    every, cooldown, rule.distance() == null ? 0 : rule.distance(), rule.regions(), logger);
        }

        /** Condition lines, each possibly with {@code ||}, {@code &&}, {@code !} and parentheses. */
        List<CompiledRule.Condition> conditionLines(List<String> sources,
                IntFunction<String> pathOf) {
            List<CompiledRule.Condition> conditions = new ArrayList<>();
            for (int i = 0; i < sources.size(); i++) {
                String conditionPath = pathOf.apply(i);
                try {
                    CompiledRule.Condition condition = tree(LineParser.parseConditionTree(sources.get(i)),
                            conditionPath);
                    if (condition != null)
                        conditions.add(condition);
                } catch (LineParser.ParseException e) {
                    problems.add(conditionPath + ": " + e.getMessage());
                }
            }
            return conditions;
        }

        private @Nullable CompiledRule.Condition tree(ConditionTree tree, String path) {
            return switch (tree) {
                case ConditionTree.Leaf leaf -> condition(leaf.condition(), path);
                case ConditionTree.Not not -> {
                    CompiledRule.Condition part = tree(not.part(), path);
                    yield part == null ? null : new CompiledRule.Not(part);
                }
                case ConditionTree.All all -> {
                    List<CompiledRule.Condition> parts = parts(all.parts(), path);
                    yield parts == null ? null : new CompiledRule.All(parts);
                }
                case ConditionTree.Any any -> {
                    List<CompiledRule.Condition> parts = parts(any.parts(), path);
                    yield parts == null ? null : new CompiledRule.Any(parts);
                }
            };
        }

        /** Null if any part has a problem (each is reported). */
        private @Nullable List<CompiledRule.Condition> parts(List<ConditionTree> trees, String path) {
            List<CompiledRule.Condition> parts = new ArrayList<>();
            boolean failed = false;
            for (ConditionTree part : trees) {
                CompiledRule.Condition condition = tree(part, path);
                failed |= condition == null;
                parts.add(condition);
            }
            return failed ? null : parts;
        }

        /**
         * Action lines in order; {@code cancel} and {@code canceldrops} can't come after a {@code delay}, and a delay
         * can't be the last line.
         */
        private List<CompiledRule.Line> actionLines(List<String> sources, IntFunction<String> pathOf) {
            List<CompiledRule.Line> lines = new ArrayList<>();
            boolean afterDelay = false;
            RuleComponents.Action cancelDrops = registry.action("canceldrops");
            RuleComponents.Action cancel = registry.action("cancel");
            for (int i = 0; i < sources.size(); i++) {
                String linePath = pathOf.apply(i);
                String source = sources.get(i);
                try {
                    CompiledRule.Line line = line(source, LineParser.parseAction(source), linePath);
                    if (line != null) {
                        if (afterDelay && line.action() == cancelDrops)
                            problems.add(linePath + ": canceldrops can't come after a delay (the drops are out by then)");
                        if (afterDelay && line.action() == cancel)
                            problems.add(linePath + ": cancel can't come after a delay (the block is broken or placed by then)");
                        afterDelay |= line.action() instanceof DelayAction;
                        lines.add(line);
                    }
                } catch (LineParser.ParseException e) {
                    problems.add(linePath + ": " + e.getMessage());
                }
            }
            // A delay alone is a rule that holds back the rules after it (see triggers); after other lines it has
            // nothing to wait for
            if (lines.size() > 1 && lines.getLast().action() instanceof DelayAction)
                problems.add(pathOf.apply(sources.size() - 1) + ": a delay at the end of a rule does nothing. Put the "
                        + "lines it should hold back after it, in the same rule's do: list");
            return lines;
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
            List<CompiledRule.Condition> triggerConditions = new ArrayList<>();
            for (ActionLine.InlineCondition inline : parsed.conditions()) {
                CompiledRule.Condition condition = condition(inline, path);
                if (condition != null)
                    (inline.ofTrigger() ? triggerConditions : conditions).add(condition);
            }
            if (actionArgs == null || targeterArgs == null)
                return null;
            return new CompiledRule.Line(source, action, actionArgs, targeter, targeterArgs, conditions,
                    triggerConditions);
        }

        /**
         * @param extra  drops on top of the block's own (a mine's, a table): written as a list when they roll each
         * @param tables the tables being compiled around these drops, to catch tables that use themselves
         */
        @Nullable CompiledDrops drops(Drops drops, String path, boolean extra, List<String> tables) {
            if (drops.isEmpty())
                return null;
            boolean listForm = drops.roll().equals(RollMode.EACH) && (drops.replace() || extra);
            List<CompiledDrops.Item> items = new ArrayList<>();
            for (int i = 0; i < drops.items().size(); i++) {
                Drops.Item item = drops.items().get(i);
                // Same path as in the file: "drops[0]" for the list form, "drops.items[0]" otherwise
                String itemPath = path + (listForm ? "" : ".items") + "[" + i + "]";
                ItemStack stack = null;
                CompiledDrops table = null;
                boolean ok = true;
                if (item.table()) {
                    table = table(item.item(), itemPath + ".table", tables);
                    ok = table != null;
                } else {
                    try {
                        stack = CataMines.getInstance().getItemLibrary().create(item.item());
                    } catch (IllegalArgumentException e) {
                        problems.add(itemPath + ".item: '" + item.item() + "' isn't a valid item (" + e.getMessage() + ")");
                        ok = false;
                    }
                }
                Expression chance = math(item.chanceMath(), itemPath + ".chance");
                Expression amount = math(item.amountMath(), itemPath + ".amount");
                List<CompiledRule.Condition> conditions = conditionLines(item.conditions(),
                        k -> itemPath + ".if[" + k + "]");
                List<CompiledRule> rules = triggers(item.triggers(), itemPath, null)
                        .getOrDefault(Drops.Item.DROP, List.of());
                ok &= (item.chanceMath() == null || chance != null) && (item.amountMath() == null || amount != null);
                if (ok)
                    items.add(new CompiledDrops.Item(item, stack, table, chance, amount, conditions, rules));
            }
            return new CompiledDrops(drops.replace(), drops.roll(), items, drops.chance());
        }

        /** A table of {@code drop-tables.yml}, compiled for use here; null (and a problem) if it can't be. */
        private @Nullable CompiledDrops table(String name, String path, List<String> tables) {
            if (tables.contains(name)) {
                problems.add(path + ": table '" + name + "' uses itself (" + String.join(" > ", tables) + " > "
                        + name + ")");
                return null;
            }
            DropTables library = CataMines.getInstance().getDropTables();
            Drops table = library.get(name);
            if (table == null) {
                List<String> names = library.names();
                problems.add(path + ": there's no table '" + name + "' in "
                        + DropTables.FILE
                        + (names.isEmpty() ? "" : " (" + String.join(", ", names) + ")"));
                return null;
            }
            List<String> chain = new ArrayList<>(tables);
            chain.add(name);
            int before = problems.size();
            CompiledDrops compiled = drops(table, DropTables.FILE + " " + name, true,
                    chain);
            if (problems.size() > before)
                return null;
            // An empty table drops nothing
            return compiled != null ? compiled : new CompiledDrops(false, RollMode.EACH, List.of(), Drops.DEFAULT_CHANCE);
        }

        /** Math of a drop's chance or amount; null if there's none or it's broken (then a problem is added). */
        private @Nullable Expression math(@Nullable String source, String path) {
            if (source == null)
                return null;
            try {
                Expression math = Expression.parse(source);
                if (math.isCondition()) {
                    problems.add(path + ": '" + source + "' must be a number or math, not a comparison");
                    return null;
                }
                return math;
            } catch (Expression.ExpressionException e) {
                problems.add(path + ": '" + source + "' isn't valid math (" + e.getMessage() + ")");
                return null;
            }
        }

        @Nullable CompiledRule.Condition condition(ActionLine.InlineCondition inline, String path) {
            String name = inline.condition().name();
            RuleComponents.Condition condition = registry.condition(name);
            if (condition == null) {
                problems.add(path + ": unknown condition '" + name + "' (" + String.join(", ", registry.conditionNames()) + ")");
                return null;
            }
            Args args = validated(new Args(inline.condition().args()), condition::validate, path, name);
            return args == null ? null : new CompiledRule.Single(condition, args, inline.negated());
        }

        @Nullable Audience audience(String text, String path) {
            ActionLine parsed;
            try {
                // Parsed as the targeter of a line, so it has the same syntax as in rules
                parsed = LineParser.parseAction("audience " + text);
            } catch (LineParser.ParseException e) {
                problems.add(path + ": '" + text + "' isn't a valid targeter (" + e.getMessage() + ")");
                return null;
            }
            if (parsed.targeter() == null || !parsed.conditions().isEmpty() || !parsed.action().args().isEmpty()) {
                problems.add(path + ": '" + text + "' must be just a targeter, like @playersNearMine{d=10}");
                return null;
            }
            String name = parsed.targeter().name();
            RuleComponents.Targeter targeter = registry.targeter(name);
            if (targeter == null) {
                problems.add(path + ": unknown targeter '@" + name + "' (@"
                        + String.join(", @", registry.targeterNames()) + ")");
                return null;
            }
            Args args = validated(new Args(parsed.targeter().args()), targeter::validate, path, "@" + name);
            return args == null ? null : new Audience(targeter, args);
        }

        private @Nullable Args validated(Args args, Consumer<Args> validator, String path,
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
