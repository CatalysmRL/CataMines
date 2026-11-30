package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.world.WorldLoadEvent;

/**
 * Counts blocks broken in mines and resets a mine once it drops below its {@code reset.remaining-below}.
 * <p>
 * Only blocks inside regions filled by the last reset count. Blocks placed or removed by other means (explosions,
 * pistons, WorldEdit) aren't tracked; the count is corrected on the next reset.
 */
public final class MineListener implements Listener {

    private final MineRegistry registry;
    private final MineResetter resetter;

    public MineListener(MineRegistry registry, MineResetter resetter) {
        this.registry = registry;
        this.resetter = resetter;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Location location = event.getBlock().getLocation();
        for (Mine mine : registry.all()) {
            if (mine.isResetting())
                continue;
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            boolean placedByLastReset = mine.state().lastPlan().placedBy(compiled.definition(), region -> {
                CompiledMine.CompiledRegion r = compiled.regions().get(region);
                return r != null && r.contains(location);
            }).isPresent();
            if (!placedByLastReset)
                continue;

            mine.state().blockBroken();
            Double threshold = mine.definition().reset().remainingBelow();
            if (threshold != null && mine.state().remainingPercent() < threshold)
                resetter.reset(mine).exceptionally(e -> null);
            return;
        }
    }

    /** A mine in a world that loads late (e.g. Multiverse) couldn't compile before; let it try again. */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        resetter.clearCache();
    }
}
