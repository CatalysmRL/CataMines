package me.catalysmrl.catamines.items;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.hooks.ItemHook;
import me.catalysmrl.catamines.items.hooks.ItemsAdderHook;
import me.catalysmrl.catamines.items.hooks.MMOItemsHook;
import me.catalysmrl.catamines.items.hooks.NexoHook;
import me.catalysmrl.catamines.items.hooks.OraxenHook;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * Items of other plugins by their own ids: {@code itemsadder:namespace:id}, {@code oraxen:id}, {@code nexo:id} and
 * {@code mmoitems:TYPE:ID}, and their blocks ({@code oraxen:ruby_ore}, {@code mmoitems:N}). Each plugin's {@link ItemHook} is only created while that plugin is enabled, so its
 * classes are never loaded without it. Main thread only.
 */
public final class ItemHooks {

    public enum Hook {
        ITEMSADDER("itemsadder", "ItemsAdder", "itemsadder:namespace:id", "itemsadder:namespace:id"),
        ORAXEN("oraxen", "Oraxen", "oraxen:id", "oraxen:id"),
        NEXO("nexo", "Nexo", "nexo:id", "nexo:id"),
        MMOITEMS("mmoitems", "MMOItems", "mmoitems:TYPE:ID", "mmoitems:N");

        private final String prefix;
        private final String plugin;
        private final String example;
        private final String blockExample;

        Hook(String prefix, String plugin, String example, String blockExample) {
            this.prefix = prefix;
            this.plugin = plugin;
            this.example = example;
            this.blockExample = blockExample;
        }

        public String pluginName() {
            return plugin;
        }

        private boolean enabled() {
            return Bukkit.getPluginManager().isPluginEnabled(plugin);
        }

        /** A new hook; only call while the plugin is enabled. */
        private ItemHook newHook() {
            return switch (this) {
                case ITEMSADDER -> new ItemsAdderHook();
                case ORAXEN -> new OraxenHook();
                case NEXO -> new NexoHook();
                case MMOITEMS -> new MMOItemsHook();
            };
        }
    }

    private static final Map<Hook, ItemHook> HOOKS = new EnumMap<>(Hook.class);
    private static boolean warned;
    private static volatile List<String> blockIds = List.of();

    private ItemHooks() {
    }

    /** The hook if its plugin is enabled, else null. */
    private static @Nullable ItemHook hook(Hook hook) {
        if (!hook.enabled())
            return null;
        return HOOKS.computeIfAbsent(hook, Hook::newHook);
    }

    /** The plugin an item text belongs to ({@code nexo:ruby}), or null for vanilla and library items. */
    public static @Nullable Hook hookOf(String input) {
        String trimmed = input.trim();
        int colon = trimmed.indexOf(':');
        if (colon <= 0)
            return null;
        String prefix = trimmed.substring(0, colon).toLowerCase(Locale.ROOT);
        for (Hook hook : Hook.values()) {
            if (hook.prefix.equals(prefix))
                return hook;
        }
        return null;
    }

    /**
     * A fresh item (amount 1) from its plugin.
     *
     * @throws IllegalArgumentException if the plugin isn't there or doesn't have the item
     */
    public static ItemStack create(String input) {
        Hook hook = hookOf(input);
        if (hook == null)
            throw new IllegalArgumentException("not an item of another plugin");
        String id = id(input);
        if (id.isEmpty() || (hook == Hook.MMOITEMS && id.indexOf(':') <= 0))
            throw new IllegalArgumentException("write it like " + hook.example);
        ItemHook items = hook(hook);
        if (items == null)
            throw new IllegalArgumentException(hook.plugin + " isn't installed");
        ItemStack item;
        try {
            item = items.create(id);
        } catch (RuntimeException | LinkageError e) {
            warnOnce(hook, e);
            throw new IllegalArgumentException("couldn't get it from " + hook.plugin + " (see the console)");
        }
        if (item == null || item.getType().isAir())
            throw new IllegalArgumentException("no " + hook.plugin + " item '" + id + "' (if " + hook.plugin
                    + " is still loading its items, the mine starts once it's done)");
        ItemStack copy = item.clone();
        copy.setAmount(1);
        return copy;
    }

    /** The id of an item from one of these plugins, like {@code nexo:ruby}; null for other items. */
    public static @Nullable String idOf(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir())
            return null;
        for (Hook hook : Hook.values()) {
            String id = idOf(hook, item);
            if (id != null)
                return hook.prefix + ":" + id;
        }
        return null;
    }

    /** Whether {@code item} is the plugin item {@code wanted} ({@code nexo:ruby}), whatever its damage or name. */
    public static boolean matches(@Nullable ItemStack item, String wanted) {
        Hook hook = hookOf(wanted);
        if (hook == null || item == null || item.getType().isAir())
            return false;
        String id = idOf(hook, item);
        if (id == null)
            return false;
        String want = id(wanted);
        // ItemsAdder ids may be written without their namespace
        return id.equalsIgnoreCase(want) || (hook == Hook.ITEMSADDER && want.indexOf(':') < 0
                && id.substring(id.indexOf(':') + 1).equalsIgnoreCase(want));
    }

    /**
     * The vanilla block state a plugin block ({@code oraxen:ruby_ore}) is placed as, like
     * {@code minecraft:note_block[instrument=basedrum,note=3,powered=false]}; null if {@code input} isn't one.
     *
     * @throws IllegalArgumentException if the plugin isn't there or doesn't have the block
     */
    public static @Nullable String blockState(String input) {
        Hook hook = hookOf(input);
        if (hook == null)
            return null;
        String id = id(input);
        if (id.isEmpty() || id.matches(".*[\\[\\]{}|\\s].*"))
            throw new IllegalArgumentException("write it like " + hook.blockExample);
        ItemHook blocks = hook(hook);
        if (blocks == null)
            throw new IllegalArgumentException(hook.plugin + " isn't installed");
        BlockData data;
        try {
            data = blocks.block(id);
        } catch (RuntimeException | LinkageError e) {
            warnOnce(hook, e);
            throw new IllegalArgumentException("couldn't get it from " + hook.plugin + " (see the console)");
        }
        if (data == null)
            throw new IllegalArgumentException("no " + hook.plugin + " block '" + id + "'" + (hook == Hook.MMOITEMS
                    ? "" : " (if " + hook.plugin + " is still loading its items, the mine starts once it's done)"));
        return data.getAsString();
    }

    /** The item of a plugin block ({@code oraxen:ruby_ore}) for menus, or null. */
    public static @Nullable ItemStack blockItem(String input) {
        Hook hook = hookOf(input);
        ItemHook blocks = hook == null ? null : hook(hook);
        if (blocks == null)
            return null;
        try {
            ItemStack item = blocks.blockItem(id(input));
            return item == null || item.getType().isAir() ? null : item.clone();
        } catch (RuntimeException | LinkageError e) {
            warnOnce(hook, e);
            return null;
        }
    }

    /** The id of the plugin block in the world at {@code block}, like {@code oraxen:ruby_ore}; null for others. */
    public static @Nullable String blockIdAt(Block block) {
        for (Hook hook : Hook.values()) {
            ItemHook blocks = hook(hook);
            if (blocks == null)
                continue;
            try {
                String id = blocks.blockIdAt(block);
                if (id != null)
                    return hook.prefix + ":" + id;
            } catch (RuntimeException | LinkageError e) {
                warnOnce(hook, e);
            }
        }
        return null;
    }

    /** The id of the plugin block this item places, like {@code oraxen:ruby_ore}; null for other items. */
    public static @Nullable String blockIdOf(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir())
            return null;
        for (Hook hook : Hook.values()) {
            ItemHook blocks = hook(hook);
            if (blocks == null)
                continue;
            try {
                String id = blocks.blockIdOf(item);
                if (id != null)
                    return hook.prefix + ":" + id;
            } catch (RuntimeException | LinkageError e) {
                warnOnce(hook, e);
            }
        }
        return null;
    }

    /** The ids of all plugin blocks ({@code oraxen:ruby_ore}), as of the last {@link #refreshBlockIds}. Any thread. */
    public static List<String> blockIds() {
        return blockIds;
    }

    /** Reads the ids of all plugin blocks again (once the plugins loaded their items). */
    public static void refreshBlockIds() {
        List<String> ids = new ArrayList<>();
        for (Hook hook : Hook.values()) {
            ItemHook blocks = hook(hook);
            if (blocks == null)
                continue;
            try {
                for (String id : blocks.blockIds())
                    ids.add(hook.prefix + ":" + id);
            } catch (RuntimeException | LinkageError e) {
                warnOnce(hook, e);
            }
        }
        ids.sort(null);
        blockIds = List.copyOf(ids);
    }


    private static @Nullable String idOf(Hook hook, ItemStack item) {
        ItemHook items = hook(hook);
        if (items == null)
            return null;
        try {
            return items.idOf(item);
        } catch (RuntimeException | LinkageError e) {
            warnOnce(hook, e);
            return null;
        }
    }

    /**
     * Runs {@code loaded} on the main thread once a plugin that loads its items after the server started (ItemsAdder,
     * Oraxen, Nexo) is done, so mines using its items work without a reload.
     */
    public static void whenItemsLoad(Plugin plugin, Runnable loaded) {
        for (Hook hook : Hook.values()) {
            ItemHook items = hook(hook);
            if (items == null)
                continue;
            try {
                Class<? extends Event> event = items.loadedEvent();
                if (event == null)
                    continue;
                Bukkit.getPluginManager().registerEvent(event, new Listener() {
                }, EventPriority.MONITOR, (listener, fired) -> {
                    if (event.isInstance(fired))
                        Bukkit.getScheduler().runTask(plugin, loaded);
                }, plugin);
            } catch (RuntimeException | LinkageError e) {
                // A version without that event: try again a little later instead
                warnOnce(hook, e);
                Bukkit.getScheduler().runTaskLater(plugin, loaded, 20 * 30);
            }
        }
    }

    private static String id(String input) {
        String trimmed = input.trim();
        return trimmed.substring(trimmed.indexOf(':') + 1).trim();
    }

    private static void warnOnce(Hook hook, Throwable e) {
        if (warned)
            return;
        warned = true;
        CataMines.getInstance().getLogger().log(Level.WARNING, "Could not use the items of " + hook.plugin
                + " (this version may not be supported yet)", e);
    }
}
