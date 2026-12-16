package me.catalysmrl.catamines.items.hooks;

import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** MMOItems: {@code mmoitems:TYPE:ID}. Its items are ready once it's enabled. */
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
}
