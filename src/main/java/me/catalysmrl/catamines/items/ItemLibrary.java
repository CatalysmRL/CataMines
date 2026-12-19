package me.catalysmrl.catamines.items;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Named items in {@code items.yml}, saved from a player's hand ({@code /cm item save}) and used anywhere an item is
 * expected as {@code @name}. Saved items use Paper's item serialization (with the data version, so Minecraft upgrades
 * them on updates); hand-written entries in {@code /give} syntax work too. Main thread only.
 */
public final class ItemLibrary {

    public static final String PREFIX = "@";
    public static final Pattern NAME = Pattern.compile("[a-z0-9_-]+");

    /**
     * A library item: either saved in-game ({@code stored}, Paper's item serialization, which records the data
     * version and is upgraded by Minecraft itself on updates) or written by hand ({@code giveSyntax}).
     */
    public record Entry(@Nullable ItemStack stored, @Nullable String giveSyntax) {

        /** For lists: the item in {@code /give} syntax. */
        public String display() {
            return giveSyntax != null ? giveSyntax : toGiveSyntax(stored);
        }
    }

    private final File file;
    private final Logger logger;
    private final Map<String, Entry> entries = new TreeMap<>();
    /** Parsed items; cleared when the library changes. */
    private final Map<String, ItemStack> parsed = new TreeMap<>();
    private final List<String> problems = new ArrayList<>();

    public ItemLibrary(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    /** (Re)reads {@code items.yml}. Problems are logged and kept for {@link #problems()}. */
    public void load() {
        entries.clear();
        parsed.clear();
        problems.clear();
        if (!file.exists()) {
            // An empty file with its explanation, like drop-tables.yml and rules.yml
            try {
                file.getParentFile().mkdirs();
                write();
            } catch (IOException e) {
                logger.warning("Could not create items.yml: " + e.getMessage());
            }
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            problems.add("items.yml: " + e.getMessage());
            logger.warning("Could not read items.yml: " + e.getMessage());
            return;
        }
        ConfigurationSection items = yaml.getConfigurationSection("items");
        if (items == null)
            return;
        for (String name : items.getKeys(false)) {
            String path = "items." + name;
            // "name: <give syntax>", "name: {item: <give syntax>}" or "name: {item: <serialized item>}"
            String itemPath = items.isConfigurationSection(name) ? name + ".item" : name;
            if (!NAME.matcher(name).matches()) {
                problems.add(path + ": name may only contain a-z, 0-9, - and _");
            } else if (items.isItemStack(itemPath)) {
                ItemStack stored = items.getItemStack(itemPath);
                if (stored == null || stored.getType().isAir()) {
                    problems.add(path + ".item: couldn't be loaded");
                } else {
                    entries.put(name, new Entry(stored, null));
                    parsed.put(name, stored);
                }
            } else if (items.isString(itemPath) && !items.getString(itemPath).isBlank()) {
                String item = items.getString(itemPath);
                entries.put(name, new Entry(null, item));
                try {
                    parsed.put(name, Bukkit.getItemFactory().createItemStack(item));
                } catch (IllegalArgumentException e) {
                    problems.add(path + ".item: isn't a valid item (" + e.getMessage() + ")");
                }
            } else {
                problems.add(path + ".item: is required (save one with /cm item save " + name + ")");
            }
        }
        problems.forEach(problem -> logger.warning(problem));
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }

    /** Names, sorted. */
    public List<String> names() {
        return List.copyOf(entries.keySet());
    }

    public @Nullable Entry get(String name) {
        return entries.get(name.toLowerCase(Locale.ROOT));
    }

    /** Saves an item (one of it) under a name with Paper's item serialization, replacing an item of that name. */
    public void save(String name, ItemStack item) throws IOException {
        ItemStack one = item.clone();
        one.setAmount(1);
        entries.put(name.toLowerCase(Locale.ROOT), new Entry(one, null));
        parsed.put(name.toLowerCase(Locale.ROOT), one);
        write();
    }

    /** @return whether there was such an item */
    public boolean delete(String name) throws IOException {
        if (entries.remove(name.toLowerCase(Locale.ROOT)) == null)
            return false;
        parsed.remove(name.toLowerCase(Locale.ROOT));
        write();
        return true;
    }

    /**
     * An item from {@code /give} syntax, a library reference ({@code @name}) or another plugin's item
     * ({@code nexo:ruby}, see {@link ItemHooks}). Always a fresh copy with amount 1.
     *
     * @throws IllegalArgumentException if the syntax is invalid or there's no such library item
     */
    public ItemStack create(String input) {
        String trimmed = input.trim();
        if (trimmed.startsWith(PREFIX)) {
            String name = trimmed.substring(PREFIX.length()).toLowerCase(Locale.ROOT);
            ItemStack item = parsed.get(name);
            if (item == null) {
                throw new IllegalArgumentException(entries.containsKey(name)
                        ? "library item '" + name + "' is broken, see /cm reload"
                        : "no library item '" + name + "'" + (entries.isEmpty() ? " (save one with /cm item save)"
                        : " (items: " + String.join(", ", entries.keySet()) + ")"));
            }
            ItemStack copy = item.clone();
            copy.setAmount(1);
            return copy;
        }
        if (ItemHooks.hookOf(trimmed) != null)
            return ItemHooks.create(trimmed);
        return Bukkit.getItemFactory().createItemStack(trimmed);
    }

    /**
     * An item as a CataMines 2 mine file saved it: Bukkit's item map, either the old form ({@code type},
     * {@code amount}, {@code meta}) or Paper's newer one ({@code DataVersion}, {@code id}, {@code count},
     * {@code components}). A plain item stays plain ({@code diamond}); one with a name, lore, enchantments and the
     * like is saved here under {@code name} and referenced as {@code @name}, so Minecraft updates it with the server.
     */
    public me.catalysmrl.catamines.model.yaml.V2Migrator.Item importV2(Map<?, ?> serialized, String name) {
        ItemStack item = fromBukkitMap(serialized);
        String give = toGiveSyntax(item);
        if (give.equals(item.getType().getKey().asMinimalString()))
            return new me.catalysmrl.catamines.model.yaml.V2Migrator.Item(give, item.getAmount());
        // The same item may already be there (the mine was converted before); otherwise find a free name
        String free = name;
        for (int n = 2; entries.containsKey(free); n++) {
            Entry existing = entries.get(free);
            if (existing.stored() != null && existing.stored().isSimilar(item))
                break;
            free = name + "-" + n;
        }
        try {
            if (!entries.containsKey(free))
                save(free, item);
        } catch (IOException e) {
            logger.warning("Could not save item " + free + " to items.yml: " + e.getMessage());
            return new me.catalysmrl.catamines.model.yaml.V2Migrator.Item(give, item.getAmount());
        }
        return new me.catalysmrl.catamines.model.yaml.V2Migrator.Item(PREFIX + free, item.getAmount());
    }

    private static ItemStack fromBukkitMap(Map<?, ?> serialized) {
        // CataMines 2 saved the map without the class marker Bukkit needs to read it back as an item
        Map<Object, Object> marked = new java.util.LinkedHashMap<>();
        marked.put("==", "org.bukkit.inventory.ItemStack");
        serialized.forEach((key, value) -> {
            if (!"==".equals(key))
                marked.put(key, value);
        });
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            // Let Bukkit read it the way it was written, nested item meta included
            yaml.loadFromString(new org.yaml.snakeyaml.Yaml().dump(Map.of("item", marked)));
        } catch (InvalidConfigurationException e) {
            throw new IllegalArgumentException("unreadable item");
        }
        ItemStack item;
        try {
            item = yaml.getItemStack("item");
        } catch (RuntimeException e) {
            item = null;
        }
        if (item == null || item.getType().isAir())
            throw new IllegalArgumentException("unknown item "
                    + (serialized.get("type") != null ? serialized.get("type") : serialized.get("id")));
        return item;
    }

    /** The item in vanilla {@code /give} syntax: {@code diamond_sword[enchantments={sharpness:5}]}. */
    public static String toGiveSyntax(ItemStack item) {
        String id = item.getType().getKey().asMinimalString();
        ItemMeta meta = item.getItemMeta();
        String components = meta == null ? "" : meta.getAsComponentString();
        return components.equals("[]") ? id : id + components;
    }

    private void write() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of(
                "Items saved with /cm item save <name>. Use them in mine files as \"@name\", e.g. item: \"@rare_pickaxe\".",
                "To change an item, hold the new version and save it again under the same name."));
        yaml.set("format-version", 1);
        entries.forEach((name, entry) -> yaml.set("items." + name + ".item",
                entry.stored() != null ? entry.stored() : entry.giveSyntax()));
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        yaml.save(temp);
        if (!temp.renameTo(file)) {
            java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
