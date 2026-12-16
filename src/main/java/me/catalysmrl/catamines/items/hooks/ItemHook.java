package me.catalysmrl.catamines.items.hooks;

import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

/**
 * Items and blocks of one other plugin. Implementations use that plugin's API: only create one while it's enabled.
 * <p>
 * The plugins' blocks are vanilla block states the resource pack shows differently (note blocks, tripwire, mushroom
 * blocks), so a mine places them like any other block and the plugin recognizes them by that state.
 */
public interface ItemHook {

    /** The item with this id (without the {@code nexo:} prefix), or null if there's none. */
    @Nullable ItemStack create(String id);

    /** This plugin's id of the item (without the prefix), or null if it isn't one of its items. */
    @Nullable String idOf(ItemStack item);

    /** The event the plugin fires once its items are loaded, or null if they're ready when it's enabled. */
    default @Nullable Class<? extends Event> loadedEvent() {
        return null;
    }

    /** The vanilla block state of the plugin's block {@code id}, or null if it has no such block. */
    default @Nullable BlockData block(String id) {
        return null;
    }

    /** The item of the block {@code id}, for menus. */
    default @Nullable ItemStack blockItem(String id) {
        return create(id);
    }

    /** The id of the plugin's block that is in the world at {@code block}, or null. */
    default @Nullable String blockIdAt(Block block) {
        return null;
    }

    /** The id of the plugin's block this item places, or null. */
    default @Nullable String blockIdOf(ItemStack item) {
        return null;
    }

    /** The ids of all its blocks. */
    default Collection<String> blockIds() {
        return List.of();
    }
}
