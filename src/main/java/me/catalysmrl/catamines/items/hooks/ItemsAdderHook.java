package me.catalysmrl.catamines.items.hooks;

import dev.lone.itemsadder.api.CustomStack;
import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** ItemsAdder: {@code itemsadder:namespace:id}. */
public final class ItemsAdderHook implements ItemHook {

    @Override
    public @Nullable ItemStack create(String id) {
        CustomStack stack = CustomStack.getInstance(id);
        return stack == null ? null : stack.getItemStack();
    }

    @Override
    public @Nullable String idOf(ItemStack item) {
        CustomStack stack = CustomStack.byItemStack(item);
        return stack == null ? null : stack.getNamespacedID();
    }

    @Override
    public Class<? extends Event> loadedEvent() {
        return ItemsAdderLoadDataEvent.class;
    }
}
