package me.catalysmrl.catamines.items.hooks;

import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Items of one other plugin. Implementations use that plugin's API: only create one while it's enabled. */
public interface ItemHook {

    /** The item with this id (without the {@code nexo:} prefix), or null if there's none. */
    @Nullable ItemStack create(String id);

    /** This plugin's id of the item (without the prefix), or null if it isn't one of its items. */
    @Nullable String idOf(ItemStack item);

    /** The event the plugin fires once its items are loaded, or null if they're ready when it's enabled. */
    default @Nullable Class<? extends Event> loadedEvent() {
        return null;
    }
}
