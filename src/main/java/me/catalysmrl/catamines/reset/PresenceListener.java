package me.catalysmrl.catamines.reset;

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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code on-enter} and {@code on-leave}: which mines each player is in, updated when they move to another block,
 * teleport, respawn or join. Only mines with such rules are looked at. Leaving the server doesn't count as leaving
 * the mine.
 */
public final class PresenceListener implements Listener {

    private final MineRegistry registry;
    private final MineResetter resetter;
    /** Names of the mines (with enter/leave rules) each player was in at the last check. */
    private final Map<UUID, Set<String>> inside = new HashMap<>();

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
    }

    /** Fires enter/leave rules for the mines the player came into or left by going to {@code location}. */
    private void update(Player player, Location location) {
        Set<String> before = inside.getOrDefault(player.getUniqueId(), Set.of());
        Set<String> now = new HashSet<>();
        Map<String, CompiledMine> watched = new HashMap<>();
        for (Mine mine : registry.all()) {
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            if (!compiled.rules().has(RuleDispatcher.ENTER) && !compiled.rules().has(RuleDispatcher.LEAVE))
                continue;
            watched.put(mine.name(), compiled);
            if (compiled.contains(location))
                now.add(mine.name());
        }
        if (now.isEmpty())
            inside.remove(player.getUniqueId());
        else
            inside.put(player.getUniqueId(), now);
        // The rules see the player where they're going
        for (String name : before) {
            if (!now.contains(name) && watched.containsKey(name))
                registry.get(name).ifPresent(mine -> RuleDispatcher.firePresence(RuleDispatcher.LEAVE, mine,
                        watched.get(name), player, location));
        }
        for (String name : now) {
            if (!before.contains(name))
                registry.get(name).ifPresent(mine -> RuleDispatcher.firePresence(RuleDispatcher.ENTER, mine,
                        watched.get(name), player, location));
        }
    }
}
