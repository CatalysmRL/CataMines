package me.catalysmrl.catamines.rules;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Registered actions, targeters and conditions, by lowercase name (aliases included). */
public final class RuleRegistry {

    private final Map<String, RuleComponents.Action> actions = new ConcurrentHashMap<>();
    private final Map<String, RuleComponents.Targeter> targeters = new ConcurrentHashMap<>();
    private final Map<String, RuleComponents.Condition> conditions = new ConcurrentHashMap<>();
    /** The first name of each component, without its aliases. */
    private final Set<String> mainActions = ConcurrentHashMap.newKeySet();
    private final Set<String> mainConditions = ConcurrentHashMap.newKeySet();
    private final Set<String> mainTargeters = ConcurrentHashMap.newKeySet();
    /** Other plugins' placeholders by prefix ({@code <prefix.key>}). */
    private final Map<String, RuleComponents.Placeholder> placeholders = new ConcurrentHashMap<>();

    public void registerAction(RuleComponents.Action action, String name, String... aliases) {
        put(actions, action, name, aliases);
        mainActions.add(name.toLowerCase(Locale.ROOT));
    }

    public void registerTargeter(RuleComponents.Targeter targeter, String name, String... aliases) {
        put(targeters, targeter, name, aliases);
        mainTargeters.add(name.toLowerCase(Locale.ROOT));
    }

    public void registerCondition(RuleComponents.Condition condition, String name, String... aliases) {
        put(conditions, condition, name, aliases);
        mainConditions.add(name.toLowerCase(Locale.ROOT));
    }

    public void registerPlaceholder(RuleComponents.Placeholder placeholder, String prefix) {
        placeholders.put(prefix.toLowerCase(Locale.ROOT), placeholder);
    }

    public @Nullable RuleComponents.Placeholder placeholder(String prefix) {
        return placeholders.get(prefix);
    }

    /** Removes components (by every name they were registered under), e.g. when the plugin that added them stops. */
    public void unregisterActions(Iterable<String> names) {
        names.forEach(name -> actions.remove(name.toLowerCase(Locale.ROOT)));
    }

    public void unregisterTargeters(Iterable<String> names) {
        names.forEach(name -> targeters.remove(name.toLowerCase(Locale.ROOT)));
    }

    public void unregisterConditions(Iterable<String> names) {
        names.forEach(name -> conditions.remove(name.toLowerCase(Locale.ROOT)));
    }

    public void unregisterPlaceholder(String prefix) {
        placeholders.remove(prefix.toLowerCase(Locale.ROOT));
    }

    public @Nullable RuleComponents.Action action(String name) {
        return actions.get(name.toLowerCase(Locale.ROOT));
    }

    public @Nullable RuleComponents.Targeter targeter(String name) {
        return targeters.get(name.toLowerCase(Locale.ROOT));
    }

    public @Nullable RuleComponents.Condition condition(String name) {
        return conditions.get(name.toLowerCase(Locale.ROOT));
    }

    public Set<String> actionNames() {
        return new TreeSet<>(actions.keySet());
    }

    /** The actions without their aliases, sorted. */
    public List<String> mainActionNames() {
        return mainActions.stream().filter(actions::containsKey).sorted().toList();
    }

    /** The conditions without their aliases, sorted. */
    public List<String> mainConditionNames() {
        return mainConditions.stream().filter(conditions::containsKey).sorted().toList();
    }

    /** The targeters without their aliases, sorted. */
    public List<String> mainTargeterNames() {
        return mainTargeters.stream().filter(targeters::containsKey).sorted().toList();
    }

    public Set<String> targeterNames() {
        return new TreeSet<>(targeters.keySet());
    }

    public Set<String> conditionNames() {
        return new TreeSet<>(conditions.keySet());
    }

    private static <T> void put(Map<String, T> map, T component, String name, String... aliases) {
        map.put(name.toLowerCase(Locale.ROOT), component);
        for (String alias : aliases)
            map.put(alias.toLowerCase(Locale.ROOT), component);
    }
}
