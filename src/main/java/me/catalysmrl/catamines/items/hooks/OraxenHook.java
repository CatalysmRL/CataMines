package me.catalysmrl.catamines.items.hooks;

import io.th0rgal.oraxen.api.OraxenBlocks;
import io.th0rgal.oraxen.api.OraxenItems;
import io.th0rgal.oraxen.api.events.OraxenItemsLoadedEvent;
import io.th0rgal.oraxen.items.ItemBuilder;
import io.th0rgal.oraxen.mechanics.Mechanic;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/** Oraxen: {@code oraxen:id}, for items and blocks. */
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

    @Override
    public @Nullable BlockData block(String id) {
        return OraxenBlocks.isOraxenBlock(id) ? OraxenBlocks.getOraxenBlockData(id) : null;
    }

    @Override
    public @Nullable String blockIdAt(Block block) {
        Mechanic mechanic = OraxenBlocks.getOraxenBlock(block.getBlockData());
        return mechanic == null ? null : mechanic.getItemID();
    }

    @Override
    public @Nullable String blockIdOf(ItemStack item) {
        String id = OraxenItems.getIdByItem(item);
        return id != null && OraxenBlocks.isOraxenBlock(id) ? id : null;
    }

    @Override
    public Collection<String> blockIds() {
        return OraxenBlocks.getBlockIDs();
    }
}
