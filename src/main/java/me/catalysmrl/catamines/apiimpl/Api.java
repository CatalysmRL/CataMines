package me.catalysmrl.catamines.apiimpl;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.CataMine;
import me.catalysmrl.catamines.api.CataMinesApi;
import me.catalysmrl.catamines.api.rules.RuleAction;
import me.catalysmrl.catamines.api.rules.RuleCondition;
import me.catalysmrl.catamines.api.rules.RulePlaceholder;
import me.catalysmrl.catamines.api.rules.RuleTarget;
import me.catalysmrl.catamines.api.rules.RuleTargeter;
import me.catalysmrl.catamines.rules.Args;
import me.catalysmrl.catamines.rules.RuleComponents;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.rules.RuleRegistry;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.Variables;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** {@link CataMinesApi}, registered with Bukkit's services when the plugin is enabled. */
public final class Api implements CataMinesApi, Listener {

    private final CataMines plugin;

    public Api(CataMines plugin) {
        this.plugin = plugin;
    }

    @Override
    public String version() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public Collection<CataMine> mines() {
        return plugin.getMineRegistry().all().stream().map(mine -> (CataMine) new MineView(plugin, mine.name()))
                .toList();
    }

    @Override
    public Optional<CataMine> mine(String name) {
        return plugin.getMineRegistry().get(name).map(mine -> new MineView(plugin, mine.name()));
    }

    @Override
    public Optional<CataMine> mineAt(Location location) {
        for (Mine mine : plugin.getMineRegistry().all()) {
            MineView view = new MineView(plugin, mine.name());
            if (view.contains(location))
                return Optional.of(view);
        }
        return Optional.empty();
    }

    @Override
    public Optional<String> variable(String name, @Nullable String mine, @Nullable UUID player) {
        Variables.Ref ref = ref(name, mine, player);
        return Optional.ofNullable(plugin.getVariables().get(ref, mine, player));
    }

    @Override
    public void setVariable(String name, @Nullable String mine, @Nullable UUID player, @Nullable String value,
            @Nullable Duration lasting) {
        Variables.Ref ref = ref(name, mine, player);
        if (value == null)
            plugin.getVariables().set(ref, mine, player, null);
        else
            plugin.getVariables().setFor(ref, mine, player, value, lasting);
    }

    /** The variable, checked for the mine and player its scope needs. */
    private static Variables.Ref ref(String name, @Nullable String mine, @Nullable UUID player) {
        Variables.Ref ref = Variables.parse(name);
        if (ref.scope().perMine() && mine == null)
            throw new IllegalArgumentException("'" + name + "' belongs to a mine: give the mine's name");
        if (ref.scope().perPlayer() && player == null)
            throw new IllegalArgumentException("'" + name + "' belongs to a player: give the player's UUID");
        return ref;
    }

    // ---- Rule components and placeholders of other plugins ----

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_-]*");
    /** Placeholder prefixes CataMines uses itself. */
    private static final Set<String> OWN_PREFIXES = Set.of("mine", "block", "var", "trigger",
            "target", "stats", "warning", "param", "reset", "drop", "hit", "interact", "repeat", "variant", "text",
            "lang", "region", "player", "item", "mob", "killer");
    /** What each plugin added, removed again when it's disabled. */
    private final Map<Plugin, List<Runnable>> added = new HashMap<>();

    @Override
    public synchronized void registerAction(Plugin plugin, String name, RuleAction action, String... aliases) {
        RuleRegistry rules = plugin().getRuleRegistry();
        List<String> names = names(name, aliases, n -> rules.action(n) != null, "action");
        rules.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                action.run(new Call(ctx, target, args));
            }

            @Override
            public void validate(Args args) {
                action.validate(new Arguments(args));
            }
        }, name, aliases);
        added(plugin, () -> rules.unregisterActions(names));
    }

    @Override
    public synchronized void registerCondition(Plugin plugin, String name, RuleCondition condition,
            String... aliases) {
        RuleRegistry rules = plugin().getRuleRegistry();
        List<String> names = names(name, aliases, n -> rules.condition(n) != null, "condition");
        rules.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                return condition.test(new Call(ctx, target, args));
            }

            @Override
            public void validate(Args args) {
                condition.validate(new Arguments(args));
            }
        }, name, aliases);
        added(plugin, () -> rules.unregisterConditions(names));
    }

    @Override
    public synchronized void registerTargeter(Plugin plugin, String name, RuleTargeter targeter,
            String... aliases) {
        RuleRegistry rules = plugin().getRuleRegistry();
        List<String> names = names(name, aliases, n -> rules.targeter(n) != null, "targeter");
        rules.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<RuleTarget> targets = targeter.targets(new Call(ctx, ctx.triggerTarget(), args));
                return targets == null ? List.of() : targets.stream().filter(Objects::nonNull)
                        .map(Call::internal).toList();
            }

            @Override
            public void validate(Args args) {
                targeter.validate(new Arguments(args));
            }
        }, name, aliases);
        added(plugin, () -> rules.unregisterTargeters(names));
    }

    @Override
    public synchronized void registerPlaceholder(Plugin plugin, String prefix, RulePlaceholder placeholder) {
        RuleRegistry rules = plugin().getRuleRegistry();
        if (prefix == null || !NAME.matcher(prefix).matches())
            throw new IllegalArgumentException("placeholder prefix '" + prefix
                    + "': start with a lowercase letter, then letters, digits, _ and -");
        if (OWN_PREFIXES.contains(prefix) || rules.placeholder(prefix) != null)
            throw new IllegalArgumentException("placeholder prefix '" + prefix + "' is already taken");
        rules.registerPlaceholder((ctx, target, key) -> placeholder.value(new Call(ctx, target), key), prefix);
        added(plugin, () -> rules.unregisterPlaceholder(prefix));
    }

    /** The name and aliases, checked: valid and not taken. */
    private static List<String> names(String name, String[] aliases,
            Predicate<String> taken, String kind) {
        List<String> names = new ArrayList<>();
        names.add(name);
        names.addAll(List.of(aliases));
        for (String n : names) {
            if (n == null || !NAME.matcher(n).matches())
                throw new IllegalArgumentException(kind + " name '" + n + "': start with a lowercase letter, then letters, digits, _ and -");
            if (taken.test(n))
                throw new IllegalArgumentException(kind + " name '" + n + "' is already taken");
        }
        return names;
    }

    /** Remembers what to remove when the plugin stops, and loads the mines again (they may use it now). */
    private void added(Plugin plugin, Runnable remove) {
        added.computeIfAbsent(plugin, p -> new ArrayList<>()).add(remove);
        plugin().getResetter().clearCache();
    }

    @EventHandler
    public synchronized void onDisable(PluginDisableEvent event) {
        List<Runnable> removals = added.remove(event.getPlugin());
        if (removals == null)
            return;
        removals.forEach(Runnable::run);
        plugin().getResetter().clearCache();
    }

    private CataMines plugin() {
        return plugin;
    }
}
