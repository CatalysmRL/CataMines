package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Triggers;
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
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * The rules of one trigger at one level, in the order they run. Click opens a rule, shift click moves it up or
 * down, Q removes it. A mine without own rules shows the ones from {@code mine-defaults}: changing them gives the mine
 * its own copy, and Q on the bookshelf turns them off. The emerald adds a rule
 * from its first action line (warnings, blocks-left and timer rules
 * also ask when to run).
 */
public final class RuleListMenu extends PagedMenu<Integer> {

    private static final int SUMMARY_LENGTH = 60;

    private final String mine;
    private final RuleScope scope;
    private final String trigger;
    private final Component where;

    RuleListMenu(CataMines plugin, Player player, Menu parent, String mine, RuleScope scope, String trigger,
            Component where) {
        super(plugin, player, parent);
        this.mine = mine;
        this.scope = scope;
        this.trigger = trigger;
        this.where = where;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_RULE_LIST.component(player, where, trigger);
    }

    private @Nullable List<Triggers.Rule> rules() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition)
                .map(d -> scope.rules(plugin.getResetter().defaults(), d, trigger)).orElse(null);
    }

    @Override
    protected List<Integer> entries() {
        List<Triggers.Rule> rules = rules();
        return rules == null ? List.of() : IntStream.range(0, rules.size()).boxed().toList();
    }

    @Override
    protected void draw() {
        if (rules() == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        DefaultRules defaults = DefaultRules.of(plugin, mine, scope, trigger);
        if (defaults != null)
            set(bar() + ROLL, Icons.glow(Icons.item(Material.BOOKSHELF, Icons.RULES_DEFAULT, player,
                    defaults.use().state.component(player), defaults.count(),
                    defaults.use().hint.component(player)), defaults.use() == DefaultRules.Use.USED), type -> {
                if (type == ClickType.DROP || type == ClickType.CONTROL_DROP)
                    switchDefaults(this, mine, trigger, defaults.use());
            });
        set(bar() + HELP, Icons.item(Material.BOOK, Icons.RULES_HELP, player), null);
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.RULE_ADD, player), type -> {
            if (allowed(AdminPermission.RULES, mine))
                askThen(Message.GUI_PROMPT_ACTION, Input.text(null), this::addRule);
        });
    }

    private void addRule(String action) {
        Triggers.Kind kind = Triggers.kind(trigger);
        Triggers.Rule rule = Triggers.Rule.shorthand(action);
        switch (kind == null ? Triggers.Timing.NONE : kind.timing()) {
            case NONE -> {
                add(rule);
                reopenLater();
            }
            // These rules also need to know when to run
            case BEFORE_RESET -> ask(Message.GUI_PROMPT_RULE_AT, Input.text(null), answer -> {
                List<Duration> at = SettingButtons.parseTimes(answer);
                if (at == null || at.isEmpty())
                    Message.GUI_INVALID_TIMES.send(player, answer);
                else
                    add(rule.withAt(at));
            });
            case BLOCKS_LEFT -> ask(Message.GUI_PROMPT_RULE_REMAINING, Input.text(null), answer -> {
                List<BlocksLeft> amounts = BlocksLeft.parseList(answer);
                if (amounts == null)
                    Message.GUI_INVALID_REMAINING.send(player, answer);
                else
                    add(rule.withAtLeft(amounts));
            });
            case EVERY -> ask(Message.GUI_PROMPT_RULE_EVERY, Input.time(true, null), answer -> {
                Duration every = parseTime(answer);
                if (every == null)
                    Message.GUI_INVALID_COOLDOWN.send(player, answer);
                else
                    add(rule.withEvery(every));
            });
        }
    }

    private void add(Triggers.Rule rule) {
        editRules(this, mine, scope, trigger, "add", rules -> {
            rules.add(rule);
            return rules;
        });
    }

    /** {@code 30s}, {@code 5m}, or a plain number of seconds; null if it isn't a time above 0. */
    static @Nullable Duration parseTime(String answer) {
        String time = answer.trim().chars().allMatch(Character::isDigit) ? answer.trim() + "s" : answer.trim();
        return Durations.parse(time).filter(d -> !d.isZero()).orElse(null);
    }

    @Override
    protected ItemStack icon(Integer index) {
        Triggers.Rule rule = rules().get(index);
        List<Component> extras = new ArrayList<>();
        if (rule.match() != null)
            extras.add(Message.GUI_RULE_HAS_MATCH.component(player, rule.match()));
        if (!rule.at().isEmpty())
            extras.add(Message.GUI_RULE_HAS_AT.component(player, times(rule.at())));
        if (!rule.atLeft().isEmpty())
            extras.add(Message.GUI_RULE_HAS_AT.component(player, BlocksLeft.join(rule.atLeft())));
        if (rule.every() != null)
            extras.add(Message.GUI_RULE_HAS_EVERY.component(player, Durations.format(rule.every())));
        if (rule.cooldown() != null)
            extras.add(Message.GUI_RULE_HAS_COOLDOWN.component(player, Durations.format(rule.cooldown())));
        if (!rule.elseActions().isEmpty())
            extras.add(Message.GUI_RULE_HAS_ELSE.component(player, rule.elseActions().size()));
        if (rule.isFinal())
            extras.add(Message.GUI_RULE_HAS_FINAL.component(player));
        Component extra = Component.join(JoinConfiguration.separator(Component.text(", ")), extras);
        Object conditions = rule.conditions().isEmpty() ? Message.GUI_DROP_NO_CONDITIONS.component(player)
                : summary(rule.conditions());
        return Icons.item(rule.isFinal() ? Material.ENCHANTED_BOOK : Material.WRITABLE_BOOK, Icons.RULE, player,
                index + 1, summary(rule.actions()), conditions, extra);
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            List<Triggers.Rule> rules = rules();
            if (rules == null || index >= rules.size())
                return;
            switch (type) {
                case LEFT, RIGHT -> new RuleMenu(plugin, player, this, mine, scope, trigger, index, where).open();
                case SHIFT_LEFT -> move(index, -1);
                case SHIFT_RIGHT -> move(index, 1);
                case DROP, CONTROL_DROP -> editRules(this, mine, scope, trigger, "delete " + (index + 1), list -> {
                    if (index < list.size())
                        list.remove((int) index); // by position, not by value
                    return list;
                });
                default -> {
                }
            }
        };
    }

    private void move(int index, int by) {
        editRules(this, mine, scope, trigger, "move " + (index + 1), list -> {
            int to = index + by;
            if (index < list.size() && to >= 0 && to < list.size())
                list.add(to, list.remove(index));
            return list;
        });
    }

    /**
     * Changes the rules of a trigger at a level, checking them first (see {@link Menu#editMineChecked}).
     *
     * @param change gets a modifiable copy of the rules
     */
    static boolean editRules(Menu menu, String mine, RuleScope scope, String trigger, String what,
            UnaryOperator<List<Triggers.Rule>> change) {
        String permission = AdminPermission.RULES;
        return menu.editMineChecked(mine, permission, scope.describe() + " on-" + trigger + " " + what,
                (MineDefinition d) -> {
                    MineDefaults defaults = menu.plugin.getResetter().defaults();
                    List<Triggers.Rule> before = scope.rules(defaults, d, trigger);
                    if (before == null)
                        return d;
                    List<Triggers.Rule> rules = change.apply(new ArrayList<>(before));
                    return rules.equals(before) ? d : scope.withRules(defaults, d, trigger, rules);
                });
    }

    /**
     * What a mine does with the rules {@code mine-defaults} has for a trigger.
     *
     * @param count how many there are
     */
    record DefaultRules(Use use, int count) {

        enum Use {
            /** They run: the mine has no own ones. */
            USED(Message.GUI_RULES_DEFAULT_USED, Message.GUI_RULES_DEFAULT_TURN_OFF),
            /** The mine's own rules run instead. */
            REPLACED(Message.GUI_RULES_DEFAULT_REPLACED, Message.GUI_RULES_DEFAULT_REPLACE),
            /** Turned off for the mine: no rules run. */
            OFF(Message.GUI_RULES_DEFAULT_OFF, Message.GUI_RULES_DEFAULT_TURN_ON);

            final Message state;
            final Message hint;

            Use(Message state, Message hint) {
                this.state = state;
                this.hint = hint;
            }
        }

        /** Null if there are none for this trigger, or the rules aren't the mine's own level. */
        static @Nullable DefaultRules of(CataMines plugin, String mine, RuleScope scope, String trigger) {
            int count = plugin.getResetter().defaults().triggers().get(trigger).size();
            Mine found = plugin.getMineRegistry().get(mine).orElse(null);
            if (scope.level() != RuleScope.Level.MINE || count == 0 || found == null)
                return null;
            List<Triggers.Rule> own = found.definition().triggers().rules().get(trigger);
            return new DefaultRules(own == null ? Use.USED : own.isEmpty() ? Use.OFF : Use.REPLACED, count);
        }
    }

    /** Turns the default rules of a trigger off for the mine if they're used, else goes back to them. */
    static void switchDefaults(Menu menu, String mine, String trigger, DefaultRules.Use use) {
        boolean off = use == DefaultRules.Use.USED;
        MineDefaults defaults = menu.plugin.getResetter().defaults();
        menu.editMineChecked(mine, AdminPermission.RULES, "rules on-" + trigger + (off ? " off" : " default"),
                d -> off ? defaults.withRules(d, trigger, List.of()) : defaults.withDefaultRules(d, trigger));
    }

    /** Lines joined with " | ", shortened to fit an item's lore. */
    static String summary(List<String> lines) {
        String joined = String.join(" | ", lines);
        return joined.length() <= SUMMARY_LENGTH ? joined : joined.substring(0, SUMMARY_LENGTH - 3) + "...";
    }

    static String times(List<Duration> times) {
        return String.join(", ", times.stream().map(Durations::format).toList());
    }
}
