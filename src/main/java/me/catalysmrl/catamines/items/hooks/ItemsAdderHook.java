package me.catalysmrl.catamines.items.hooks;

import dev.lone.itemsadder.api.CustomBlock;
import dev.lone.itemsadder.api.CustomStack;
import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/** ItemsAdder: {@code itemsadder:namespace:id}, for items and blocks. */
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

    @Override
    public @Nullable BlockData block(String id) {
        return CustomBlock.isInRegistry(id) ? CustomBlock.getBaseBlockData(id) : null;
    }

    @Override
    public @Nullable String blockIdAt(Block block) {
        CustomBlock custom = CustomBlock.byAlreadyPlaced(block);
        return custom == null ? null : custom.getNamespacedID();
    }

    @Override
    public @Nullable String blockIdOf(ItemStack item) {
        CustomStack stack = CustomStack.byItemStack(item);
        return stack != null && stack.isBlock() ? stack.getNamespacedID() : null;
    }

    @Override
    public Collection<String> blockIds() {
        return CustomBlock.getNamespacedIdsInRegistry();
    }
}
