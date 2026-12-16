package me.catalysmrl.catamines.items.hooks;

import com.nexomc.nexo.api.NexoBlocks;
import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.api.events.NexoItemsLoadedEvent;
import com.nexomc.nexo.items.ItemBuilder;
import com.nexomc.nexo.mechanics.custom_block.CustomBlockMechanic;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

/** Nexo: {@code nexo:id}, for items and blocks. */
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

    @Override
    public @Nullable BlockData block(String id) {
        return NexoBlocks.isCustomBlock(id) ? NexoBlocks.blockData(id) : null;
    }

    @Override
    public @Nullable String blockIdAt(Block block) {
        CustomBlockMechanic mechanic = NexoBlocks.customBlockMechanic(block);
        return mechanic == null ? null : mechanic.getItemID();
    }

    @Override
    public @Nullable String blockIdOf(ItemStack item) {
        String id = NexoItems.idFromItem(item);
        return id != null && NexoBlocks.isCustomBlock(id) ? id : null;
    }

    @Override
    public Collection<String> blockIds() {
        return List.of(NexoBlocks.blockIDs());
    }
}
