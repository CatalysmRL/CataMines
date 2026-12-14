package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.math.BlockVector3;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import org.jetbrains.annotations.Nullable;

import java.util.List;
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

    public record Line(String source, RuleComponents.Action action, Args actionArgs, RuleComponents.Targeter targeter,
            Args targeterArgs, List<Condition> conditions) {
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
    private final Logger logger;

    /** @param id where the rule is in the mine file, for its cooldown */
    CompiledRule(String id, @Nullable Mask match, List<Condition> conditions, List<Line> lines, List<Line> elseLines,
            boolean isFinal,
            List<Long> atSeconds, List<BlocksLeft> atLeft, long everySeconds, long cooldownMillis, Logger logger) {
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

    /** {@code on-timer} only: how often this rule fires, in seconds. */
    public long everySeconds() {
        return everySeconds;
    }

    @Override
    public boolean matches(RuleContext ctx) {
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
        RuleContext.Target trigger = ctx.triggerTarget();
        for (Condition condition : conditions) {
            if (!condition.test(ctx, trigger))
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
                if (ticks <= 0 || i + 1 == lines.size())
                    continue;
                int next = i + 1;
                RuleContext later = ctx.later();
                CataMines.getInstance().getRuleTasks().later(later, ticks, () -> runFrom(later, lines, next));
                return;
            }
            try {
                for (RuleContext.Target target : line.targeter().targets(ctx, line.targeterArgs())) {
                    boolean allowed = true;
                    for (Condition condition : line.conditions())
                        allowed &= condition.test(ctx, target);
                    if (allowed)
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
