package me.catalysmrl.catamines.gui;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.registry.state.Property;
import com.sk89q.worldedit.world.block.BaseBlock;
import com.sk89q.worldedit.world.block.BlockState;
import me.catalysmrl.catamines.worldedit.BlockStrings;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.enginehub.linbus.stream.LinBinaryIO;
import org.enginehub.linbus.tree.LinRootEntry;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;

/** Block strings for the block list menu: from an item in the inventory, or from a block in the world. */
final class BlockSources {

    private BlockSources() {
    }

    /**
     * The block the item places, with a head's skin, a chest's items and the like (see
     * {@link BlockStrings#fromItem}). Just the block type if the item's data can't be read. A block of another
     * plugin by its id ({@code oraxen:ruby_ore}).
     */
    static String fromItem(ItemStack item) {
        String pluginBlock = me.catalysmrl.catamines.items.ItemHooks.blockIdOf(item);
        if (pluginBlock != null)
            return pluginBlock;
        String id = item.getType().getKey().asMinimalString();
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(
                new ByteArrayInputStream(item.serializeAsBytes())))) {
            return BlockStrings.fromItem(LinBinaryIO.readUsing(in, LinRootEntry::readFrom).value(), id);
        } catch (IOException | RuntimeException e) {
            return id;
        }
    }

    /**
     * The block exactly as it is: its states (those that aren't the default) and its NBT. A block of another plugin
     * by its id. Main thread only.
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    static String fromWorld(Block block) {
        String pluginBlock = me.catalysmrl.catamines.items.ItemHooks.blockIdAt(block);
        if (pluginBlock != null)
            return pluginBlock;
        BaseBlock full = BukkitAdapter.adapt(block.getWorld()).getFullBlock(BukkitAdapter.asBlockVector(
                block.getLocation()));
        BlockState state = full.toImmutableState();
        BlockState defaults = state.getBlockType().getDefaultState();
        Map<String, String> states = new LinkedHashMap<>();
        for (Map.Entry<Property<?>, Object> entry : state.getStates().entrySet()) {
            if (!Objects.equals(entry.getValue(), defaults.getState((Property) entry.getKey())))
                states.put(entry.getKey().getName(), String.valueOf(entry.getValue()).toLowerCase(Locale.ROOT));
        }
        return BlockStrings.fromWorld(state.getBlockType().id(), states, full.getNbt());
    }
}
