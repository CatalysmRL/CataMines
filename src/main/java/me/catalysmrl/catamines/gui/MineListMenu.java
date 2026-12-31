package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineOrders.Sort;
import me.catalysmrl.catamines.runtime.MineRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /cm gui}: every mine, with blocks left and the next reset. The bar has a search, which mines are shown (kept
 * until the player logs out), their order (kept for good) and a button for a new mine. In a player's own order, right
 * click picks a mine up to put it somewhere else and shift click moves it by one.
 */
public final class MineListMenu extends PagedMenu<String> {

    private enum Show { ALL, WORLD, PROBLEMS }

    /** Slots in the navigation bar. There's no back button here, so the left side is free. */
    private static final int SEARCH = 0, SHOW = 1;

    /** Which mines each player looks at. Main thread only. */
    private static final Map<UUID, Show> SHOWN = new HashMap<>();

    private String search = "";
    /** The mine being moved to another place, until the next click on one. */
    private @Nullable String moving;

    public MineListMenu(CataMines plugin, Player player) {
        super(plugin, player, null);
    }

    static void forget(Player player) {
        SHOWN.remove(player.getUniqueId());
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_LIST.component(player);
    }

    @Override
    protected boolean live() {
        return true;
    }

    @Override
    protected List<String> entries() {
        return plugin.getMineOrders().sorted(player.getUniqueId(), plugin.getMineRegistry().newestFirst()).stream()
                .filter(this::shown).toList();
    }

    private Show show() {
        return SHOWN.getOrDefault(player.getUniqueId(), Show.ALL);
    }

    private Sort sort() {
        return plugin.getMineOrders().sort(player.getUniqueId());
    }

    private boolean shown(String name) {
        Mine mine = plugin.getMineRegistry().get(name).orElse(null);
        boolean matches = switch (show()) {
            case ALL -> true;
            case WORLD -> mine != null && mine.definition().regions().values().stream()
                    .anyMatch(region -> player.getWorld().getName().equals(region.world()));
            case PROBLEMS -> mine == null || !plugin.getResetter().problems(mine).isEmpty();
        };
        if (!matches || search.isEmpty())
            return matches;
        String displayName = mine == null ? "" : PlainTextComponentSerializer.plainText()
                .serialize(MineMenus.displayName(mine, player));
        return (name + "\n" + displayName).toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT));
    }

    @Override
    protected void draw() {
        if (moving != null && (sort() != Sort.CUSTOM || !plugin.getMineRegistry().fileNames().contains(moving)))
            moving = null;
        super.draw();
        set(bar() + SEARCH, Icons.glow(Icons.item(Material.SPYGLASS, Icons.LIST_SEARCH, player,
                search.isEmpty() ? "-" : search), !search.isEmpty()), type -> {
            if (isDrop(type)) {
                search = "";
                refresh();
            } else {
                ask(Message.GUI_PROMPT_SEARCH, Input.text(search).orEmpty(), answer -> search = answer.trim());
            }
        });
        Show show = show();
        set(bar() + SHOW, Icons.glow(Icons.item(Material.ENDER_EYE, Icons.LIST_SHOW, player, (switch (show) {
            case ALL -> Message.GUI_SHOW_ALL;
            case WORLD -> Message.GUI_SHOW_WORLD;
            case PROBLEMS -> Message.GUI_SHOW_PROBLEMS;
        }).component(player)), show != Show.ALL), type -> {
            SHOWN.put(player.getUniqueId(), pick(show, Show.values(), type));
            refresh();
        });
        orderButton();
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.LIST_ADD, player), type -> {
            if (allowed("create", "*"))
                askThen(Message.GUI_PROMPT_MINE_NAME,
                        Input.text(null), name -> create(name.trim(), type.isRightClick()));
        });
    }

    private void orderButton() {
        if (moving != null) {
            set(bar() + ROLL, Icons.glow(Icons.item(Material.HOPPER, Icons.LIST_MOVING, player, moving), true),
                    type -> {
                        moving = null;
                        refresh();
                    });
            return;
        }
        Sort sort = sort();
        Component text = (switch (sort) {
            case NEWEST -> Message.GUI_SORT_NEWEST;
            case OLDEST -> Message.GUI_SORT_OLDEST;
            case NAME -> Message.GUI_SORT_NAME;
            case CUSTOM -> Message.GUI_SORT_CUSTOM;
        }).component(player);
        set(bar() + ROLL, Icons.item(Material.HOPPER, sort == Sort.CUSTOM ? Icons.LIST_SORT_CUSTOM : Icons.LIST_SORT,
                player, text), type -> {
            plugin.getMineOrders().sort(player.getUniqueId(), pick(sort, Sort.values(), type),
                    plugin.getMineRegistry().newestFirst());
            refresh();
        });
    }

    private static boolean isDrop(ClickType type) {
        return type == ClickType.DROP || type == ClickType.CONTROL_DROP;
    }

    /** Left click: the next one, right click: the previous one, Q: the first one (the default). */
    private static <E extends Enum<E>> E pick(E current, E[] values, ClickType type) {
        if (isDrop(type))
            return values[0];
        return values[Math.floorMod(current.ordinal() + (type.isRightClick() ? -1 : 1), values.length)];
    }

    /** Creates a mine with {@code /cm create} and opens it. */
    private void create(String name, boolean clipboard) {
        MineRegistry registry = plugin.getMineRegistry();
        if (!MineReader.NAME.matcher(name).matches())
            Message.CREATE_INVALID_NAME.send(player);
        else if (registry.contains(name))
            Message.CREATE_MINE_EXISTS.send(player, name);
        else if (command("create", name, "create " + name + (clipboard ? " clipboard" : ""))
                && registry.get(name).isPresent()) {
            new MineMenu(plugin, player, this, name).open();
            return;
        }
        reopenLater();
    }

    @Override
    protected ItemStack icon(String name) {
        return Icons.glow(mineIcon(name), name.equals(moving));
    }

    private ItemStack mineIcon(String name) {
        Mine mine = plugin.getMineRegistry().get(name).orElse(null);
        if (mine == null)
            return Icons.item(Material.BARRIER, Icons.LIST_MINE_BROKEN, player, name);
        List<String> problems = plugin.getResetter().problems(mine);
        if (!problems.isEmpty()) {
            return Icons.item(Material.RED_STAINED_GLASS, Icons.LIST_MINE_SUSPENDED, player, name,
                    MineMenus.displayName(mine, player), problems.size());
        }
        return Icons.item(MineMenus.icon(mine.definition()), Icons.LIST_MINE, player, name,
                MineMenus.displayName(mine, player), Math.round(mine.state().remainingPercent()),
                MineMenus.nextReset(plugin, mine));
    }

    @Override
    protected Click click(String name) {
        return type -> {
            if (moving != null) {
                String moved = moving;
                moving = null;
                move(moved, name);
                return;
            }
            if (sort() == Sort.CUSTOM && type.isShiftClick()) {
                List<String> mines = entries();
                int to = mines.indexOf(name) + (type.isLeftClick() ? -1 : 1);
                if (to >= 0 && to < mines.size())
                    move(name, mines.get(to));
            } else if (sort() == Sort.CUSTOM && type.isRightClick()) {
                moving = name;
                refresh();
            } else if (plugin.getMineRegistry().get(name).isPresent()) {
                new MineMenu(plugin, player, this, name).open();
            }
        };
    }

    private void move(String mine, String to) {
        plugin.getMineOrders().move(player.getUniqueId(), mine, to, plugin.getMineRegistry().newestFirst());
        refresh();
    }
}
