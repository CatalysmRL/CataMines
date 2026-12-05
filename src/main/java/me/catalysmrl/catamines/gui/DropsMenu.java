package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * The custom drops of one block in a block list (v2's loot table). Click an item in your inventory to add it: plain
 * items are stored by id, anything with a name, lore, enchantments and so on is saved to the item library first, so
 * it survives Minecraft updates. Per drop: left click types the amount, right click the chance, shift click switches
 * Fortune, Q removes it. The lever switches whether the vanilla drops stay. Conditions ({@code if:}) are shown but
 * edited in the mine file. Needs {@code catamines.set} ({@code catamines.unset} to remove).
 */
public final class DropsMenu extends PagedMenu<Integer> {

    private static final Pattern AMOUNT = Pattern.compile("(\\d{1,4})(?:\\s*-\\s*(\\d{1,4}))?");

    private final String mine;
    private final String variant;
    private final int stepIndex;
    private final String block;

    public DropsMenu(CataMines plugin, Player player, Menu parent, String mine, String variant, int stepIndex,
            String block) {
        super(plugin, player, parent);
        this.mine = mine;
        this.variant = variant;
        this.stepIndex = stepIndex;
        this.block = block;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_DROPS.component(player, block.length() > 24 ? block.substring(0, 21) + "..." : block);
    }

    private Optional<BlockEntry> entry() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition)
                .map(d -> d.variants().get(variant))
                .filter(v -> stepIndex < v.steps().size())
                .map(v -> v.steps().get(stepIndex).content())
                .filter(c -> c instanceof Step.Blocks)
                .map(c -> (Step.Blocks) c)
                .filter(b -> b.indexOf(block) >= 0)
                .map(b -> b.entries().get(b.indexOf(block)));
    }

    private Drops drops() {
        return entry().map(BlockEntry::drops).orElse(Drops.NONE);
    }

    @Override
    protected List<Integer> entries() {
        return IntStream.range(0, drops().items().size()).boxed().toList();
    }

    @Override
    protected void draw() {
        if (entry().isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        boolean replace = drops().replace();
        set(bar() + 7, Icons.item(replace ? Material.LEVER : Material.REDSTONE_TORCH, Icons.DROPS_VANILLA, player,
                (replace ? Message.GUI_DROPS_REPLACED : Message.GUI_DROPS_KEPT).component(player)),
                type -> editDrops("set", "vanilla drops", d -> d.withReplace(!d.replace())));
        set(bar() + 8, Icons.item(Material.BOOK, Icons.DROPS_HELP, player), null);
    }

    @Override
    protected ItemStack icon(Integer index) {
        Drops.Item drop = drops().items().get(index);
        ItemStack item;
        try {
            item = plugin.getItemLibrary().create(drop.item());
        } catch (IllegalArgumentException e) {
            item = new ItemStack(Material.BARRIER);
        }
        String amount = drop.min() == drop.max() ? String.valueOf(drop.min()) : drop.min() + "-" + drop.max();
        Component conditions = drop.conditions().isEmpty() ? Message.GUI_DROP_NO_CONDITIONS.component(player)
                : Component.text(String.join(", ", drop.conditions()));
        ItemStack icon = Icons.item(item, Icons.DROP, player, name(item, drop), amount, MineMenus.number(drop.chance()),
                (drop.fortune() ? Message.GUI_ON : Message.GUI_OFF).component(player), conditions);
        icon.setAmount(Math.clamp(drop.max(), 1, icon.getMaxStackSize()));
        return icon;
    }

    /** The item's own name (custom or the translated vanilla one), with its library name if it has one. */
    private Component name(ItemStack item, Drops.Item drop) {
        ItemMeta meta = item.getItemMeta();
        Component name = meta != null && meta.hasDisplayName() ? meta.displayName() : Component.translatable(item);
        return drop.item().startsWith(ItemLibrary.PREFIX)
                ? name.append(Component.text(" (" + drop.item() + ")")) : name;
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            Drops.Item drop = index < drops().items().size() ? drops().items().get(index) : null;
            if (drop == null)
                return;
            switch (type) {
                case LEFT -> {
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_AMOUNT, answer -> {
                            Matcher m = AMOUNT.matcher(answer.trim());
                            int min = m.matches() ? Integer.parseInt(m.group(1)) : 0;
                            int max = m.matches() && m.group(2) != null ? Integer.parseInt(m.group(2)) : min;
                            if (min < 1 || max < min)
                                Message.GUI_INVALID_AMOUNT.send(player, answer);
                            else
                                editItem(index, "amount " + answer, drop.withAmount(min, max));
                        });
                }
                case RIGHT -> {
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_DROP_CHANCE, answer -> {
                            Double chance = MineMenus.parsePositive(answer);
                            if (chance == null || chance > 100)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                editItem(index, "chance " + MineMenus.number(chance), drop.withChance(chance));
                        });
                }
                case SHIFT_LEFT, SHIFT_RIGHT -> editItem(index, "fortune", drop.withFortune(!drop.fortune()));
                case DROP, CONTROL_DROP -> editDrops("unset", "remove " + drop.item(), d -> d.without(index));
                default -> {
                }
            }
        };
    }

    /** Adds an item from the player's inventory as a drop. */
    @Override
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        if (!allowed("set", mine))
            return false;
        String id = itemId(item);
        if (id == null)
            return false;
        int amount = Math.max(1, item.getAmount());
        editDrops("set", "add " + id, d -> d.withAdded(new Drops.Item(id, amount, amount,
                Drops.Item.DEFAULT_CHANCE, false, List.of())));
        return true;
    }

    /**
     * How a drop refers to the item: a plain item by its id ({@code diamond}); anything with extra data is saved to
     * the item library first and referred to as {@code @<mine>-drop-<n>}.
     */
    private @Nullable String itemId(ItemStack item) {
        ItemStack plain = new ItemStack(item.getType());
        ItemStack one = item.clone();
        one.setAmount(1);
        if (one.isSimilar(plain))
            return item.getType().getKey().asMinimalString();
        ItemLibrary library = plugin.getItemLibrary();
        String base = mine.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_") + "-drop-";
        int n = 1;
        while (library.get(base + n) != null)
            n++;
        try {
            library.save(base + n, one);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save library item " + base + n, e);
            Message.COMMAND_ERROR.send(player, base + n);
            return null;
        }
        Message.GUI_DROP_SAVED.send(player, base + n);
        return ItemLibrary.PREFIX + base + n;
    }

    private void editItem(int index, String what, Drops.Item item) {
        editDrops("set", what, d -> index < d.items().size() ? d.withItem(index, item) : d);
    }

    private void editDrops(String permission, String what, UnaryOperator<Drops> change) {
        editMine(mine, permission, "variant " + variant + " step " + (stepIndex + 1) + " " + block + " drops " + what,
                d -> {
                    Variant v = d.variants().get(variant);
                    if (v == null || stepIndex >= v.steps().size()
                            || !(v.steps().get(stepIndex).content() instanceof Step.Blocks blocks))
                        return d;
                    int index = blocks.indexOf(block);
                    if (index < 0)
                        return d;
                    List<BlockEntry> entries = new java.util.ArrayList<>(blocks.entries());
                    entries.set(index, entries.get(index).withDrops(change.apply(entries.get(index).drops())));
                    return d.withVariant(variant, v.withStep(stepIndex,
                            v.steps().get(stepIndex).withContent(new Step.Blocks(entries))));
                });
    }
}
