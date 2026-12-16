package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.Xp;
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
 * it survives Minecraft updates. Per drop: left click types the chance, right click the amount, shift left click
 * switches Fortune, shift right click edits its conditions ({@code if:}), F its rules ({@code on-drop}), Q removes
 * it. The lever switches whether the vanilla drops stay, the comparator how items are picked (each on its own or by
 * weight), the anvil the block's own weight.
 * Needs {@code catamines.set} ({@code catamines.unset} to remove).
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

    /** Four rows of drops; the row below holds the block's own buttons. */
    @Override
    protected int perPage() {
        return 36;
    }

    @Override
    protected int fillerStart() {
        return bar() - 9;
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
        Drops drops = drops();
        // This block's own number: its weight among the step's blocks
        double total = plugin.getMineRegistry().get(mine).map(Mine::definition)
                .map(d -> RuleScope.step(d, variant, stepIndex))
                .map(s -> s.content() instanceof Step.Blocks b ? b.totalWeight() : 0.0).orElse(0.0);
        double weight = entry().orElseThrow().weight();
        set(bar() - 9, MineMenus.oddsButton(player, Message.GUI_ODDS_WHAT_BLOCK, MineMenus.Odds.WEIGHT, weight, total),
                type -> MineMenus.oddsButtonClick(this, player, mine, MineMenus.Odds.WEIGHT, weight, type, 1,
                        Double.MAX_VALUE, typed -> editMine(mine, "set", "variant " + variant + " step "
                                + (stepIndex + 1) + " " + block + " " + MineMenus.number(typed),
                                d -> RuleScope.withEntry(d, variant, stepIndex, block, e -> e.withWeight(typed)))));
        boolean replace = drops.replace();
        set(bar() + 6, Icons.item(replace ? Material.LEVER : Material.REDSTONE_TORCH, Icons.DROPS_VANILLA, player,
                (replace ? Message.GUI_DROPS_REPLACED : Message.GUI_DROPS_KEPT).component(player)),
                type -> editDrops("set", "vanilla drops", d -> d.withReplace(!d.replace())));
        BlockEntry.MatchBy matchBy = entry().orElseThrow().matchBy();
        set(bar() - 7, Icons.item(Material.SPYGLASS, Icons.DROPS_MATCH_BY, player,
                matchBy.name().toLowerCase(java.util.Locale.ROOT), switch (matchBy) {
                    case TYPE -> Message.GUI_MATCH_TYPE.component(player);
                    case STATES -> Message.GUI_MATCH_STATES.component(player);
                    case NBT -> Message.GUI_MATCH_NBT.component(player);
                }), type -> {
                    BlockEntry.MatchBy[] modes = BlockEntry.MatchBy.values();
                    int step = type.isRightClick() ? modes.length - 1 : 1;
                    BlockEntry.MatchBy next = modes[(matchBy.ordinal() + step) % modes.length];
                    editMine(mine, "set", "variant " + variant + " step " + (stepIndex + 1) + " " + block
                            + " match-by " + next.name().toLowerCase(java.util.Locale.ROOT),
                            d -> RuleScope.withEntry(d, variant, stepIndex, block, e -> e.withMatchBy(next)));
                });
        BlockEntry current = entry().orElseThrow();
        set(bar() - 5, Icons.item(Material.IRON_PICKAXE, Icons.DROPS_HARDNESS, player,
                MineMenus.number(current.hardness())), type -> {
                    if (type.isRightClick()) {
                        editEntry("hardness 1", e -> e.withHardness(BlockEntry.DEFAULT_HARDNESS));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_HARDNESS, answer -> {
                            Double typed = MineMenus.parsePositive(answer);
                            if (typed == null || typed < 0.01 || typed > 1000)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                editEntry("hardness " + MineMenus.number(typed), e -> e.withHardness(typed));
                        });
                    }
                });
        set(bar() - 3, Icons.item(Material.MACE, Icons.DROPS_HITS, player, String.valueOf(current.hits())), type -> {
            if (type.isRightClick()) {
                editEntry("hits 1", e -> e.withHits(BlockEntry.DEFAULT_HITS));
            } else if (allowed("set", mine)) {
                ask(Message.GUI_PROMPT_HITS, answer -> {
                    Double typed = MineMenus.parsePositive(answer);
                    if (typed == null || typed != Math.floor(typed) || typed > 10000)
                        Message.GUI_INVALID_NUMBER.send(player, answer);
                    else
                        editEntry("hits " + typed.intValue(), e -> e.withHits(typed.intValue()));
                });
            }
        });
        Xp mineXp = plugin.getMineRegistry().get(mine).map(m -> plugin.getResetter().effective(m).settings().xp())
                .orElse(null);
        Component xpText = current.xp() != null ? Component.text(current.xp().toString())
                : Message.GUI_XP_FROM_MINE.component(player, mineXp == null ? Xp.VANILLA.toString() : mineXp.toString());
        set(bar() - 1, Icons.glow(Icons.item(Material.EXPERIENCE_BOTTLE, Icons.DROPS_XP, player, xpText),
                current.xp() != null), type -> {
                    if (type.isRightClick()) {
                        editEntry("xp default", e -> e.withXp(null));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_XP, answer -> {
                            try {
                                Xp typed = Xp.parse(answer);
                                editEntry("xp " + typed, e -> e.withXp(typed));
                            } catch (IllegalArgumentException e) {
                                Message.GUI_INVALID_XP.send(player, answer);
                            }
                        });
                    }
                });
        RollMode roll = drops.roll();
        set(bar() + 7, Icons.item(Material.COMPARATOR, Icons.DROPS_ROLL, player, roll.toString(),
                MineMenus.rollDescription(roll, MineMenus.Group.DROPS, player)), type -> {
            RollMode next = MineMenus.nextRoll(roll, type, MineMenus.Group.DROPS, drops.items().size());
            if (!next.equals(roll))
                editDrops("set", "roll " + next, d -> d.withRoll(next));
        });
        set(bar() + 8, Icons.item(Material.BOOK, Icons.DROPS_HELP, player), null);
    }

    @Override
    protected ItemStack icon(Integer index) {
        Drops.Item drop = drops().items().get(index);
        ItemStack item;
        try {
            item = drop.table() ? new ItemStack(Material.CHEST) : plugin.getItemLibrary().create(drop.item());
        } catch (IllegalArgumentException e) {
            item = new ItemStack(Material.BARRIER);
        }
        String amount = drop.amountText();
        Component conditions = drop.conditions().isEmpty() ? Message.GUI_DROP_NO_CONDITIONS.component(player)
                : Component.text(String.join(", ", drop.conditions()));
        Drops drops = drops();
        double total = drops.items().stream().mapToDouble(Drops.Item::chance).sum();
        Component odds = drop.chanceMath() != null ? Component.text(drop.chanceMath())
                : MineMenus.Odds.of(drops.roll(), MineMenus.Group.DROPS).text(drop.chance(), total, player);
        ItemStack icon = Icons.item(item, Icons.DROP, player, name(item, drop), amount, odds,
                (drop.fortune() ? Message.GUI_ON : Message.GUI_OFF).component(player), conditions,
                MineMenus.ruleCount(drop.triggers()));
        icon.setAmount(Math.clamp(drop.max(), 1, icon.getMaxStackSize()));
        return icon;
    }

    /** The item's own name (custom or the translated vanilla one), with its library name if it has one. */
    private Component name(ItemStack item, Drops.Item drop) {
        if (drop.table())
            return Message.GUI_DROP_TABLE.component(player, drop.item());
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
                case RIGHT -> {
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
                case LEFT -> MineMenus.askOdds(this, mine, MineMenus.Odds.of(drops().roll(), MineMenus.Group.DROPS),
                        100, chance -> editItem(index, "chance " + MineMenus.number(chance), drop.withChance(chance)));
                case SHIFT_LEFT -> {
                    if (!drop.table()) // tables have no Fortune, their items do
                        editItem(index, "fortune", drop.withFortune(!drop.fortune()));
                }
                case SHIFT_RIGHT -> conditions(index, drop);
                case SWAP_OFFHAND -> {
                    if (!drop.table())
                        new RuleListMenu(plugin, player, this, mine,
                                RuleScope.drop(variant, stepIndex, block, index), Drops.Item.DROP,
                                Component.text(drop.item())).open();
                }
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
     * the item library first and referred to as {@code @<mine>-drop-<n>}. Items of ItemsAdder, Oraxen, Nexo and MMOItems
     * use their own id ({@code nexo:ruby}).
     */
    private @Nullable String itemId(ItemStack item) {
        ItemStack plain = new ItemStack(item.getType());
        ItemStack one = item.clone();
        one.setAmount(1);
        if (one.isSimilar(plain))
            return item.getType().getKey().asMinimalString();
        String hooked = me.catalysmrl.catamines.items.ItemHooks.idOf(one);
        if (hooked != null) // another plugin's item: by its own id, so changes in that plugin carry over
            return hooked;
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

    /** Opens the conditions ({@code if:}) of a drop: it only drops when all of them hold. */
    private void conditions(int index, Drops.Item drop) {
        LinesMenu.Kind kind = new LinesMenu.Kind(Message.GUI_TITLE_DROP_CONDITIONS.component(player, drop.item()),
                Icons.CONDITION_ADD, Message.GUI_PROMPT_CONDITION, 0, null, "set");
        new LinesMenu(plugin, player, this, mine, kind,
                "variant " + variant + " step " + (stepIndex + 1) + " " + block + " drop " + (index + 1) + " if",
                d -> {
                    BlockEntry e = RuleScope.entry(d, variant, stepIndex, block);
                    return e == null || index >= e.drops().items().size() ? null
                            : e.drops().items().get(index).conditions();
                },
                (d, lines) -> RuleScope.withEntry(d, variant, stepIndex, block, e -> index >= e.drops().items().size()
                        ? e : e.withDrops(e.drops().withItem(index, e.drops().items().get(index).withConditions(lines)))))
                .open();
    }

    private void editEntry(String what, UnaryOperator<BlockEntry> change) {
        editMine(mine, "set", "variant " + variant + " step " + (stepIndex + 1) + " " + block + " " + what,
                d -> RuleScope.withEntry(d, variant, stepIndex, block, change));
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
