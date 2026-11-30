package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.Vector3;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockBreakEvent;

import java.util.List;

/** Fires triggers: collects the rules that apply, builds the context and runs them. Main thread only. */
public final class RuleDispatcher {

    public static final String BREAK = "break";
    public static final String RESET = "reset";

    private RuleDispatcher() {
    }

    /** A player broke a block that {@code step} placed. */
    public static void fireBreak(BlockBreakEvent event, Mine mine, CompiledMine compiled, ResetPlan.StepRef step) {
        Block block = event.getBlock();
        String blockType = BukkitAdapter.asBlockType(block.getType()).id();
        List<CompiledRule> rules = compiled.rules().forBlock(BREAK, step, blockType);
        if (rules.isEmpty())
            return;
        RuleContext ctx = new RuleContext(BREAK, mine, compiled, step.variant(), event.getPlayer(),
                block.getLocation(), blockType, event);
        RuleEvaluator.run(rules, ctx);
    }

    /** A reset with this plan just finished. */
    public static void fireReset(Mine mine, CompiledMine compiled, ResetPlan plan) {
        List<CompiledRule> rules = compiled.rules().forPlan(RESET, plan);
        if (rules.isEmpty())
            return;
        RuleContext ctx = new RuleContext(RESET, mine, compiled, plan.variants().isEmpty() ? null
                : plan.variants().getFirst(), null, center(compiled, plan), null, null);
        RuleEvaluator.run(rules, ctx);
    }

    /** Center of the first region the plan filled (or of the mine's first region). */
    private static Location center(CompiledMine compiled, ResetPlan plan) {
        CompiledMine.CompiledRegion region = plan.steps().stream()
                .map(compiled::step)
                .flatMap(java.util.Optional::stream)
                .map(CompiledMine.CompiledStep::region)
                .findFirst()
                .orElseGet(() -> compiled.regions().values().iterator().next());
        Vector3 center = region.region().getCenter();
        return new Location(BukkitAdapter.adapt(region.world()), center.x(), center.y(), center.z());
    }
}
