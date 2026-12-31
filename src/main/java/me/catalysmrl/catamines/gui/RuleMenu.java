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
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * One rule: its actions ({@code do}), conditions ({@code if}), the blocks it's for ({@code match}, not on block
 * entries), when it runs ({@code at} for warnings and blocks left, {@code every} for timers) and whether it stops
 * the rules after it ({@code final}).
 */
public final class RuleMenu extends Menu {

    private final String mine;
    private final RuleScope scope;
    private final String trigger;
    private final int index;
    private final Component where;

    RuleMenu(CataMines plugin, Player player, Menu parent, String mine, RuleScope scope, String trigger, int index,
            Component where) {
        super(plugin, player, parent);
        this.mine = mine;
        this.scope = scope;
        this.trigger = trigger;
        this.index = index;
        this.where = where;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_RULE.component(player, where, trigger, index + 1);
    }

    @Override
    protected int rows() {
        return 5;
    }

    private @Nullable Triggers.Rule rule(MineDefinition definition) {
        List<Triggers.Rule> rules = scope.rules(plugin.getResetter().defaults(), definition, trigger);
        return rules == null || index >= rules.size() ? null : rules.get(index);
    }

    @Override
    protected void draw() {
        Triggers.Rule rule = plugin.getMineRegistry().get(mine).map(Mine::definition).map(this::rule).orElse(null);
        if (rule == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        set(10, Icons.item(Material.WRITABLE_BOOK, Icons.RULE_ACTIONS, player, rule.actions().size(),
                RuleListMenu.summary(rule.actions())), type -> lines(new LinesMenu.Kind(
                Message.GUI_TITLE_RULE_ACTIONS.component(player, trigger, index + 1), Icons.ACTION_ADD,
                Message.GUI_PROMPT_ACTION, 1, Message.GUI_RULE_LAST_ACTION, AdminPermission.RULES), "do",
                Triggers.Rule::actions,
                Triggers.Rule::withActions));
        Object conditions = rule.conditions().isEmpty() ? Message.GUI_DROP_NO_CONDITIONS.component(player)
                : RuleListMenu.summary(rule.conditions());
        set(12, Icons.item(Material.REPEATER, Icons.RULE_CONDITIONS, player, rule.conditions().size(), conditions),
                type -> lines(new LinesMenu.Kind(Message.GUI_TITLE_RULE_CONDITIONS.component(player, trigger, index + 1),
                        Icons.CONDITION_ADD, Message.GUI_PROMPT_CONDITION, 0, null, AdminPermission.RULES), "if",
                        Triggers.Rule::conditions, Triggers.Rule::withConditions));
        Object otherwise = rule.elseActions().isEmpty() ? Message.GUI_RULE_NO_COOLDOWN.component(player)
                : RuleListMenu.summary(rule.elseActions());
        set(20, Icons.item(Material.BOOK, Icons.RULE_ELSE, player, rule.elseActions().size(), otherwise),
                type -> lines(new LinesMenu.Kind(Message.GUI_TITLE_RULE_ELSE.component(player, trigger, index + 1),
                        Icons.ACTION_ADD, Message.GUI_PROMPT_ACTION, 0, null, AdminPermission.RULES), "else",
                        Triggers.Rule::elseActions, Triggers.Rule::withElseActions));

        Triggers.Kind kind = Triggers.kind(trigger);
        Triggers.Timing timing = kind == null ? Triggers.Timing.NONE : kind.timing();
        if (timing == Triggers.Timing.BEFORE_RESET) {
            set(14, Icons.item(Material.CLOCK, Icons.RULE_AT, player, RuleListMenu.times(rule.at())), type -> {
                if (allowed(AdminPermission.RULES, mine))
                    ask(Message.GUI_PROMPT_RULE_AT, Input.text(RuleListMenu.times(rule.at())), answer -> {
                        List<Duration> at = SettingButtons.parseTimes(answer);
                        if (at == null || at.isEmpty())
                            Message.GUI_INVALID_TIMES.send(player, answer);
                        else
                            edit("at " + answer, r -> r.withAt(at));
                    });
            });
        } else if (timing == Triggers.Timing.BLOCKS_LEFT) {
            set(14, Icons.item(Material.HOPPER, Icons.RULE_AT_REMAINING, player,
                    BlocksLeft.join(rule.atLeft())), type -> {
                if (allowed(AdminPermission.RULES, mine))
                    ask(Message.GUI_PROMPT_RULE_REMAINING, Input.text(BlocksLeft.join(rule.atLeft())), answer -> {
                        List<BlocksLeft> amounts = BlocksLeft.parseList(answer);
                        if (amounts == null)
                            Message.GUI_INVALID_REMAINING.send(player, answer);
                        else
                            edit("at " + answer, r -> r.withAtLeft(amounts));
                    });
            });
        } else if (timing == Triggers.Timing.EVERY) {
            Object every = rule.every() == null ? "-" : Durations.format(rule.every());
            set(14, Icons.item(Material.DAYLIGHT_DETECTOR, Icons.RULE_EVERY, player, every), type -> {
                if (allowed(AdminPermission.RULES, mine))
                    ask(Message.GUI_PROMPT_RULE_EVERY, Input.time(true, rule.every()), answer -> {
                        Duration parsed = RuleListMenu.parseTime(answer);
                        if (parsed == null)
                            Message.GUI_INVALID_COOLDOWN.send(player, answer);
                        else
                            edit("every " + answer, r -> r.withEvery(parsed));
                    });
            });
        } else if (kind != null && (kind.name().equals("enter") || kind.name().equals("leave"))) {
            presence(rule);
        } else if (kind != null && kind.block() && scope.level() != RuleScope.Level.BLOCK
                && scope.level() != RuleScope.Level.DROP) {
            Object match = rule.match() == null ? Message.GUI_RULE_MATCH_ANY.component(player) : rule.match();
            set(14, Icons.item(Material.SPYGLASS, Icons.RULE_MATCH, player, match), type -> {
                switch (type) {
                    case LEFT -> {
                        if (allowed(AdminPermission.RULES, mine))
                            ask(Message.GUI_PROMPT_MATCH,
                                    Input.text(rule.match()),
                                    answer -> edit("match " + answer, r -> r.withMatch(answer)));
                    }
                    case RIGHT, DROP, CONTROL_DROP -> edit("match any", r -> r.withMatch(null));
                    default -> {
                    }
                }
            });
        }

        if (timing != Triggers.Timing.BEFORE_RESET) {
            Object cooldown = rule.cooldown() == null ? Message.GUI_RULE_NO_COOLDOWN.component(player)
                    : Durations.format(rule.cooldown());
            set(22, Icons.item(Material.CLOCK, Icons.RULE_COOLDOWN, player, cooldown), type -> {
                switch (type) {
                    case LEFT -> {
                        if (allowed(AdminPermission.RULES, mine))
                            ask(Message.GUI_PROMPT_RULE_COOLDOWN, Input.time(true, rule.cooldown()), answer -> {
                                Duration parsed = RuleListMenu.parseTime(answer);
                                if (parsed == null)
                                    Message.GUI_INVALID_COOLDOWN.send(player, answer);
                                else
                                    edit("cooldown " + answer.trim(), r -> r.withCooldown(parsed));
                            });
                    }
                    case RIGHT, DROP, CONTROL_DROP -> edit("no cooldown", r -> r.withCooldown(null));
                    default -> {
                    }
                }
            });
        }

        set(bar() + ADD, Icons.item(Icons.REMOVE, Icons.RULE_DELETE, player), type -> {
            if (RuleListMenu.editRules(this, mine, scope, trigger, "delete " + (index + 1), rules -> {
                if (index < rules.size())
                    rules.remove(index);
                return rules;
            }))
                parent.open();
        });
        set(16, Icons.glow(Icons.item(rule.isFinal() ? Material.REDSTONE_TORCH : Material.LEVER, Icons.RULE_FINAL,
                player, (rule.isFinal() ? Message.GUI_ON : Message.GUI_OFF).component(player)), rule.isFinal()),
                type -> edit("final", r -> r.withFinal(!r.isFinal())));
    }

    /**
     * Triggers with an area: how many blocks around the mine count ({@code distance}) and for
     * which regions ({@code region}).
     */
    private void presence(Triggers.Rule rule) {
        Object distance = rule.distance() == null ? Message.GUI_RULE_INSIDE.component(player) : rule.distance();
        set(14, Icons.glow(Icons.item(Material.SPYGLASS, Icons.RULE_DISTANCE, player, distance),
                rule.distance() != null), type -> {
                    if (isReset(type)) {
                        edit("distance off", r -> r.withDistance(null));
                    } else if (allowed(AdminPermission.RULES, mine)) {
                        ask(Message.GUI_PROMPT_RULE_DISTANCE, Input.slider(0, 100, 1, rule.distance() == null ? null
                                : String.valueOf(rule.distance())), answer -> {
                            Double typed = answer.trim().equals("0") ? Double.valueOf(0)
                                    : MineMenus.parsePositive(answer);
                            if (typed == null || typed != Math.floor(typed) || typed > 100)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                edit("distance " + typed.intValue(),
                                        r -> r.withDistance(typed == 0 ? null : typed.intValue()));
                        });
                    }
                });
        Object regions = rule.regions().isEmpty() ? Message.GUI_RULE_ALL_REGIONS.component(player)
                : String.join(", ", rule.regions());
        set(24, Icons.glow(Icons.item(Material.MAP, Icons.RULE_REGIONS, player, regions), !rule.regions().isEmpty()),
                type -> {
                    if (isReset(type)) {
                        edit("region all", r -> r.withRegions(List.of()));
                    } else if (allowed(AdminPermission.RULES, mine)) {
                        // A picked region is added, or removed if the rule has it already
                        new RegionPickMenu(plugin, player, this, mine, picked -> {
                            edit("region " + picked, r -> {
                                List<String> now = new ArrayList<>(r.regions());
                                if (!now.remove(picked))
                                    now.add(picked);
                                return r.withRegions(now);
                            });
                            open();
                        }).open();
                    }
                });
    }

    /** Opens the actions or conditions of this rule as a list of lines. */
    private void lines(LinesMenu.Kind kind, String what, Function<Triggers.Rule, List<String>> get,
            BiFunction<Triggers.Rule, List<String>, Triggers.Rule> set) {
        new LinesMenu(plugin, player, this, mine, kind,
                scope.describe() + " on-" + trigger + " " + (index + 1) + " " + what,
                d -> {
                    Triggers.Rule rule = rule(d);
                    return rule == null ? null : get.apply(rule);
                },
                (d, lines) -> {
                    MineDefaults defaults = plugin.getResetter().defaults();
                    Triggers.Rule rule = rule(d);
                    if (rule == null)
                        return d;
                    List<Triggers.Rule> rules = new ArrayList<>(scope.rules(defaults, d, trigger));
                    rules.set(index, set.apply(rule, lines));
                    return scope.withRules(defaults, d, trigger, rules);
                }).open();
    }

    private void edit(String what, UnaryOperator<Triggers.Rule> change) {
        RuleListMenu.editRules(this, mine, scope, trigger, (index + 1) + " " + what, rules -> {
            if (index < rules.size())
                rules.set(index, change.apply(rules.get(index)));
            return rules;
        });
    }
}
