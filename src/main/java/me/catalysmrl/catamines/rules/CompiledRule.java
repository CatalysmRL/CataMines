package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.math.BlockVector3;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/** A rule ready to run: its mask, conditions and action lines resolved to components. */
public final class CompiledRule implements RuleEvaluator.Rule<RuleContext> {

    /** A condition, or several joined with and/or/not. */
    public sealed interface Condition {
        boolean test(RuleContext ctx, @Nullable RuleContext.Target target);
    }

    public record Single(RuleComponents.Condition condition, Args args, boolean negated) implements Condition {
        @Override
        public boolean test(RuleContext ctx, @Nullable RuleContext.Target target) {
            return condition.test(ctx, target, args) != negated;
        }
    }

    public record All(List<Condition> parts) implements Condition {
        @Override
        public boolean test(RuleContext ctx, @Nullable RuleContext.Target target) {
            for (Condition part : parts) {
                if (!part.test(ctx, target))
                    return false;
            }
            return true;
        }
    }

    public record Any(List<Condition> parts) implements Condition {
        @Override
        public boolean test(RuleContext ctx, @Nullable RuleContext.Target target) {
            for (Condition part : parts) {
                if (part.test(ctx, target))
                    return true;
            }
            return false;
        }
    }

    public record Not(Condition part) implements Condition {
        @Override
        public boolean test(RuleContext ctx, @Nullable RuleContext.Target target) {
            return !part.test(ctx, target);
        }
    }

    /**
     * @param conditions        {@code ?}: checked for each target
     * @param triggerConditions {@code ?~}: checked once for the trigger, before the targets are picked
     */
    public record Line(String source, RuleComponents.Action action, Args actionArgs, RuleComponents.Targeter targeter,
            Args targeterArgs, List<Condition> conditions, List<Condition> triggerConditions) {
    }

    private final String id;
    private final @Nullable Mask match;
    private final List<Condition> conditions;
    private final List<Line> lines;
    private final List<Line> elseLines;
    private final boolean isFinal;
    private final List<Long> atSeconds;
    private final List<BlocksLeft> atLeft;
    private final long everySeconds;
    private final long cooldownMillis;
    private final int distance;
    private final List<String> regions;
    private final Logger logger;
    /**
     * Rules after a {@code - delay ...} line of a trigger's list: they run once the delay is over. Empty for other
     * rules.
     */
    private final List<CompiledRule> following;

    /** Placeholders of {@code on-enter}/{@code on-leave}: the area that was entered or left. */
    static final String AREA_DISTANCE = "area.distance";
    static final String AREA_REGIONS = "area.regions";

    /** @param id where the rule is in the mine file, for its cooldown */
    CompiledRule(String id, @Nullable Mask match, List<Condition> conditions, List<Line> lines, List<Line> elseLines,
            boolean isFinal,
            List<Long> atSeconds, List<BlocksLeft> atLeft, long everySeconds, long cooldownMillis, int distance,
            List<String> regions, Logger logger) {
        this(id, match, conditions, lines, elseLines, isFinal, atSeconds, atLeft, everySeconds, cooldownMillis,
                distance, regions, logger, List.of());
    }

    private CompiledRule(String id, @Nullable Mask match, List<Condition> conditions, List<Line> lines,
            List<Line> elseLines, boolean isFinal, List<Long> atSeconds, List<BlocksLeft> atLeft, long everySeconds,
            long cooldownMillis, int distance, List<String> regions, Logger logger, List<CompiledRule> following) {
        this.following = List.copyOf(following);
        this.distance = distance;
        this.regions = List.copyOf(regions);
        this.atLeft = List.copyOf(atLeft);
        this.everySeconds = everySeconds;
        this.id = id;
        this.cooldownMillis = cooldownMillis;
        this.match = match;
        this.conditions = List.copyOf(conditions);
        this.lines = List.copyOf(lines);
        this.elseLines = List.copyOf(elseLines);
        this.isFinal = isFinal;
        this.atSeconds = List.copyOf(atSeconds);
        this.logger = logger;
    }

    /** {@code on-warning} only: seconds before the reset at which this rule fires. */
    public List<Long> atSeconds() {
        return atSeconds;
    }

    /** {@code on-remaining} only: the blocks left (percents or counts) at which this rule fires. */
    public List<BlocksLeft> atLeft() {
        return atLeft;
    }

    /** {@link Triggers#WITH_AREA} only: blocks around the mine it watches, 0 for the mine itself. */
    public int distance() {
        return distance;
    }

    /** {@link Triggers#WITH_AREA} only: the regions it watches, empty for the whole mine. */
    public List<String> regions() {
        return regions;
    }

    /** A rule that is only a {@code delay} line, written on its own in a trigger's list. */
    boolean waits() {
        return lines.size() == 1 && conditions.isEmpty() && elseLines.isEmpty() && match == null
                && lines.getFirst().action() instanceof DelayAction;
    }

    /** The rules this delay holds back; empty for other rules. */
    public List<CompiledRule> following() {
        return following;
    }

    List<Line> lines() {
        return lines;
    }

    /** This delay rule, holding back {@code rules}. */
    CompiledRule withFollowing(List<CompiledRule> rules) {
        return new CompiledRule(id, match, conditions, lines, elseLines, isFinal, atSeconds, atLeft, everySeconds,
                cooldownMillis, distance, regions, logger, rules);
    }

    /**
     * The rules among {@code rules} that match now, without their {@code match:} (it was checked now: after the
     * delay the block is gone). Delay rules keep the ones they hold back that match now.
     */
    private static List<CompiledRule> matchingNow(List<CompiledRule> rules, RuleContext ctx) {
        List<CompiledRule> result = new ArrayList<>();
        for (CompiledRule rule : rules) {
            if (rule.waits())
                result.add(rule.withFollowing(matchingNow(rule.following, ctx)));
            else if (rule.matches(ctx))
                result.add(rule.match == null ? rule : new CompiledRule(rule.id, null, rule.conditions, rule.lines,
                        rule.elseLines, rule.isFinal, rule.atSeconds, rule.atLeft, rule.everySeconds,
                        rule.cooldownMillis, rule.distance, rule.regions, rule.logger, rule.following));
        }
        return result;
    }

    /** The rules {@code wanted} accepts, delays keeping only those among the rules they hold back. */
    static List<CompiledRule> filter(List<CompiledRule> rules, Predicate<CompiledRule> wanted) {
        List<CompiledRule> result = new ArrayList<>();
        for (CompiledRule rule : rules) {
            if (rule.waits())
                result.add(rule.withFollowing(filter(rule.following, wanted)));
            else if (wanted.test(rule))
                result.add(rule);
        }
        return result;
    }

    /** {@code on-timer} only: how often this rule fires, in seconds. */
    public long everySeconds() {
        return everySeconds;
    }

    @Override
    public boolean matches(RuleContext ctx) {
        // on-enter/on-leave: only the rules about the area that was entered or left (delays let them all through)
        String area = ctx.extra().get(AREA_DISTANCE);
        if (area != null && !waits() && (distance != Integer.parseInt(area)
                || !String.join(",", regions).equals(ctx.extra().get(AREA_REGIONS))))
            return false;
        if (match == null)
            return true;
        if (ctx.blockType() == null)
            return false;
        return match.test(BlockVector3.at(ctx.location().getBlockX(), ctx.location().getBlockY(),
                ctx.location().getBlockZ()));
    }

    @Override
    public boolean conditionsHold(RuleContext ctx) {
        if (cooldownMillis > 0 && ctx.mine().onCooldown(cooldownKey(ctx), System.currentTimeMillis()))
            return false;
        return allHold(conditions, ctx, ctx.triggerTarget());
    }

    private static boolean allHold(List<Condition> conditions, RuleContext ctx, RuleContext.Target target) {
        for (Condition condition : conditions) {
            if (!condition.test(ctx, target))
                return false;
        }
        return true;
    }

    @Override
    public void run(RuleContext ctx) {
        if (cooldownMillis > 0) {
            long now = System.currentTimeMillis();
            ctx.mine().startCooldown(cooldownKey(ctx), now + cooldownMillis, now);
        }
        runFrom(ctx, lines, 0);
    }

    @Override
    public boolean runOtherwise(RuleContext ctx) {
        if (elseLines.isEmpty())
            return false;
        runFrom(ctx, elseLines, 0);
        return true;
    }

    /** Runs the lines from {@code start}; a {@code delay} line schedules the rest. */
    private void runFrom(RuleContext ctx, List<Line> lines, int start) {
        for (int i = start; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (line.action() instanceof DelayAction delay) {
                long ticks;
                try {
                    ticks = delay.ticks(ctx, line.actionArgs());
                } catch (RuntimeException e) {
                    logger.log(Level.WARNING, "Rule line failed in mine " + ctx.mine().name() + ": " + line.source(), e);
                    return;
                }
                if (i + 1 == lines.size() && lines == this.lines && !following.isEmpty()) {
                    // A "- delay" line of a trigger's list: the rules after it wait
                    List<CompiledRule> rest = matchingNow(following, ctx);
                    if (rest.isEmpty())
                        return;
                    RuleContext later = ctx.later();
                    if (ticks <= 0)
                        RuleEvaluator.run(rest, later);
                    else
                        CataMines.getInstance().getRuleTasks().later(later, ticks, () -> RuleEvaluator.run(rest, later));
                    return;
                }
                if (ticks <= 0 || i + 1 == lines.size())
                    continue;
                int next = i + 1;
                RuleContext later = ctx.later();
                CataMines.getInstance().getRuleTasks().later(later, ticks, () -> runFrom(later, lines, next));
                return;
            }
            try {
                if (!allHold(line.triggerConditions(), ctx, ctx.triggerTarget()))
                    continue;
                for (RuleContext.Target target : line.targeter().targets(ctx, line.targeterArgs())) {
                    if (allHold(line.conditions(), ctx, target))
                        line.action().run(ctx, target, line.actionArgs());
                }
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "Rule line failed in mine " + ctx.mine().name() + ": " + line.source(), e);
            }
        }
    }

    /** Per trigger player, or for the whole mine if there's none. */
    private String cooldownKey(RuleContext ctx) {
        return id + "|" + (ctx.player() == null ? "mine" : ctx.player().getUniqueId());
    }

    @Override
    public boolean isFinal() {
        return isFinal;
    }
}
