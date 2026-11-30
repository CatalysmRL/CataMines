package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Block breaks in mines: runs {@code on-break} rules and counts blocks left (resetting a mine once it drops below
 * its {@code reset.remaining-below}).
 * <p>
 * Only blocks inside regions filled by the last reset count. Blocks placed or removed by other means (explosions,
 * pistons, WorldEdit, players placing blocks) aren't told apart; the count is corrected on the next reset.
 */
public final class MineListener implements Listener {

    private final MineRegistry registry;
    private final MineResetter resetter;

    public MineListener(MineRegistry registry, MineResetter resetter) {
        this.registry = registry;
        this.resetter = resetter;
    }

    /** A block of a mine together with the step that placed it. */
    private record Hit(Mine mine, CompiledMine compiled, ResetPlan.StepRef step) {
    }

    /** HIGHEST: after protection plugins decided, but early enough that rules can still change drops. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void runRules(BlockBreakEvent event) {
        Hit hit = find(event.getBlock().getLocation());
        if (hit != null)
            RuleDispatcher.fireBreak(event, hit.mine(), hit.compiled(), hit.step());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void countBlocks(BlockBreakEvent event) {
        Hit hit = find(event.getBlock().getLocation());
        if (hit == null)
            return;
        Mine mine = hit.mine();
        mine.state().blockBroken();
        Double threshold = mine.definition().reset().remainingBelow();
        if (threshold != null && mine.state().remainingPercent() < threshold)
            resetter.reset(mine).exceptionally(e -> null); // problems are logged by the resetter
    }

    private @Nullable Hit find(Location location) {
        for (Mine mine : registry.all()) {
            if (mine.isResetting())
                continue;
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            ResetPlan.StepRef step = mine.state().lastPlan().placedBy(compiled.definition(), region -> {
                CompiledMine.CompiledRegion r = compiled.regions().get(region);
                return r != null && r.contains(location);
            }).orElse(null);
            if (step != null)
                return new Hit(mine, compiled, step);
        }
        return null;
    }

    /** A mine in a world that loads late (e.g. Multiverse) couldn't compile before; let it try again. */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        resetter.clearCache();
    }
}
