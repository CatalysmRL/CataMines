package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.engine.rules.ActionLine;
import me.catalysmrl.catamines.engine.rules.LineParser;
import me.catalysmrl.catamines.lang.LangFiles;
import me.catalysmrl.catamines.rules.Args;
import me.catalysmrl.catamines.rules.BuiltInComponents;
import me.catalysmrl.catamines.rules.RuleRegistry;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuleCatalogTest {

    /** Registering only needs a server that is there (for block tags), not one that works. */
    private static RuleRegistry registry() throws Exception {
        Field field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[] { Server.class },
                (proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null));
        try {
            RuleRegistry registry = new RuleRegistry();
            BuiltInComponents.register(registry);
            return registry;
        } finally {
            field.set(null, before);
        }
    }

    @Test
    void hasEveryBuiltInComponent() throws Exception {
        RuleRegistry registry = registry();
        Set<String> actions = new TreeSet<>(registry.mainActionNames());
        actions.add("delay"); // not a component
        assertEquals(actions, names(RuleCatalog.Kind.ACTION));
        assertEquals(new TreeSet<>(registry.mainConditionNames()), names(RuleCatalog.Kind.CONDITION));
        assertEquals(new TreeSet<>(registry.mainTargeterNames()), names(RuleCatalog.Kind.TARGETER));
    }

    private static Collection<String> names(RuleCatalog.Kind kind) {
        Set<String> names = new TreeSet<>();
        RuleCatalog.ENTRIES.stream().filter(entry -> entry.kind() == kind)
                .forEach(entry -> names.add(entry.name().toLowerCase()));
        return names;
    }

    @Test
    void examplesAreValid() throws Exception {
        RuleRegistry registry = registry();
        List<String> problems = new ArrayList<>();
        for (RuleCatalog.Entry entry : RuleCatalog.ENTRIES) {
            try {
                switch (entry.kind()) {
                    case ACTION -> {
                        ActionLine line = LineParser.parseAction(entry.example());
                        assertEquals(entry.name(), line.action().name());
                        if (line.targeter() != null)
                            registry.targeter(line.targeter().name()).validate(new Args(line.targeter().args()));
                        if (!entry.name().equals("delay"))
                            registry.action(entry.name()).validate(new Args(line.action().args()));
                    }
                    case CONDITION -> {
                        ActionLine.Component condition = LineParser.parseCondition(entry.example()).condition();
                        assertEquals(entry.name(), condition.name());
                        registry.condition(entry.name()).validate(new Args(condition.args()));
                    }
                    case TARGETER -> registry.targeter(entry.name()).validate(new Args(LineParser.parseAction("x "
                            + entry.example()).targeter().args()));
                }
            } catch (IllegalArgumentException e) {
                // Names (particles, mobs, ...) can only be looked up on a server
                if (!e.getMessage().matches("(?s).*' isn't a.*|unknown enchantment.*")
                        && !e.getMessage().startsWith("needs the "))
                    problems.add(entry.example() + ": " + e.getMessage());
            } catch (LinkageError | NullPointerException e) {
                // Its arguments are fine, the rest needs a server
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void everyEntryIsExplained() throws Exception {
        Map<String, Object> texts;
        try (var in = RuleCatalogTest.class.getResourceAsStream("/lang/en.yml")) {
            texts = LangFiles.read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        Set<String> keys = new TreeSet<>();
        RuleCatalog.ENTRIES.forEach(entry -> keys.add(entry.key()));
        Set<String> explained = new TreeSet<>(texts.keySet());
        explained.removeIf(key -> !key.startsWith("rules."));
        assertEquals(keys, explained);
    }

    @Test
    void putsTargetersIntoTheLine() {
        assertEquals("heal @origin", RuleCatalog.withTargeter("heal", "@origin"));
        assertEquals("heal @origin", RuleCatalog.withTargeter("heal @trigger", "@origin"));
        assertEquals("message{m=\"hi @all }\"} @ring{r=2} ?chance{c=5}",
                RuleCatalog.withTargeter("message{m=\"hi @all }\"} @pnm{d=5, x=\"} y\"} ?chance{c=5}", "@ring{r=2}"));
        assertEquals("give{item=a[b={c:1}]} @origin ?sneaking",
                RuleCatalog.withTargeter("give{item=a[b={c:1}]} ?sneaking", "@origin"));
        assertEquals("message{m=\"open", RuleCatalog.withTargeter("message{m=\"open", "").strip());
    }

    @Test
    void namesFromOtherPluginsGetTheirOwnGroup() {
        assertEquals(List.of("coolaction"), RuleCatalog.groups(RuleCatalog.Kind.ACTION, List.of("message",
                "coolaction")).get(RuleCatalog.Group.PLUGINS).stream().map(RuleCatalog.Entry::example).toList());
    }
}
