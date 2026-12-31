package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One drop: how many drop and how often, Fortune, its conditions ({@code if:}) and rules ({@code on-drop}), who may
 * pick it up ({@code owner}), bad luck protection ({@code pity}) and how it shows on the ground ({@code glow},
 * {@code beam}, {@code beam-style}, {@code show-name}). Left click types a value, right click turns it off. Needs
 * {@code catamines.set} ({@code catamines.unset} to remove).
 */
final class DropMenu extends Menu {

    private static final Pattern AMOUNT = Pattern.compile("(\\d{1,4})(?:\\s*-\\s*(\\d{1,4}))?");

    private final String mine;
    private final DropsMenu.Where where;
    private final int index;

    DropMenu(CataMines plugin, Player player, Menu parent, String mine, DropsMenu.Where where, int index) {
        super(plugin, player, parent);
        this.mine = mine;
        this.where = where;
        this.index = index;
    }

    private @Nullable Drops drops() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition).map(where::get).orElse(null);
    }

    private @Nullable Drops.Item drop() {
        Drops drops = drops();
        return drops == null || index >= drops.items().size() ? null : drops.items().get(index);
    }

    @Override
    protected Component title() {
        Drops.Item drop = drop();
        return Message.GUI_TITLE_DROP.component(player, drop == null ? "?" : drop.item());
    }

    @Override
    protected void draw() {
        Drops drops = drops();
        Drops.Item drop = drop();
        if (drops == null || drop == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        boolean item = !drop.table(); // a table's items have Fortune, owner, rules and effects, not the table

        // Top row: what drops and how many, Fortune, then when it drops
        ItemStack shown;
        try {
            shown = item ? plugin.getItemLibrary().create(drop.item()) : new ItemStack(Material.CHEST);
        } catch (IllegalArgumentException e) {
            shown = new ItemStack(Material.BARRIER);
        }
        set(10, Icons.item(shown, item ? Icons.DROP_ITEM : Icons.DROP_ITEM_TABLE, player, drop.item()), type -> {
            if (item && allowed("set", mine))
                ask(Message.GUI_PROMPT_DROP_ITEM, Input.text(drop.item()), answer -> {
                    String typed = answer.trim();
                    if (DropsMenu.validItem(plugin, player, typed))
                        edit("item " + typed, d -> d.withId(typed));
                });
        });
        ItemStack amount = Icons.item(Material.BUNDLE, Icons.DROP_AMOUNT, player, drop.amountText());
        amount.setAmount(Math.clamp(drop.max(), 1, amount.getMaxStackSize()));
        set(11, amount, type -> {
            if (allowed("set", mine))
                ask(Message.GUI_PROMPT_AMOUNT, Input.range(1, 64, drop.amountText()), answer -> {
                    Matcher m = AMOUNT.matcher(answer.trim());
                    int min = m.matches() ? Integer.parseInt(m.group(1)) : 0;
                    int max = m.matches() && m.group(2) != null ? Integer.parseInt(m.group(2)) : min;
                    if (min < 1 || max < min)
                        Message.GUI_INVALID_AMOUNT.send(player, answer);
                    else
                        edit("amount " + answer, d -> d.withAmount(min, max));
                });
        });
        if (item)
            set(13, Icons.glow(Icons.item(Material.ENCHANTED_BOOK, Icons.DROP_FORTUNE, player,
                    (drop.fortune() ? Message.GUI_ON : Message.GUI_OFF).component(player)), drop.fortune()),
                    type -> edit("fortune", d -> d.withFortune(!d.fortune())));
        Object conditions = drop.conditions().isEmpty() ? Message.GUI_DROP_NO_CONDITIONS.component(player)
                : RuleListMenu.summary(drop.conditions());
        set(15, Icons.glow(Icons.item(Material.REPEATER, Icons.DROP_CONDITIONS, player, drop.conditions().size(),
                conditions), !drop.conditions().isEmpty()), type -> conditions(drop));
        set(16, Icons.glow(Icons.item(Material.TOTEM_OF_UNDYING, Icons.DROP_PITY, player,
                drop.pity() > 0 ? Component.text(drop.pity()) : Message.GUI_OFF.component(player)), drop.pity() > 0),
                type -> {
                    if (isReset(type)) {
                        edit("pity off", d -> d.withPity(0));
                        return;
                    }
                    if (drops.roll().kind() == RollMode.Kind.WEIGHTED) {
                        Message.GUI_PITY_WEIGHTED.send(player);
                        return;
                    }
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_PITY, Input.text(drop.pity() > 0 ? String.valueOf(drop.pity()) : null)
                                .or(Message.GUI_WINDOW_OFF, "0"), answer -> {
                            Double typed = DropsMenu.isOff(answer.trim()) ? Double.valueOf(0)
                                    : MineMenus.parsePositive(answer);
                            if (typed == null || typed != Math.floor(typed) || typed == 1 || typed > 1_000_000)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                edit("pity " + typed.intValue(), d -> d.withPity(typed.intValue()));
                        });
                });

        // Third row: on the ground
        if (item)
            groundButtons(drop);
        else
            set(31, Icons.item(Material.CHEST, Icons.DROP_TABLE_OPTIONS, player), null);

        // Navigation bar: its chance, its rules, remove it
        double total = drops.items().stream().mapToDouble(Drops.Item::chance).sum();
        MineMenus.Odds odds = MineMenus.Odds.of(drops.roll(), MineMenus.Group.DROPS);
        if (drop.chanceMath() != null)
            set(bar() + ODDS, Icons.item(Material.ANVIL, Icons.ODDS_FIXED, player,
                    Message.GUI_ODDS_WHAT_DROP.component(player), drop.chanceMath()), null);
        else
            set(bar() + ODDS, MineMenus.oddsButton(player, Message.GUI_ODDS_WHAT_DROP, odds, drop.chance(), total),
                    type -> MineMenus.oddsButtonClick(this, player, mine, odds, drop.chance(), type, 1,
                            odds == MineMenus.Odds.WEIGHT ? Double.MAX_VALUE : 100,
                            chance -> edit("chance " + MineMenus.number(chance), d -> d.withChance(chance))));
        if (item)
            set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.DROP_RULES, player,
                    MineMenus.ruleCount(drop.triggers())), type -> new RuleListMenu(plugin, player, this, mine,
                    where.rules(index), Drops.Item.DROP, Component.text(drop.item())).open());
        set(bar() + ADD, Icons.item(Icons.REMOVE, Icons.DROP_DELETE, player), type -> {
            if (editMine(mine, "unset", where.describe() + " remove " + drop.item(),
                    d -> where.get(d) == null ? d : where.with(d, list -> index < list.items().size()
                            ? list.without(index) : list)))
                parent.open();
        });
    }

    /** An item clicked in the player's inventory becomes the drop's item; everything else stays. */
    @Override
    protected boolean ownItemClicked(ItemStack clicked, ClickType type) {
        Drops.Item drop = drop();
        if (drop == null || drop.table() || !allowed("set", mine))
            return false;
        String id = DropsMenu.itemId(plugin, player, mine, clicked);
        return id != null && edit("item " + id, d -> d.withId(id));
    }

    /** Owner, glow, beam, beam style and the name above it. */
    private void groundButtons(Drops.Item drop) {
        Drops.Effects effects = drop.effects();
        set(28, Icons.glow(Icons.item(Material.ENDER_CHEST, Icons.DROP_OWNER, player, owner(drop.owner())),
                drop.owner() != null), type -> {
                    if (isReset(type)) {
                        edit("owner off", d -> d.withOwner(null));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_OWNER,
                                Input.time(false, Drops.Item.OWNER_FOREVER.equals(drop.owner()) ? null
                                : drop.owner()).or(Message.GUI_WINDOW_UNTIL_TAKEN, "true")
                                .or(Message.GUI_WINDOW_OFF, "none"), answer -> {
                            String value = answer.trim();
                            if (DropsMenu.isOff(value)) {
                                edit("owner off", d -> d.withOwner(null));
                            } else if (value.equalsIgnoreCase("true")) {
                                edit("owner true", d -> d.withOwner(Drops.Item.OWNER_FOREVER));
                            } else {
                                Duration time = Durations.parse(value).filter(t -> !t.isZero()).orElse(null);
                                if (time == null)
                                    Message.GUI_INVALID_COOLDOWN.send(player, value);
                                else
                                    edit("owner " + value, d -> d.withOwner(time));
                            }
                        });
                    }
                });
        set(30, Icons.glow(Icons.item(Material.GLOW_INK_SAC, Icons.DROP_GLOW, player, effect(effects.glow())),
                effects.glow() != null), type -> color("glow", effects.glow(), isReset(type),
                        (e, value) -> new Drops.Effects(value, e.beam(), e.name(), e.pillar())));
        set(31, Icons.glow(Icons.item(Material.BEACON, Icons.DROP_BEAM, player, effect(effects.beam())),
                effects.beam() != null), type -> color("beam", effects.beam(), isReset(type),
                        // a style without a beam isn't allowed: it goes with it
                        (e, value) -> new Drops.Effects(e.glow(), value, e.name(), value != null && e.pillar())));
        if (effects.beam() != null)
            set(32, Icons.item(effects.pillar() ? Material.END_ROD : Material.BLAZE_POWDER, Icons.DROP_BEAM_STYLE,
                    player, (effects.pillar() ? Message.GUI_BEAM_PILLAR : Message.GUI_BEAM_PARTICLES)
                            .component(player)),
                    type -> edit("beam-style", d -> d.withEffects(new Drops.Effects(d.effects().glow(),
                            d.effects().beam(), d.effects().name(), !d.effects().pillar()))));
        Component name = effects.name() == null ? Message.GUI_OFF.component(player)
                : effects.name().equals(Drops.Effects.AUTO) ? Message.GUI_SHOW_NAME_ITEM.component(player)
                : Lang.get().parseSettingText(effects.name(), player);
        set(34, Icons.glow(Icons.item(Material.NAME_TAG, Icons.DROP_SHOW_NAME, player, name), effects.name() != null),
                type -> {
                    if (isReset(type)) {
                        edit("show-name off", d -> d.withEffects(new Drops.Effects(d.effects().glow(),
                                d.effects().beam(), null, d.effects().pillar())));
                    } else if (allowed("set", mine)) {
                        ask(Message.GUI_PROMPT_SHOW_NAME, Input.text(Drops.Effects.AUTO.equals(effects.name()) ? null
                                : effects.name()).or(Message.GUI_WINDOW_ITEM_NAME, "true")
                                .or(Message.GUI_WINDOW_OFF, "none"), answer -> {
                            String value = answer.trim();
                            String typed = DropsMenu.isOff(value) ? null
                                    : value.equalsIgnoreCase("true") ? Drops.Effects.AUTO : value;
                            if (typed != null && typed.isEmpty())
                                return;
                            edit("show-name", d -> d.withEffects(new Drops.Effects(d.effects().glow(),
                                    d.effects().beam(), typed, d.effects().pillar())));
                        });
                    }
                });
    }

    /** Opens the conditions ({@code if:}): it only drops when all of them hold. */
    private void conditions(Drops.Item drop) {
        LinesMenu.Kind kind = new LinesMenu.Kind(Message.GUI_TITLE_DROP_CONDITIONS.component(player, drop.item()),
                Icons.CONDITION_ADD, Message.GUI_PROMPT_CONDITION, 0, null, "set");
        new LinesMenu(plugin, player, this, mine, kind, where.describe() + " " + (index + 1) + " if",
                d -> {
                    Drops drops = where.get(d);
                    return drops == null || index >= drops.items().size() ? null
                            : drops.items().get(index).conditions();
                },
                (d, lines) -> where.with(d, drops -> index >= drops.items().size() ? drops
                        : drops.withItem(index, drops.items().get(index).withConditions(lines))))
                .open();
    }

    /** Asks for a color for the glow or the beam ({@code true}, a color, or none); right click turns it off. */
    private void color(String key, @Nullable String current, boolean off,
            BiFunction<Drops.Effects, @Nullable String, Drops.Effects> with) {
        if (off) {
            edit(key + " off", d -> d.withEffects(with.apply(d.effects(), null)));
            return;
        }
        if (!allowed("set", mine))
            return;
        ask(Message.GUI_PROMPT_DROP_COLOR, Input.color(Drops.Effects.AUTO.equals(current) ? null : current)
                .or(Message.GUI_WINDOW_ITEM_COLOR, "true").or(Message.GUI_WINDOW_NONE, "none"), answer -> {
            String value = answer.trim();
            if (DropsMenu.isOff(value)) {
                edit(key + " off", d -> d.withEffects(with.apply(d.effects(), null)));
            } else if (!Drops.Effects.isColor(value)) {
                Message.GUI_INVALID_COLOR.send(player, value);
            } else {
                String typed = value.toLowerCase(Locale.ROOT);
                edit(key + " " + typed, d -> d.withEffects(with.apply(d.effects(), typed)));
            }
        });
    }

    private Component owner(@Nullable Duration owner) {
        if (owner == null)
            return Message.GUI_OFF.component(player);
        if (owner.equals(Drops.Item.OWNER_FOREVER))
            return Message.GUI_OWNER_FOREVER.component(player);
        return Component.text(Durations.format(owner));
    }

    private Component effect(@Nullable String value) {
        if (value == null)
            return Message.GUI_OFF.component(player);
        return value.equals(Drops.Effects.AUTO) ? Message.GUI_COLOR_OF_ITEM.component(player) : Component.text(value);
    }

    private boolean edit(String what, UnaryOperator<Drops.Item> change) {
        return editMine(mine, "set", where.describe() + " " + (index + 1) + " " + what,
                (MineDefinition d) -> where.get(d) == null ? d : where.with(d, drops -> index >= drops.items().size()
                        ? drops : drops.withItem(index, change.apply(drops.items().get(index)))));
    }

    /** Owner, pity and the effects in one line for the drop's icon: "owner 30s, pity 1000, glow gold". */
    static Component summary(Drops.Item drop, Player viewer) {
        List<String> parts = new ArrayList<>();
        if (drop.owner() != null)
            parts.add("owner " + (drop.owner().equals(Drops.Item.OWNER_FOREVER) ? "true"
                    : Durations.format(drop.owner())));
        if (drop.pity() > 0)
            parts.add("pity " + drop.pity());
        Drops.Effects effects = drop.effects();
        if (effects.glow() != null)
            parts.add("glow " + effects.glow());
        if (effects.beam() != null)
            parts.add("beam " + effects.beam() + (effects.pillar() ? " (pillar)" : ""));
        if (effects.name() != null)
            parts.add("show-name");
        if (parts.isEmpty())
            return Message.GUI_DROP_NO_CONDITIONS.component(viewer);
        return Component.join(JoinConfiguration.separator(Component.text(", ")),
                parts.stream().map(Component::text).toList());
    }
}
