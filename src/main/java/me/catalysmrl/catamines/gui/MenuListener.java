package me.catalysmrl.catamines.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;

/** Routes clicks to {@link Menu}s, keeps items in place, takes chat answers and redraws live menus. */
public final class MenuListener implements Listener {

    private final Plugin plugin;

    public MenuListener(Plugin plugin) {
        this.plugin = plugin;
        // Live menus (blocks left) redraw every second while someone has them open, and when a countdown changes
        Bukkit.getScheduler().runTaskTimer(plugin, MenuListener::refreshLive, 20L, 20L);
    }

    /** Redraws the open menus that show live values (countdowns, blocks left). */
    public static void refreshLive() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu && menu.isLive())
                menu.refresh();
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder(false);
        if (!(holder instanceof Menu menu))
            return;
        // Nothing moves in or out of a menu (shift-clicks from the own inventory included)
        event.setCancelled(true);
        if (event.getClickedInventory() == event.getView().getTopInventory())
            menu.click(event.getRawSlot(), event.getClick());
        else if (event.getClickedInventory() != null && event.getCurrentItem() != null)
            menu.clickOwnItem(event.getCurrentItem(), event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu)
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (ChatInput.answer(plugin, event.getPlayer(), text))
            event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ChatInput.forget(event.getPlayer());
        ChatForm.forget(event.getPlayer());
        Menu.forget(event.getPlayer());
    }
}
