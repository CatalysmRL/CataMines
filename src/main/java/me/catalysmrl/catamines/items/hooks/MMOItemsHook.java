package me.catalysmrl.catamines.items.hooks;

import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.block.CustomBlock;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Locale;

/**
 * MMOItems: {@code mmoitems:TYPE:ID} for items, {@code mmoitems:N} for its custom blocks (numbered 1 to 160). Its
 * items are ready once it's enabled.
 */
public final class MMOItemsHook implements ItemHook {

    @Override
    public @Nullable ItemStack create(String id) {
        int colon = id.indexOf(':');
        if (colon <= 0)
            return null;
        String type = id.substring(0, colon);
        String name = id.substring(colon + 1);
        ItemStack item = MMOItems.plugin.getItem(type.toUpperCase(Locale.ROOT), name.toUpperCase(Locale.ROOT));
        return item != null ? item : MMOItems.plugin.getItem(type, name);
    }

    @Override
    public @Nullable String idOf(ItemStack item) {
        String type = MMOItems.getTypeName(item);
        String id = MMOItems.getID(item);
        return type == null || id == null ? null : type + ":" + id;
    }

    private static @Nullable CustomBlock customBlock(String id) {
        try {
            return MMOItems.plugin.getCustomBlocks().getBlock(Integer.parseInt(id.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public @Nullable BlockData block(String id) {
        CustomBlock block = customBlock(id);
        return block == null ? null : block.getState().getBlockData();
    }

    @Override
    public @Nullable ItemStack blockItem(String id) {
        CustomBlock block = customBlock(id);
        return block == null ? null : block.getItem();
    }

    @Override
    public @Nullable String blockIdAt(Block block) {
        return MMOItems.plugin.getCustomBlocks().getFromBlock(block.getBlockData())
                .map(custom -> String.valueOf(custom.getId())).orElse(null);
    }

    @Override
    public @Nullable String blockIdOf(ItemStack item) {
        String id = MMOItems.getID(item);
        if (id == null)
            return null;
        for (CustomBlock block : MMOItems.plugin.getCustomBlocks().getAll()) {
            if (id.equals(MMOItems.getID(block.getItem())))
                return String.valueOf(block.getId());
        }
        return null;
    }

    @Override
    public Collection<String> blockIds() {
        return MMOItems.plugin.getCustomBlocks().getBlockIds().stream().map(String::valueOf).toList();
    }
}
