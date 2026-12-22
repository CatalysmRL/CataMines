package me.catalysmrl.catamines.reset;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Players can't mine or build in mines that have problems (suspended, or their file can't be read): without its rules
 * and custom drops a mine would hand out vanilla ones. Creative mode and the bypass permission still can.
 */
public final class SuspendedMines implements Listener {

    private static final String RELOAD = "catamines.reload";
    private static final int MAX_CACHED = 500;

    private final MineRegistry registry;
    private final MineResetter resetter;
    private final File schematicsDir;
    /** Shapes by definition; empty if the region itself is the problem. */
    private final Map<RegionDefinition, Optional<Region>> shapes = new HashMap<>();

    public SuspendedMines(MineRegistry registry, MineResetter resetter, File schematicsDir) {
        this.registry = registry;
        this.resetter = resetter;
        this.schematicsDir = schematicsDir;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        protect(event, event.getPlayer(), event.getBlock().getLocation());
    }

    /** Placed blocks aren't remembered while a mine is suspended: they'd count as mine blocks later. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        protect(event, event.getPlayer(), event.getBlockPlaced().getLocation());
    }

    private void protect(Cancellable event, Player player, Location location) {
        String mine = suspendedAt(location);
        if (mine == null || player.getGameMode() == GameMode.CREATIVE
                || player.hasPermission(MineListener.BYPASS_REQUIREMENTS))
            return;
        event.setCancelled(true);
        ActionBars.send(player, player.hasPermission(RELOAD) ? Message.MINE_SUSPENDED_ADMIN.component(player, mine)
                : Message.MINE_SUSPENDED.component(player));
    }

    /** The suspended mine at {@code location}; null if there's none, or a working mine is there too. */
    private @Nullable String suspendedAt(Location location) {
        String found = null;
        for (Mine mine : registry.all()) {
            try {
                if (resetter.compile(mine).contains(location))
                    return null;
            } catch (CompiledMine.CompileException e) {
                if (found == null && contains(mine.definition().regions().values(), location))
                    found = mine.name();
            }
        }
        if (found != null)
            return found;
        for (Map.Entry<String, Collection<RegionDefinition>> broken : registry.brokenRegions().entrySet()) {
            if (contains(broken.getValue(), location))
                return broken.getKey();
        }
        return null;
    }

    private boolean contains(Collection<RegionDefinition> regions, Location location) {
        BlockVector3 at = BlockVector3.at(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        for (RegionDefinition definition : regions) {
            if (!definition.world().equals(location.getWorld().getName()))
                continue;
            if (shapes.size() > MAX_CACHED)
                shapes.clear();
            if (shapes.computeIfAbsent(definition, d -> Optional.ofNullable(
                    CompiledMine.shape(d, location.getWorld(), schematicsDir))).filter(r -> r.contains(at)).isPresent())
                return true;
        }
        return false;
    }
}
