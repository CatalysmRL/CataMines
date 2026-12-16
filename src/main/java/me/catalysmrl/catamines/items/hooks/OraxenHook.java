package me.catalysmrl.catamines.items.hooks;

import io.th0rgal.oraxen.api.OraxenItems;
import io.th0rgal.oraxen.api.events.OraxenItemsLoadedEvent;
import io.th0rgal.oraxen.items.ItemBuilder;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Oraxen: {@code oraxen:id}. */
public final class OraxenHook implements ItemHook {

    @Override
    public @Nullable ItemStack create(String id) {
        ItemBuilder builder = OraxenItems.getItemById(id);
        return builder == null ? null : builder.build();
    }

    @Override
    public @Nullable String idOf(ItemStack item) {
        return OraxenItems.getIdByItem(item);
    }

    @Override
    public Class<? extends Event> loadedEvent() {
        return OraxenItemsLoadedEvent.class;
    }
}
