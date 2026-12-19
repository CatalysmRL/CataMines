package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.api.event.CataMinePlayerEnterEvent;
import me.catalysmrl.catamines.api.event.CataMinePlayerLeaveEvent;
import me.catalysmrl.catamines.apiimpl.MineView;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.rules.CompiledRule;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code on-enter} and {@code on-leave}: which mines each player is in, updated when they move to another block,
 * teleport, respawn or join. Rules with {@code distance} watch the area that many blocks around the mine instead.
 * Only mines with such rules are looked at. Leaving the server doesn't count as leaving
 * the mine.
 */
public final class PresenceListener implements Listener {

    private final MineRegistry registry;
    private final MineResetter resetter;
    /** The mines (with enter/leave rules) and areas around them each player was in at the last check. */
    private final Map<UUID, Set<Area>> inside = new HashMap<>();
    /** For the API's enter/leave events: the mines each player was in at the last check (only while listened to). */
    private final Map<UUID, Set<String>> inMines = new HashMap<>();

    public PresenceListener(MineRegistry registry, MineResetter resetter) {
        this.registry = registry;
        this.resetter = resetter;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ() && from.getWorld() == to.getWorld())
            return; // looking around or moving inside a block
        update(event.getPlayer(), to);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        update(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        update(event.getPlayer(), event.getRespawnLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        update(event.getPlayer(), event.getPlayer().getLocation());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        inside.remove(event.getPlayer().getUniqueId());
        inMines.remove(event.getPlayer().getUniqueId());
    }

    /**
     * Fires enter/leave rules for the mines (and areas around them) the player came into or left by going to
     * {@code location}.
     */
    private void update(Player player, Location location) {
        Set<Area> before = inside.getOrDefault(player.getUniqueId(), Set.of());
        Set<Area> now = new HashSet<>();
        Map<String, Mine> mines = new HashMap<>();
        Map<String, CompiledMine> watched = new HashMap<>();
        Set<Area> watchedAreas = new HashSet<>();
        boolean api = apiListened();
        Set<String> nowIn = new HashSet<>();
        for (Mine mine : registry.all()) {
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            if (api && compiled.contains(location))
                nowIn.add(mine.name());
            if (!compiled.rules().has(RuleDispatcher.ENTER) && !compiled.rules().has(RuleDispatcher.LEAVE))
                continue;
            mines.put(mine.name(), mine);
            watched.put(mine.name(), compiled);
            ResetPlan plan = mine.currentPlan();
            Set<Area> areas = new HashSet<>();
            for (String trigger : List.of(RuleDispatcher.ENTER, RuleDispatcher.LEAVE))
                addAreas(mine.name(), compiled.rules().forPlan(trigger, plan), areas);
            for (Area area : areas) {
                watchedAreas.add(area);
                if (area.distance() == 0 ? compiled.contains(location, area.regions())
                        : compiled.isNear(location, area.distance(), area.regions()))
                    now.add(area);
            }
        }
        if (now.isEmpty())
            inside.remove(player.getUniqueId());
        else
            inside.put(player.getUniqueId(), now);
        // The rules see the player where they're going. Leaving comes first, from the inside out (closer before
        // further, single regions before the whole mine); entering from the outside in.
        before.stream()
                .filter(area -> !now.contains(area) && watchedAreas.contains(area))
                .sorted(INSIDE_OUT)
                .forEach(area -> RuleDispatcher.firePresence(RuleDispatcher.LEAVE, mines.get(area.mine()),
                        watched.get(area.mine()), player, location, area.distance(), area.regions()));
        now.stream()
                .filter(area -> !before.contains(area))
                .sorted(INSIDE_OUT.reversed())
                .forEach(area -> RuleDispatcher.firePresence(RuleDispatcher.ENTER, mines.get(area.mine()),
                        watched.get(area.mine()), player, location, area.distance(), area.regions()));
        apiEvents(player, location, api, nowIn);
    }

    /** Whether another plugin listens to the API's enter or leave event. */
    private static boolean apiListened() {
        return CataMinePlayerEnterEvent.getHandlerList().getRegisteredListeners().length > 0
                || CataMinePlayerLeaveEvent.getHandlerList().getRegisteredListeners().length > 0;
    }

    /** The API's enter/leave events, for every mine: leaving first, then entering. */
    private void apiEvents(Player player, Location location, boolean api, Set<String> nowIn) {
        if (!api) {
            inMines.clear(); // nobody listens: start fresh once someone does
            return;
        }
        Set<String> wasIn = inMines.getOrDefault(player.getUniqueId(), Set.of());
        if (nowIn.isEmpty())
            inMines.remove(player.getUniqueId());
        else
            inMines.put(player.getUniqueId(), nowIn);
        for (String name : wasIn) {
            if (!nowIn.contains(name))
                registry.get(name).ifPresent(mine -> new CataMinePlayerLeaveEvent(player, MineView.of(mine),
                        location).callEvent());
        }
        for (String name : nowIn) {
            if (!wasIn.contains(name))
                registry.get(name).ifPresent(mine -> new CataMinePlayerEnterEvent(player, MineView.of(mine),
                        location).callEvent());
        }
    }

    /** The areas these rules watch, also the rules a {@code - delay} line holds back. */
    private static void addAreas(String mine, List<CompiledRule> rules, Set<Area> areas) {
        for (CompiledRule rule : rules) {
            if (rule.following().isEmpty())
                areas.add(new Area(mine, rule.regions(), rule.distance()));
            else
                addAreas(mine, rule.following(), areas);
        }
    }

    private static final Comparator<Area> INSIDE_OUT = Comparator.comparingInt(Area::distance)
            .thenComparing(area -> area.regions().isEmpty());

    /**
     * A mine, or some of its regions ({@code regions}, empty for all), or the area {@code distance} blocks around
     * them.
     */
    private record Area(String mine, List<String> regions, int distance) {
    }
}
