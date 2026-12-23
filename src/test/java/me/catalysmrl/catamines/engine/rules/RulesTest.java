package me.catalysmrl.catamines.engine.rules;

import me.catalysmrl.catamines.model.yaml.Ticks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class RulesTest {

    @Test
    void semicolonsSeparateArgumentsToo() throws Exception {
        ActionLine line = LineParser.parseAction("drop{table=gems; glow=aqua, owner=30s} @trigger");
        assertEquals(Map.of("table", "gems", "glow", "aqua", "owner", "30s"), line.action().args());
        // Quoted values keep them
        assertEquals("Hi; welcome", LineParser.parseAction("message{m=\"Hi; welcome\"}").action().args().get("m"));
        // Item syntax keeps its commas
        assertEquals("diamond_sword[enchantments={sharpness:5},unbreakable={}]", LineParser.parseAction(
                "give{item=diamond_sword[enchantments={sharpness:5},unbreakable={}]; amount=2}").action().args().get("item"));
    }

    @Test
    void parsesFullLines() throws Exception {
        ActionLine line = LineParser.parseAction(
                "message{m=\"&bYou found a rare diamond block!\"} @PlayersInRadius{r=10} ?permission{p=mines.vip} ?!chance{c=50}");

        assertEquals(new ActionLine.Component("message", Map.of("m", "&bYou found a rare diamond block!")), line.action());
        assertEquals(new ActionLine.Component("playersinradius", Map.of("r", "10")), line.targeter());
        assertEquals(List.of(
                new ActionLine.InlineCondition(new ActionLine.Component("permission", Map.of("p", "mines.vip")), false),
                new ActionLine.InlineCondition(new ActionLine.Component("chance", Map.of("c", "50")), true)),
                line.conditions());
    }

    @Test
    void readsConditionsOfTheTrigger() throws Exception {
        ActionLine.Component vip = new ActionLine.Component("permission", Map.of("p", "vip"));
        assertEquals(List.of(
                new ActionLine.InlineCondition(vip, false, true),
                new ActionLine.InlineCondition(vip, true, true),
                new ActionLine.InlineCondition(vip, true, false)),
                LineParser.parseAction("message{m=hi} @playersNearMine ?~permission{p=vip} ?~!permission{p=vip} "
                        + "?!permission{p=vip}").conditions());
    }

    @Test
    void readsBareComparisonsAsCompare() throws Exception {
        assertEquals(new ActionLine.InlineCondition(new ActionLine.Component(LineParser.COMPARE,
                Map.of("v", "<var.mine.player.blocks> % 100 == 0")), false),
                LineParser.parseCondition(" <var.mine.player.blocks> % 100 == 0 "));
        assertEquals("!(<var.player.level> > 5)", LineParser.parseCondition("!(<var.player.level> > 5)").condition()
                .args().get("v"));
        // Names still work as before
        ActionLine.InlineCondition negated = LineParser.parseCondition("!permission{p=vip}");
        assertEquals("permission", negated.condition().name());
        assertTrue(negated.negated());
    }

    @Test
    void readsDelayLines() throws Exception {
        ActionLine delay = LineParser.parseAction("delay 20");
        assertEquals(new ActionLine.Component(LineParser.DELAY, Map.of("t", "20")), delay.action());
        assertNull(delay.targeter());
        assertEquals("1.5s", LineParser.parseAction("  WAIT 1.5s ").action().args().get("t"));
        assertEquals("<param.time>", LineParser.parseAction("delay <param.time>").action().args().get("t"));
        // The usual form still works
        ActionLine braces = LineParser.parseAction("delay{t=2s}");
        assertEquals("delay", braces.action().name());
        assertEquals("2s", braces.action().args().get("t"));
        assertEquals("waiting", LineParser.parseAction("waiting{}").action().name());
    }

    @ParameterizedTest
    @CsvSource({ "20, 20", "20t, 20", "5 ticks, 5", "1s, 20", "1.5s, 30", "0.25 seconds, 5", "2m, 2400", "1h, 72000", "1.5 hours, 108000" })
    void readsTimes(String time, long ticks) {
        assertEquals(ticks, Ticks.parse(time).orElseThrow());
    }

    @Test
    void rejectsOtherTimes() {
        for (String time : List.of("", "abc", "-5", "1d", "5 s s", "1ms"))
            assertTrue(Ticks.parse(time).isEmpty(), time);
    }

    @Test
    void parsesShortForms() throws Exception {
        ActionLine bare = LineParser.parseAction("canceldrops");
        assertEquals(new ActionLine.Component("canceldrops", Map.of()), bare.action());
        assertNull(bare.targeter());
        assertTrue(bare.conditions().isEmpty());

        assertEquals(Map.of(), LineParser.parseAction("canceldrops{}").action().args());
        assertEquals(Map.of("amount", "100"), LineParser.parseAction("  money{ amount = 100 }  ").action().args());
    }

    @Test
    void parsesTrickyValues() throws Exception {
        // Commas and braces inside quotes, escaped quotes, single quotes, nested braces in bare values
        assertEquals("a, b} c", LineParser.parseAction("message{m=\"a, b} c\"}").action().args().get("m"));
        assertEquals("say \"hi\"", LineParser.parseAction("command{c=\"say \\\"hi\\\"\"}").action().args().get("c"));
        assertEquals("it's", LineParser.parseAction("message{m='it\\'s'}").action().args().get("m"));
        assertEquals("diamond_sword[enchantments={sharpness:5}]",
                LineParser.parseAction("give{item=diamond_sword[enchantments={sharpness:5}]}").action().args().get("item"));
        assertEquals(Map.of("item", "beacon", "amount", "2"),
                LineParser.parseAction("drop{item=beacon,amount=2}").action().args());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "''                                   | expected action name",
            "message{m=hi                          | missing '}'",
            "message{m=\"hi}                        | missing closing \"",
            "message{m}                            | expected '=' after 'm'",
            "message{m=a,m=b}                      | argument 'm' given twice",
            "message @trigger @trigger             | only one @targeter",
            "message garbage                       | expected @targeter or ?condition",
            "message@trigger                       | expected a space",
            "message ?~                            | expected condition name",
            "1message                              | must start with a letter",
    })
    void reportsSyntaxErrors(String line, String expected) {
        LineParser.ParseException e = assertThrows(LineParser.ParseException.class, () -> LineParser.parseAction(line));
        assertTrue(e.getMessage().contains(expected), e.getMessage());
        assertTrue(e.getMessage().contains("(at character "), e.getMessage());
    }

    @Test
    void parsesRuleConditions() throws Exception {
        assertEquals(new ActionLine.InlineCondition(new ActionLine.Component("permission", Map.of("p", "vip")), false),
                LineParser.parseCondition("permission{p=vip}"));
        assertTrue(LineParser.parseCondition("!permission{p=vip}").negated());
        assertThrows(LineParser.ParseException.class, () -> LineParser.parseCondition("permission{p=vip} @trigger"));
    }

    @Test
    void replacesPlaceholders() {
        Map<String, String> values = Map.of("trigger.name", "Steve", "mine.name", "Diamond_Mine");
        assertEquals("Steve broke a block in Diamond_Mine <unknown> <x",
                Placeholders.apply("<trigger.name> broke a block in <Mine.Name> <unknown> <x", values::get));
        assertEquals("$1 <a", Placeholders.apply("<v> <a", key -> key.equals("v") ? "$1" : null));
    }

    // ---- Evaluator ----

    record TestRule(String name, boolean matches, boolean conditions, boolean isFinal) implements RuleEvaluator.Rule<List<String>> {
        @Override
        public boolean matches(List<String> log) {
            return matches;
        }

        @Override
        public boolean conditionsHold(List<String> log) {
            return conditions;
        }

        @Override
        public void run(List<String> log) {
            log.add(name);
        }
    }

    static TestRule rule(String name) {
        return new TestRule(name, true, true, false);
    }

    @Test
    void runsRulesInOrderUntilAFinalOneRuns() {
        List<String> log = new ArrayList<>();
        int ran = RuleEvaluator.run(List.of(
                rule("block"),
                new TestRule("vip", true, false, true),   // conditions fail: skipped, final doesn't apply
                new TestRule("other-ore", false, true, false), // match fails
                new TestRule("step", true, true, true),    // runs and stops
                rule("mine")), log);
        assertEquals(List.of("block", "step"), log);
        assertEquals(2, ran);
    }

    @Test
    void vipExampleFromTheSpec() {
        Predicate<Boolean> isVip = vip -> vip;
        for (boolean vip : new boolean[] { true, false }) {
            List<String> log = new ArrayList<>();
            RuleEvaluator.run(List.of(
                    new TestRule("$1000", true, isVip.test(vip), true),
                    rule("$100")), log);
            assertEquals(vip ? List.of("$1000") : List.of("$100"), log);
        }
    }

    /** A rule with an else branch. */
    record ElseRule(String name, boolean conditions, boolean isFinal) implements RuleEvaluator.Rule<List<String>> {
        @Override
        public boolean matches(List<String> log) {
            return true;
        }

        @Override
        public boolean conditionsHold(List<String> log) {
            return conditions;
        }

        @Override
        public void run(List<String> log) {
            log.add(name);
        }

        @Override
        public boolean runOtherwise(List<String> log) {
            log.add(name + " else");
            return true;
        }
    }

    @Test
    void runsElseWhenConditionsFail() {
        List<String> log = new ArrayList<>();
        int ran = RuleEvaluator.run(List.of(
                new ElseRule("vip", false, false),
                new ElseRule("member", true, false),
                new ElseRule("final", false, true), // its else ran, so final stops the rest
                rule("never")), log);
        assertEquals(List.of("vip else", "member", "final else"), log);
        assertEquals(3, ran);
    }

    // ---- Condition logic ----

    private static String show(ConditionTree tree) {
        return switch (tree) {
            case ConditionTree.Leaf leaf -> (leaf.condition().negated() ? "!" : "") + leaf.condition().condition().name()
                    + (leaf.condition().condition().name().equals(LineParser.COMPARE)
                    ? "[" + leaf.condition().condition().args().get("v") + "]" : "");
            case ConditionTree.Not not -> "not(" + show(not.part()) + ")";
            case ConditionTree.All all -> "all(" + String.join(", ", all.parts().stream().map(RulesTest::show).toList()) + ")";
            case ConditionTree.Any any -> "any(" + String.join(", ", any.parts().stream().map(RulesTest::show).toList()) + ")";
        };
    }

    @ParameterizedTest
    @CsvSource(delimiterString = " => ", quoteCharacter = '`', value = {
            "permission{p=vip} => permission",
            "permission{p=vip} || permission{p=mvp} => any(permission, permission)",
            "a && b || c => any(all(a, b), c)",
            "a && (b || !c) => all(a, any(b, !c))",
            "!(a || b) => not(any(a, b))",
            "(a) => a",
            "<var.player.level> >= 10 || permission{p=vip} => any(compare[<var.player.level> >= 10], permission)",
            "(<var.x> + 1) > 2 => compare[(<var.x> + 1) > 2]",
            "!(<var.x> > 5) => not(compare[<var.x> > 5])",
            "message{m=\"a || b\"} && b => all(message, b)",
            "x{v='(a && b)'} => x",
    })
    void parsesConditionLogic(String line, String expected) throws Exception {
        assertEquals(expected, show(LineParser.parseConditionTree(line)));
    }

    @Test
    void reportsConditionLogicErrors() {
        LineParser.ParseException e = assertThrows(LineParser.ParseException.class,
                () -> LineParser.parseConditionTree("permission{p=vip} || "));
        assertTrue(e.getMessage().startsWith("expected a condition"), e.getMessage());
        e = assertThrows(LineParser.ParseException.class,
                () -> LineParser.parseConditionTree("a || permission{p=vip"));
        assertTrue(e.getMessage().contains("(at character 22)"), e.getMessage());
    }
}
