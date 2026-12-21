package me.catalysmrl.catamines.worldguard;

import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.regions.Polygonal2DRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.managers.storage.StorageException;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * WorldGuard regions for mines, one per mine region, named {@code catamines_<mine>_<region>}. They're only made on
 * request ({@code /cm worldguard}); once a mine has them, they follow the mine: a changed shape, a rename, a new
 * region and deleting the mine. Their flags, members and priority stay as admins set them.
 * Only use when WorldGuard is installed.
 */
public final class MineRegions implements MineRegistry.ChangeListener {

    /** What {@link #create} did. */
    public record Result(List<String> created, List<String> updated) {
    }

    private final CataMines plugin;

    public MineRegions(CataMines plugin) {
        this.plugin = plugin;
    }

    public static String id(String mine, String region) {
        return ("catamines_" + mine + "_" + region).toLowerCase(Locale.ROOT);
    }

    /**
     * Creates the mine's WorldGuard regions with the flags and priority from config.yml, or updates the shape of
     * those that exist (keeping their flags). Main thread only.
     */
    public Result create(Mine mine) throws CompiledMine.CompileException {
        return apply(mine, mine.definition());
    }

    /** Removes the mine's WorldGuard regions. @return the ids removed */
    public List<String> remove(MineDefinition definition) {
        List<String> removed = new ArrayList<>();
        for (String id : ids(definition)) {
            for (RegionManager manager : managers()) {
                if (manager.getRegion(id) != null) {
                    manager.removeRegion(id);
                    removed.add(id);
                    save(manager);
                }
            }
        }
        return removed;
    }

    /** The ids of the mine's WorldGuard regions that exist. */
    public List<String> existing(MineDefinition definition) {
        List<String> found = new ArrayList<>();
        for (String id : ids(definition)) {
            if (find(id) != null)
                found.add(id);
        }
        return found;
    }

    @Override
    public void changed(Mine mine, MineDefinition before) {
        follow(mine, before);
    }

    @Override
    public void renamed(Mine mine, MineDefinition before) {
        follow(mine, before);
    }

    @Override
    public void deleted(MineDefinition definition) {
        remove(definition);
    }

    /** Moves the regions along with a changed or renamed mine, if it has any. */
    private void follow(Mine mine, MineDefinition before) {
        if (before.name().equals(mine.name()) && before.regions().equals(mine.definition().regions()))
            return; // not the shape: blocks, settings, ...
        if (existing(before).isEmpty())
            return;
        try {
            apply(mine, before);
        } catch (CompiledMine.CompileException e) {
            plugin.getLogger().warning("Couldn't update the WorldGuard regions of mine " + mine.name() + ": "
                    + String.join("; ", e.problems()));
        }
    }

    /**
     * Gives the mine one WorldGuard region per mine region. A region that existed before ({@code before}'s ids)
     * keeps its flags; a new one copies them from another region of the mine, or gets the config's. Regions of
     * {@code before} that are gone are removed.
     */
    private Result apply(Mine mine, MineDefinition before) throws CompiledMine.CompileException {
        CompiledMine compiled = plugin.getResetter().compile(mine);
        Map<String, ProtectedRegion> old = new LinkedHashMap<>();
        Map<String, RegionManager> oldManagers = new LinkedHashMap<>();
        for (String id : ids(before)) {
            for (RegionManager manager : managers()) {
                ProtectedRegion region = manager.getRegion(id);
                if (region != null) {
                    old.put(id, region);
                    oldManagers.put(id, manager);
                }
            }
        }
        ProtectedRegion template = old.values().stream().findFirst().orElse(null);
        // One region gone and one new: it was renamed, so it keeps its own flags
        Set<String> gone = new HashSet<>(before.regions().keySet());
        gone.removeAll(mine.definition().regions().keySet());
        Set<String> added = new HashSet<>(mine.definition().regions().keySet());
        added.removeAll(before.regions().keySet());
        Map<String, String> renamedFrom = gone.size() == 1 && added.size() == 1
                ? Map.of(added.iterator().next(), gone.iterator().next()) : Map.of();

        List<String> created = new ArrayList<>();
        List<String> updated = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        for (CompiledMine.CompiledRegion region : compiled.regions().values()) {
            String id = id(mine.name(), region.name());
            String oldId = id(before.name(), renamedFrom.getOrDefault(region.name(), region.name()));
            RegionManager manager = WorldGuard.getInstance().getPlatform().getRegionContainer().get(region.world());
            if (manager == null)
                continue; // WorldGuard is off in that world
            ProtectedRegion shaped = shape(id, region.region());
            ProtectedRegion previous = old.get(oldId);
            if (previous == null)
                previous = manager.getRegion(id); // made by hand under this name, or by /cm worldguard before
            if (previous != null) {
                shaped.copyFrom(previous);
                updated.add(id);
            } else if (template != null) {
                shaped.copyFrom(template);
                created.add(id);
            } else {
                configure(shaped);
                created.add(id);
            }
            manager.addRegion(shaped);
            save(manager);
            kept.add(manager.getName() + "/" + id);
        }
        old.forEach((id, region) -> {
            RegionManager manager = oldManagers.get(id);
            if (!kept.contains(manager.getName() + "/" + id)) { // gone, renamed or moved to another world
                manager.removeRegion(id);
                save(manager);
            }
        });
        return new Result(created, updated);
    }

    /** The exact shape for cuboids and polygons; the box around anything else (cylinders, spheres, schematics). */
    private static ProtectedRegion shape(String id, Region region) {
        if (region instanceof Polygonal2DRegion polygon) {
            List<BlockVector2> points = new ArrayList<>(polygon.getPoints());
            return new ProtectedPolygonalRegion(id, points, polygon.getMinimumY(), polygon.getMaximumY());
        }
        return new ProtectedCuboidRegion(id, region.getMinimumPoint(), region.getMaximumPoint());
    }

    /** Priority and flags from the {@code worldguard:} section of config.yml. */
    private void configure(ProtectedRegion region) {
        region.setPriority(plugin.getConfig().getInt("worldguard.priority", 10));
        // get(), not getConfigurationSection(): for a section only in the jar's defaults (a config.yml from before
        // it existed), that returns a new empty section instead of the default one
        if (!(plugin.getConfig().get("worldguard.flags") instanceof ConfigurationSection flags))
            return;
        for (String name : flags.getKeys(false)) {
            Flag<?> flag = WorldGuard.getInstance().getFlagRegistry().get(name);
            if (flag == null) {
                plugin.getLogger().warning("config.yml worldguard.flags: WorldGuard has no flag " + name);
                continue;
            }
            setFlag(region, flag, String.valueOf(flags.get(name)));
        }
    }

    private <T> void setFlag(ProtectedRegion region, Flag<T> flag, String input) {
        try {
            T value = flag.parseInput(FlagContext.create().setInput(input).setObject("region", region).build());
            region.setFlag(flag, value);
        } catch (InvalidFlagFormat e) {
            plugin.getLogger().warning("config.yml worldguard.flags." + flag.getName() + ": " + e.getMessage());
        }
    }

    private static List<String> ids(MineDefinition definition) {
        return definition.regions().keySet().stream().map(region -> id(definition.name(), region)).toList();
    }

    private static @Nullable ProtectedRegion find(String id) {
        for (RegionManager manager : managers()) {
            ProtectedRegion region = manager.getRegion(id);
            if (region != null)
                return region;
        }
        return null;
    }

    private static List<RegionManager> managers() {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().getLoaded();
    }

    private void save(RegionManager manager) {
        try {
            manager.saveChanges();
        } catch (StorageException e) {
            plugin.getLogger().log(Level.WARNING, "Couldn't save the WorldGuard regions of " + manager.getName(), e);
        }
    }
}
