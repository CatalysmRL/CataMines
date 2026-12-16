package me.catalysmrl.catamines.items.hooks;

import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.api.events.NexoItemsLoadedEvent;
import com.nexomc.nexo.items.ItemBuilder;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Nexo: {@code nexo:id}. */
public final class NexoHook implements ItemHook {

    @Override
    public @Nullable ItemStack create(String id) {
        ItemBuilder builder = NexoItems.itemFromId(id);
        return builder == null ? null : builder.build();
    }

    @Override
    public @Nullable String idOf(ItemStack item) {
        return NexoItems.idFromItem(item);
    }

    @Override
    public Class<? extends Event> loadedEvent() {
        return NexoItemsLoadedEvent.class;
    }
}
