package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.Vector3;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Fires triggers: collects the rules that apply, builds the context and runs them. Main thread only. */
public final class RuleDispatcher {

    public static final String BREAK = "break";
    public static final String RESET = "reset";
    public static final String WARNING = "warning";

    private RuleDispatcher() {
    }

    /** Context for a block event caused by a player (also used for {@code break-requires}). */
    public static RuleContext blockContext(BlockBreakEvent event, Mine mine, CompiledMine compiled,
            @Nullable String variant) {
        Block block = event.getBlock();
        return new RuleContext(BREAK, mine, compiled, variant, event.getPlayer(), block.getLocation(),
                BukkitAdapter.asBlockType(block.getType()).id(), event, Map.of());
    }

    /** Context for a player near a mine, without an event (action bar). */
    public static RuleContext playerContext(String trigger, Mine mine, CompiledMine compiled, Player player) {
        return new RuleContext(trigger, mine, compiled, null, player, player.getLocation(), null, null, Map.of());
    }

    /** A player broke a block that {@code step} placed. */
    public static void fireBreak(BlockBreakEvent event, Mine mine, CompiledMine compiled, ResetPlan.StepRef step) {
        RuleContext ctx = blockContext(event, mine, compiled, step.variant());
        List<CompiledRule> rules = compiled.rules().forBlock(BREAK, step, ctx.blockType());
        if (!rules.isEmpty())
            RuleEvaluator.run(rules, ctx);
    }

    /** A reset with this plan just finished. */
    public static void fireReset(Mine mine, CompiledMine compiled, ResetPlan plan, ResetCause cause) {
        List<CompiledRule> rules = compiled.rules().forPlan(RESET, plan);
        if (rules.isEmpty())
            return;
        RuleContext ctx = new RuleContext(RESET, mine, compiled, plan.variants().isEmpty() ? null
                : plan.variants().getFirst(), null, center(compiled, plan), null, null, Map.of(
                "reset.cause", cause.name().toLowerCase(java.util.Locale.ROOT)));
        RuleEvaluator.run(rules, ctx);
    }

    /** The mine resets in {@code seconds}. */
    public static void fireWarning(Mine mine, CompiledMine compiled, long seconds) {
        List<CompiledRule> rules = compiled.rules().forWarning(seconds);
        if (rules.isEmpty())
            return;
        RuleContext ctx = new RuleContext(WARNING, mine, compiled, null, null, center(compiled, ResetPlan.EMPTY),
                null, null, Map.of(
                        "warning.seconds", String.valueOf(seconds)));
        RuleEvaluator.run(rules, ctx);
    }

    /** Center of the first region the plan filled (or of the mine's first region). */
    private static Location center(CompiledMine compiled, ResetPlan plan) {
        CompiledMine.CompiledRegion region = plan.steps().stream()
                .map(compiled::step)
                .flatMap(Optional::stream)
                .map(CompiledMine.CompiledStep::region)
                .findFirst()
                .orElseGet(() -> compiled.regions().values().iterator().next());
        Vector3 center = region.region().getCenter();
        return new Location(BukkitAdapter.adapt(region.world()), center.x(), center.y(), center.z());
    }
}
