package de.c4t4lysm.catamines.listeners;

import de.c4t4lysm.catamines.CataMines;
import de.c4t4lysm.catamines.utils.NewVersionNotice;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public class PlayerJoinListener implements Listener {

    /** Wait a moment, so the messages come after the join message and what other plugins show on join. */
    private static final long DELAY_TICKS = 40L;

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission("catamines.*")) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(CataMines.getInstance(), () -> {
            if (!player.isOnline()) {
                return;
            }
            CataMines plugin = CataMines.getInstance();
            if (plugin.updateAvailable && plugin.getConfig().getBoolean("announceUpdate", true)) {
                player.sendMessage(CataMines.PREFIX + "An update for CataMines v2 is available: §a" + plugin.availableVersion
                        + "§7 (you have " + plugin.getDescription().getVersion() + ").\n"
                        + "§7Download it from: §ahttps://spigotmc.org/resources/96457/");
            }
            if (NewVersionNotice.applies()) {
                NewVersionNotice.send(player);
            }
        }, DELAY_TICKS);
    }

}
