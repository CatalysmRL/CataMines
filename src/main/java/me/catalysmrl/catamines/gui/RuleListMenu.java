package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.model.yaml.MineWriter;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * The rules of one trigger at one level, in the order they run. Click opens a rule, shift click moves it up or
 * down, Q deletes it. The emerald adds a rule from its first action line (warnings, blocks-left and timer rules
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
        return plugin.getMineRegistry().get(mine).map(Mine::definition).map(scope::get).map(t -> t.get(trigger))
                .orElse(null);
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
        set(bar() + 7, Icons.item(Material.BOOK, Icons.RULES_HELP, player), null);
        set(bar() + 8, Icons.item(Material.EMERALD, Icons.RULE_ADD, player), type -> {
            if (allowed(AdminPermission.RULES, mine))
                askThen(Message.GUI_PROMPT_ACTION, this::addRule);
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
            case BEFORE_RESET -> ask(Message.GUI_PROMPT_RULE_AT, answer -> {
                List<Duration> at = MineSettingsMenu.parseTimes(answer);
                if (at == null || at.isEmpty())
                    Message.GUI_INVALID_TIMES.send(player, answer);
                else
                    add(rule.withAt(at));
            });
            case PERCENT -> ask(Message.GUI_PROMPT_RULE_PERCENT, answer -> {
                List<Double> percents = parsePercents(answer);
                if (percents == null)
                    Message.GUI_INVALID_PERCENTS.send(player, answer);
                else
                    add(rule.withAtPercent(percents));
            });
            case EVERY -> ask(Message.GUI_PROMPT_RULE_EVERY, answer -> {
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

    /** {@code 50, 10%, 0}: percents from 0 to 99, highest first; null if any isn't one. */
    static @Nullable List<Double> parsePercents(String answer) {
        java.util.TreeSet<Double> percents = new java.util.TreeSet<>(java.util.Comparator.reverseOrder());
        for (String part : answer.split("[,\\s]+")) {
            if (part.isBlank())
                continue;
            try {
                double p = Double.parseDouble(part.endsWith("%") ? part.substring(0, part.length() - 1) : part);
                if (p < 0 || p >= 100)
                    return null;
                percents.add(p);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return percents.isEmpty() ? null : List.copyOf(percents);
    }

    /** {@code 30s}, {@code 5m}, or a plain number of seconds; null if it isn't a time above 0. */
    static @Nullable Duration parseTime(String answer) {
        String time = answer.trim().chars().allMatch(Character::isDigit) ? answer.trim() + "s" : answer.trim();
        return Durations.parse(time).filter(d -> !d.isZero()).orElse(null);
    }

    static String percents(List<Double> percents) {
        return String.join(", ", percents.stream().map(MineWriter::percent).toList());
    }

    @Override
    protected ItemStack icon(Integer index) {
        Triggers.Rule rule = rules().get(index);
        List<Component> extras = new ArrayList<>();
        if (rule.match() != null)
            extras.add(Message.GUI_RULE_HAS_MATCH.component(player, rule.match()));
        if (!rule.at().isEmpty())
            extras.add(Message.GUI_RULE_HAS_AT.component(player, times(rule.at())));
        if (!rule.atPercent().isEmpty())
            extras.add(Message.GUI_RULE_HAS_AT.component(player, percents(rule.atPercent())));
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
                    Triggers triggers = scope.get(d);
                    if (triggers == null)
                        return d;
                    List<Triggers.Rule> rules = change.apply(new ArrayList<>(triggers.get(trigger)));
                    return rules.equals(triggers.get(trigger)) ? d : scope.set(d, triggers.with(trigger, rules));
                });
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
