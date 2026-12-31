package me.catalysmrl.catamines.gui;

import com.sk89q.worldedit.extension.input.InputParseException;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.VeinSize;
import me.catalysmrl.catamines.model.Xp;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.stream.IntStream;

/**
 * The custom drops of one block in a block list (v2's loot table), or the mine's own drops for every block. Click
 * an item in your inventory to add it: plain items are stored by id, anything with a name, lore, enchantments and so
 * on is saved to the item library first, so it survives Minecraft updates. A click on a
 * drop opens its menu ({@link DropMenu}), F its rules ({@code on-drop}), Q removes it. The comparator switches how
 * items are picked (each on its own or by weight). For a block, the row above the bar holds whether the vanilla drops
 * stay, the vein size, match-by, hardness, hits, experience and glow, and the bar its weight and its rules.
 * Needs {@code catamines.set} ({@code catamines.unset} to remove).
 */
public final class DropsMenu extends PagedMenu<Integer> {

    /**
     * Where drops are kept: a block entry of a {@code blocks:} step, or the mine's own {@code drops:} (block null).
     */
    record Where(@Nullable String variant, int step, @Nullable String block) {

        static final Where MINE = new Where(null, -1, null);

        static Where of(@Nullable String variant, int step, @Nullable String block) {
            return block == null ? MINE : new Where(variant, step, block);
        }

        boolean mine() {
            return block == null;
        }

        /** The drops in a definition, or null if they're gone (a removed block). */
        @Nullable Drops get(MineDefinition definition) {
            if (block == null)
                return definition.drops();
            BlockEntry entry = RuleScope.entry(definition, variant, step, block);
            return entry == null ? null : entry.drops();
        }

        MineDefinition with(MineDefinition definition, UnaryOperator<Drops> change) {
            if (block == null)
                return definition.withDrops(change.apply(definition.drops()));
            return RuleScope.withEntry(definition, variant, step, block, e -> e.withDrops(change.apply(e.drops())));
        }

        /** For the undo history: "variant main step 1 diamond_ore drops", "block-settings sculk drops" or "drops". */
        String describe() {
            return block == null ? "drops" : entryName() + " drops";
        }

        /** For the undo history: "variant main step 1 diamond_ore" or "block-settings sculk". */
        String entryName() {
            return RuleScope.entryName(variant, step, block);
        }

        RuleScope rules(int index) {
            return block == null ? RuleScope.mineDrop(index) : RuleScope.drop(variant, step, block, index);
        }
    }

    private static final int MAX_DEFAULTS_SHOWN = 3;

    private final String mine;
    private Where where;

    public DropsMenu(CataMines plugin, Player player, Menu parent, String mine, String variant, int stepIndex,
            String block) {
        this(plugin, player, parent, mine, Where.of(variant, stepIndex, block));
    }

    /** The mine's own drops, for every block. */
    public static DropsMenu ofMine(CataMines plugin, Player player, Menu parent, String mine) {
        return new DropsMenu(plugin, player, parent, mine, Where.MINE);
    }

    private DropsMenu(CataMines plugin, Player player, Menu parent, String mine, Where where) {
        super(plugin, player, parent);
        this.mine = mine;
        this.where = where;
    }

    @Override
    protected Component title() {
        if (where.mine())
            return Message.GUI_TITLE_MINE_DROPS.component(player, mine);
        String block = where.block();
        return Message.GUI_TITLE_DROPS.component(player, block.length() > 24 ? block.substring(0, 21) + "..." : block);
    }

    private Optional<MineDefinition> definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition);
    }

    private Optional<BlockEntry> entry() {
        return where.mine() ? Optional.empty()
                : definition().map(d -> RuleScope.entry(d, where.variant(), where.step(), where.block()));
    }

    private @Nullable Drops dropsOrNull() {
        return definition().map(where::get).orElse(null);
    }

    private Drops drops() {
        Drops drops = dropsOrNull();
        return drops == null ? Drops.NONE : drops;
    }

    @Override
    protected List<Integer> entries() {
        return IntStream.range(0, drops().items().size()).boxed().toList();
    }

    @Override
    protected void draw() {
        if (dropsOrNull() == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        Drops drops = drops();
        if (!where.mine()) {
            blockButtons();
            boolean replace = drops.replace();
            set(bar() - 6, Icons.item(replace ? Material.LEVER : Material.REDSTONE_TORCH, Icons.DROPS_VANILLA, player,
                    (replace ? Message.GUI_DROPS_REPLACED : Message.GUI_DROPS_KEPT).component(player)),
                    type -> editDrops("set", "vanilla drops", d -> d.withReplace(!d.replace())));
        }
        RollMode roll = drops.roll();
        set(bar() + ROLL, Icons.item(Material.COMPARATOR, Icons.DROPS_ROLL, player, roll.toString(),
                MineMenus.rollDescription(roll, MineMenus.Group.DROPS, player)), type -> {
            RollMode next = MineMenus.nextRoll(roll, type, MineMenus.Group.DROPS, drops.items().size());
            if (next.equals(roll))
                return;
            if (next.kind() == RollMode.Kind.WEIGHTED && drops.items().stream().anyMatch(i -> i.pity() > 0)) {
                Message.GUI_PITY_WEIGHTED.send(player);
                return;
            }
            editDrops("set", "roll " + next, d -> d.withRoll(next));
        });
        if (where.mine()) {
            defaultDropsButton();
            set(bar() + HELP, Icons.item(Material.BOOK, Icons.MINE_DROPS_HELP, player), null);
        }
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.DROP_ADD, player), type -> {
            if (allowed("set", mine))
                ask(Message.GUI_PROMPT_DROP_ITEM, Input.text(null), answer -> {
                    String typed = answer.trim();
                    if (!validItem(plugin, player, typed))
                        return;
                    editDrops("set", "add " + typed, d -> d.withAdded(new Drops.Item(typed, 1, 1,
                            Drops.Item.DEFAULT_CHANCE, false, List.of())));
                });
        });
    }

    /** Switches the drops of {@code mine-defaults} for this mine. Not there if config.yml has none. */
    private void defaultDropsButton() {
        MineDefaults defaults = plugin.getResetter().defaults();
        MineDefinition definition = definition().orElse(null);
        if (definition == null || defaults.drops().isEmpty())
            return;
        boolean on = !defaults.dropsFor(definition).isEmpty();
        List<Component> names = new ArrayList<>(defaults.drops().items().stream().limit(MAX_DEFAULTS_SHOWN)
                .map(drop -> drop.table() ? Message.GUI_DROP_TABLE.component(player, drop.item())
                        : Component.text(drop.item())).toList());
        if (defaults.drops().items().size() > MAX_DEFAULTS_SHOWN)
            names.add(Component.text("..."));
        set(bar() - 2, Icons.glow(Icons.item(Material.BOOKSHELF, Icons.DROPS_DEFAULT, player,
                (on ? Message.GUI_ON : Message.GUI_OFF).component(player),
                Component.join(JoinConfiguration.separator(Component.text(", ")), names),
                (on ? Message.GUI_DROPS_DEFAULT_TURN_OFF : Message.GUI_DROPS_DEFAULT_TURN_ON).component(player)), on),
                type -> editMine(mine, "settings", "default-drops " + (on ? "off" : "on"),
                        d -> defaults.withDefaultDrops(d, !on)));
    }

    /** The block's own weight, match-by, hardness, hits, experience and glow. */
    private void blockButtons() {
        String variant = where.variant();
        int stepIndex = where.step();
        String block = where.block();
        // This block's own number: its weight among the step's blocks
        double total = definition().map(d -> RuleScope.step(d, variant, stepIndex))
                .map(s -> s.content() instanceof Step.Blocks b ? b.totalWeight() : 0.0).orElse(0.0);
        BlockEntry current = entry().orElseThrow();
        double weight = current.weight();
        if (variant != null) // block-settings have no weight
            set(bar() + ODDS, MineMenus.oddsButton(player, Message.GUI_ODDS_WHAT_BLOCK, MineMenus.Odds.WEIGHT, weight,
                    total),
                    type -> MineMenus.oddsButtonClick(this, player, mine, MineMenus.Odds.WEIGHT, weight, type, 1,
                            Double.MAX_VALUE, typed -> editEntry(MineMenus.number(typed), e -> e.withWeight(typed))));
        if (variant != null)
            veinButton(current.vein());
        String shown = block.length() > 48 ? block.substring(0, 45) + "..." : block;
        set(bar() + ICON, Icons.item(MineMenus.item(block), Icons.DROPS_BLOCK, player, shown),
                type -> changeBlock(block));
        BlockEntry.MatchBy matchBy = current.matchBy();
        set(bar() - 5, Icons.item(Material.SPYGLASS, Icons.DROPS_MATCH_BY, player,
                matchBy.name().toLowerCase(Locale.ROOT), switch (matchBy) {
                    case TYPE -> Message.GUI_MATCH_TYPE.component(player);
                    case STATES -> Message.GUI_MATCH_STATES.component(player);
                    case NBT -> Message.GUI_MATCH_NBT.component(player);
                }), type -> {
                    BlockEntry.MatchBy[] modes = BlockEntry.MatchBy.values();
                    int step = type.isRightClick() ? modes.length - 1 : 1;
                    BlockEntry.MatchBy next = modes[(matchBy.ordinal() + step) % modes.length];
                    editEntry("match-by " + next.name().toLowerCase(Locale.ROOT), e -> e.withMatchBy(next));
                });
        set(bar() - 4, Icons.item(Material.IRON_PICKAXE, Icons.DROPS_HARDNESS, player,
                MineMenus.number(current.hardness())), type -> {
                    if (isReset(type)) {
                        editEntry("hardness 1", e -> e.withHardness(BlockEntry.DEFAULT_HARDNESS));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_HARDNESS, Input.slider(0.25, 10, 0.25,
                                MineMenus.number(current.hardness())), answer -> {
                            Double typed = MineMenus.parsePositive(answer);
                            if (typed == null || typed < 0.01 || typed > 1000)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                editEntry("hardness " + MineMenus.number(typed), e -> e.withHardness(typed));
                        });
                    }
                });
        set(bar() - 3, Icons.item(Material.MACE, Icons.DROPS_HITS, player, String.valueOf(current.hits())), type -> {
            if (isReset(type)) {
                editEntry("hits 1", e -> e.withHits(BlockEntry.DEFAULT_HITS));
            } else if (allowed("set", mine)) {
                ask(Message.GUI_PROMPT_HITS, Input.slider(1, 50, 1, String.valueOf(current.hits())), answer -> {
                    Double typed = MineMenus.parsePositive(answer);
                    if (typed == null || typed != Math.floor(typed) || typed > 10000)
                        Message.GUI_INVALID_NUMBER.send(player, answer);
                    else
                        editEntry("hits " + typed.intValue(), e -> e.withHits(typed.intValue()));
                });
            }
        });
        MineSettings settings = plugin.getMineRegistry().get(mine)
                .map(m -> plugin.getResetter().effective(m).settings()).orElse(MineSettings.NONE);
        Xp mineXp = settings.xp();
        Component xpText = current.xp() != null ? Component.text(current.xp().toString())
                : Message.GUI_XP_FROM_MINE.component(player, mineXp == null ? Xp.VANILLA.toString() : mineXp.toString());
        set(bar() - 2, Icons.glow(Icons.item(Material.EXPERIENCE_BOTTLE, Icons.DROPS_XP, player, xpText),
                current.xp() != null), type -> {
                    if (isReset(type)) {
                        editEntry("xp default", e -> e.withXp(null));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_XP, SettingButtons.xpInput(current.xp()), answer -> {
                            try {
                                Xp typed = Xp.parse(answer);
                                editEntry("xp " + typed, e -> e.withXp(typed));
                            } catch (IllegalArgumentException e) {
                                Message.GUI_INVALID_XP.send(player, answer);
                            }
                        });
                    }
                });
        glowButton(current.glow(), settings);
        set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.BLOCK_RULES, player,
                MineMenus.ruleCount(current.triggers())), type -> new TriggersMenu(plugin, player, this, mine,
                RuleScope.block(variant, stepIndex, block), Component.text(block)).open());
    }

    /** Asks for a new block (another state, NBT, ...) that keeps the entry's weight, drops, rules and the rest. */
    private void changeBlock(String block) {
        if (!allowed("set", mine))
            return;
        ask(Message.GUI_PROMPT_BLOCK, Input.text(block), answer -> {
            String changed = answer.trim();
            if (changed.isEmpty() || changed.equals(block))
                return;
            if (!AdminPermission.allowsBlock(player, changed)) {
                Message.NO_NBT_PERMISSION.send(player);
                return;
            }
            try {
                BaseBlockParser.parse(changed);
            } catch (InputParseException | IllegalArgumentException e) {
                Message.SET_INVALID_BLOCKSTATE.send(player, changed);
                return;
            }
            Where from = where;
            BlockEntry existing = definition().map(d -> RuleScope.entry(d, from.variant(), from.step(), changed))
                    .orElse(null);
            if (existing != null && !existing.block().equals(block)) {
                Message.GUI_BLOCK_EXISTS.send(player, changed);
                return;
            }
            where = Where.of(from.variant(), from.step(), changed); // before saving, which draws this menu again
            if (!editMineChecked(mine, "set", from.entryName() + " to " + changed, d -> RuleScope.withEntry(d,
                    from.variant(), from.step(), block, e -> e.withBlock(changed))))
                where = from;
        }, block);
    }

    /** {@code vein:} of the block: left click types the size, right click scatters it again. */
    private void veinButton(@Nullable VeinSize vein) {
        set(bar() - 7, Icons.glow(Icons.item(Material.COAL_ORE, Icons.DROPS_VEIN, player, vein == null
                ? Message.GUI_VEIN_NONE.component(player) : Component.text(vein.toString())), vein != null), type -> {
                    if (isReset(type)) {
                        editEntry("vein none", e -> e.withVein(null));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_VEIN, Input.range(1, 64, vein == null ? null : vein.toString())
                                .or(Message.GUI_WINDOW_SCATTERED, "none"), answer -> {
                            if (isOff(answer.trim())) {
                                editEntry("vein none", e -> e.withVein(null));
                                return;
                            }
                            try {
                                VeinSize typed = VeinSize.parse(answer);
                                editEntry("vein " + typed, e -> e.withVein(typed));
                            } catch (IllegalArgumentException e) {
                                Message.GUI_INVALID_VEIN.send(player, answer);
                            }
                        });
                    }
                });
    }

    /**
     * {@code glow:} of the block: left click types the color, right click or Q turns it off, shift left click types how
     * close players must be, shift right click switches whether only players in the mine see it.
     */
    private void glowButton(@Nullable BlockEntry.Glow glow, MineSettings settings) {
        Component color = glow == null ? Message.GUI_OFF.component(player)
                : Component.text(glow.color().equals(Drops.Effects.AUTO) ? "white" : glow.color());
        Component range = glow != null && glow.range() != null ? Component.text(MineMenus.number(glow.range()))
                : Message.GUI_FROM_MINE.component(player, Component.text(MineMenus.number(
                        settings.glowRange() == null ? MineSettings.DEFAULT_GLOW_RANGE : settings.glowRange())));
        Component inMine = glow != null && glow.inMine() != null
                ? (glow.inMine() ? Message.GUI_ON : Message.GUI_OFF).component(player)
                : Message.GUI_FROM_MINE.component(player,
                        (MineSettings.on(settings.glowInMine()) ? Message.GUI_ON : Message.GUI_OFF).component(player));
        set(bar() - 1, Icons.glow(Icons.item(glow == null ? Material.INK_SAC : Material.GLOW_INK_SAC, Icons.DROPS_GLOW,
                player, color, range, inMine), glow != null), type -> {
                    switch (type) {
                        case LEFT -> {
                            if (allowed("set", mine))
                                ask(Message.GUI_PROMPT_GLOW,
                                        Input.color(glow == null || glow.color().equals(Drops.Effects.AUTO)
                                        ? null : glow.color()).or(Message.GUI_WINDOW_NONE, "none"), answer -> {
                                    String value = answer.trim();
                                    if (isOff(value)) {
                                        editEntry("glow off", e -> e.withGlow(null));
                                    } else if (!Drops.Effects.isColor(value)) {
                                        Message.GUI_INVALID_COLOR.send(player, value);
                                    } else {
                                        String typed = value.toLowerCase(Locale.ROOT);
                                        editEntry("glow " + typed, e -> e.withGlow(e.glow() == null
                                                ? new BlockEntry.Glow(typed, null, null)
                                                : new BlockEntry.Glow(typed, e.glow().range(), e.glow().inMine())));
                                    }
                                });
                        }
                        case RIGHT, DROP, CONTROL_DROP -> editEntry("glow off", e -> e.withGlow(null));
                        case SHIFT_LEFT -> {
                            if (glow == null)
                                Message.GUI_GLOW_FIRST.send(player);
                            else if (allowed("set", mine))
                                ask(Message.GUI_PROMPT_GLOW_RANGE, Input.slider(1, 256, 1, MineMenus.number(
                                        glow.range() != null ? glow.range() : settings.glowRange() != null
                                        ? settings.glowRange() : MineSettings.DEFAULT_GLOW_RANGE))
                                        .or(Message.GUI_WINDOW_DEFAULT, "default"), answer -> {
                                    Double typed = answer.trim().equalsIgnoreCase("default") ? null
                                            : MineMenus.parsePositive(answer);
                                    if (typed == null && !answer.trim().equalsIgnoreCase("default")
                                            || typed != null && (typed < 1 || typed > 256))
                                        Message.GUI_INVALID_RANGE.send(player, answer, 1, 256);
                                    else
                                        editEntry("glow-range " + (typed == null ? "default" : MineMenus.number(typed)),
                                                e -> e.glow() == null ? e : e.withGlow(new BlockEntry.Glow(
                                                        e.glow().color(), typed, e.glow().inMine())));
                                });
                        }
                        case SHIFT_RIGHT -> {
                            if (glow == null) {
                                Message.GUI_GLOW_FIRST.send(player);
                                return;
                            }
                            // The mine's → on → off → the mine's
                            Boolean next = glow.inMine() == null ? Boolean.TRUE : glow.inMine() ? Boolean.FALSE : null;
                            editEntry("glow-in-mine " + (next == null ? "default" : next),
                                    e -> e.glow() == null ? e : e.withGlow(new BlockEntry.Glow(e.glow().color(),
                                            e.glow().range(), next)));
                        }
                        default -> {
                        }
                    }
                });
    }

    /**
     * Whether a typed item works: an id like {@code diamond}, {@code /give} syntax, a library item ({@code @name})
     * or another plugin's ({@code nexo:ruby}). Tells the player if not.
     */
    static boolean validItem(CataMines plugin, Player player, String typed) {
        if (typed.isEmpty())
            return false;
        try {
            plugin.getItemLibrary().create(typed);
            return true;
        } catch (IllegalArgumentException e) {
            Message.GUI_INVALID_ITEM.send(player, typed);
            return false;
        }
    }

    /** "none", "off" or "false": turns a value off. */
    static boolean isOff(String value) {
        return value.equalsIgnoreCase("none") || value.equalsIgnoreCase("off") || value.equalsIgnoreCase("false");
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
                MineMenus.ruleCount(drop.triggers()), DropMenu.summary(drop, player));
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
                case LEFT, RIGHT -> new DropMenu(plugin, player, this, mine, where, index).open();
                case SHIFT_LEFT -> editDrops("set", "move " + drop.item(), d -> d.withMoved(index, -1));
                case SHIFT_RIGHT -> editDrops("set", "move " + drop.item(), d -> d.withMoved(index, 1));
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
        String id = itemId(plugin, player, mine, item);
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
    static @Nullable String itemId(CataMines plugin, Player player, String mine, ItemStack item) {
        ItemStack plain = new ItemStack(item.getType());
        ItemStack one = item.clone();
        one.setAmount(1);
        if (one.isSimilar(plain))
            return item.getType().getKey().asMinimalString();
        String hooked = ItemHooks.idOf(one);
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

    private void editEntry(String what, UnaryOperator<BlockEntry> change) {
        editMine(mine, "set", where.entryName() + " " + what,
                d -> RuleScope.withEntry(d, where.variant(), where.step(), where.block(), change));
    }

    private void editDrops(String permission, String what, UnaryOperator<Drops> change) {
        editMine(mine, permission, where.describe() + " " + what,
                d -> where.get(d) == null ? d : where.with(d, change));
    }
}
