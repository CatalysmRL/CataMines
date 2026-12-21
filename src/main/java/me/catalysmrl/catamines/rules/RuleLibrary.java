package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.model.LibraryRule;
import me.catalysmrl.catamines.model.yaml.MineFormatException;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * The named rules of {@code rules.yml}, which mine rules call with {@code rule{r=name}}. Rules are compiled the
 * first time they're needed (other plugins may still be registering components while this loads), see
 * {@link #compileAll()}. Main thread only.
 */
public final class RuleLibrary {

    private final Path file;
    private final RuleRegistry registry;
    private final Logger logger;
    private Map<String, LibraryRule> rules = Map.of();
    private final Map<String, CompiledRule> compiled = new HashMap<>();
    // Rules that didn't compile (already reported)
    private final Set<String> failed = new HashSet<>();
    private final List<String> problems = new ArrayList<>();

    public RuleLibrary(Path file, RuleRegistry registry, Logger logger) {
        this.file = file;
        this.registry = registry;
        this.logger = logger;
    }

    /** (Re)reads {@code rules.yml}. Problems are logged and kept for {@link #problems()}. */
    public void load() {
        rules = Map.of();
        compiled.clear();
        failed.clear();
        problems.clear();
        if (!Files.exists(file))
            return;
        try {
            rules = MineReader.readLibrary(Files.readString(file, StandardCharsets.UTF_8));
        } catch (MineFormatException e) {
            e.getProblems().forEach(problem -> problems.add("rules.yml: " + problem));
        } catch (IOException e) {
            problems.add("rules.yml: " + e.getMessage());
        }
        problems.forEach(logger::warning);
    }

    /** Compiles every rule, so mistakes in their lines are reported now and not on first use. */
    public void compileAll() {
        rules.keySet().forEach(this::compiled);
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }

    public @Nullable LibraryRule get(String name) {
        return rules.get(name);
    }

    public List<String> names() {
        return List.copyOf(rules.keySet());
    }

    /** The compiled rule, or null if there's none by that name or it has problems (logged once). */
    public @Nullable CompiledRule compiled(String name) {
        CompiledRule rule = compiled.get(name);
        if (rule != null || !rules.containsKey(name) || failed.contains(name))
            return rule;
        List<String> found = new ArrayList<>();
        rule = CompiledRules.compileRule(rules.get(name).rule(), "rules.yml: " + name, registry, logger, found);
        if (rule == null || !found.isEmpty()) {
            failed.add(name);
            found.forEach(problem -> {
                problems.add(problem);
                logger.warning(problem);
            });
            return null;
        }
        compiled.put(name, rule);
        return rule;
    }

}
