package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.engine.DropRoller;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.SplittableRandom;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class DropsTest {

    static BlockEntry firstEntry(MineDefinition mine) {
        return ((Step.Blocks) mine.variants().get("v").steps().getFirst().content()).entries().getFirst();
    }

    @Test
    void readsListAndMapForms() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: diamond_ore
                            chance: 1
                            drops:
                              - diamond
                              - item: emerald
                                amount: 1-3
                                chance: 12.5
                                fortune: true
                                if: [ "!enchant{e=silk_touch}" ]
                """), "test");
        Drops drops = firstEntry(mine).drops();
        assertTrue(drops.replace());
        assertEquals(new Drops.Item("diamond", 1, 1, 100, false, List.of()), drops.items().get(0));
        assertEquals(new Drops.Item("emerald", 1, 3, 12.5, true, List.of("!enchant{e=silk_touch}")),
                drops.items().get(1));

        MineDefinition keep = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            chance: 1
                            drops: { replace: false, items: [ { item: coal, amount: 2 } ] }
                """), "test");
        Drops kept = firstEntry(keep).drops();
        assertFalse(kept.replace());
        assertEquals(2, kept.items().getFirst().min());
        assertEquals(2, kept.items().getFirst().max());
    }

    @Test
    void roundTrips() throws Exception {
        for (String drops : List.of(
                "[ diamond, { item: emerald, amount: 1-3, chance: 12.5, fortune: true, if: [ \"chance{c=5}\" ] } ]",
                "{ replace: false, items: [ coal ] }",
                "[]")) {
            MineDefinition mine = MineReader.read(mine("""
                    variants:
                      v:
                        steps:
                          - fill: cube
                            blocks:
                              - { block: stone, weight: 1, drops: %s }
                    """.formatted(drops)), "test");
            assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"), drops);
        }
    }

    @Test
    void reportsProblems() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            chance: 1
                            drops:
                              - { item: coal, amount: 3-1 }
                              - { item: coal, amount: lots }
                              - { item: coal, chance: 150 }
                              - { item: coal, fortnue: true }
                          - block: dirt
                            chance: 1
                            drops: { replace: maybe, itmes: [] }
                """));
        String entry = "variants.v.steps[0].blocks[0].drops";
        assertProblem(problems, entry + "[0].amount: '3-1' must be between 1 and 6400, smallest first");
        assertProblem(problems, entry + "[1].amount: 'lots' must be an amount");
        assertProblem(problems, entry + "[2].chance: must be a percentage");
        assertProblem(problems, entry + "[3].fortnue: unknown key");
        assertProblem(problems, "variants.v.steps[0].blocks[1].drops.replace: must be true or false");
        assertProblem(problems, "variants.v.steps[0].blocks[1].drops.itmes: unknown key");
    }

    @Test
    void readsAndWritesDropRollModes() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: beacon
                            chance: 1
                            drops:
                              roll: weighted
                              items:
                                - { item: beacon, chance: 90 }
                                - { item: "@enchanted_beacon", chance: 10 }
                """), "test");
        Drops drops = firstEntry(mine).drops();
        assertTrue(drops.replace());
        assertEquals(me.catalysmrl.catamines.model.RollMode.WEIGHTED, drops.roll());
        assertEquals(drops, firstEntry(MineReader.read(MineWriter.write(mine), "test")).drops());
        // The plain list form stays when nothing else is set
        Drops each = drops.withRoll(me.catalysmrl.catamines.model.RollMode.EACH);
        assertEquals(each, firstEntry(MineReader.read(MineWriter.write(mine.withVariant("v",
                mine.variants().get("v").withStep(0, mine.variants().get("v").steps().getFirst()
                        .withContent(new Step.Blocks(List.of(firstEntry(mine).withDrops(each)))))
        )), "test")).drops());

        List<String> problems = problems("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            chance: 1
                            drops: { roll: cycle, items: [ coal ] }
                """);
        assertProblem(problems, "variants.v.steps[0].blocks[0].drops.roll: drops can only roll each or weighted");
    }

    @Test
    void readsAndWritesDropRules() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            chance: 1
                            drops:
                              - item: "@legendary_key"
                                chance: 0.01
                                on-drop:
                                  - "sound{s=ui.toast.challenge_complete} @trigger"
                                  - if: [ "permission{p=vip}" ]
                                    do: [ "message{m=\\"Lucky!\\"} @trigger" ]
                """), "test");
        Drops.Item key = firstEntry(mine).drops().items().getFirst();
        List<me.catalysmrl.catamines.model.Triggers.Rule> rules = key.triggers().get(Drops.Item.DROP);
        assertEquals(2, rules.size());
        assertEquals(List.of("sound{s=ui.toast.challenge_complete} @trigger"), rules.get(0).actions());
        assertEquals(List.of("permission{p=vip}"), rules.get(1).conditions());

        MineDefinition again = MineReader.read(MineWriter.write(mine), "test");
        assertEquals(key, firstEntry(again).drops().items().getFirst());

        List<String> problems = problems("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            chance: 1
                            drops:
                              - item: coal
                                on-drop: [ "" ]
                """);
        assertProblem(problems, "variants.v.steps[0].blocks[0].drops[0].on-drop[0]: is empty");
    }

    @Test
    void rollsAmountsAndFortuneLikeVanillaOres() {
        SplittableRandom random = new SplittableRandom(1);
        Drops.Item range = new Drops.Item("coal", 1, 3, 100, false, List.of());
        Drops.Item ore = new Drops.Item("diamond", 1, 1, 100, true, List.of());
        int[] seen = new int[5];
        double fortuneTotal = 0;
        for (int i = 0; i < 100_000; i++) {
            seen[DropRoller.amount(range, 3, random)]++; // no fortune: 3 is ignored
            int amount = DropRoller.amount(ore, 3, random);
            assertTrue(amount >= 1 && amount <= 4);
            fortuneTotal += amount;
            assertEquals(1, DropRoller.amount(ore, 0, random));
        }
        assertEquals(0, seen[0]);
        assertEquals(0, seen[4]);
        assertTrue(seen[1] > 30_000 && seen[2] > 30_000 && seen[3] > 30_000);
        assertEquals(2.2, fortuneTotal / 100_000, 0.03); // Fortune III averages 2.2x

        Drops.Item rare = new Drops.Item("emerald", 1, 1, 10, false, List.of());
        int drops = 0;
        for (int i = 0; i < 100_000; i++) {
            if (DropRoller.rollsChance(rare, random))
                drops++;
        }
        assertEquals(0.1, drops / 100_000.0, 0.005);
    }

    @Test
    void readsAndWritesTablesMathAndOwners() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              replace: false
                              items:
                                - { table: keys, chance: 50, amount: 2 }
                                - { item: emerald, chance: "0.5 * (1 + <var.player.luck>)", amount: "1 + <var.x>" }
                                - { item: "@rare_key", chance: "5%", owner: true }
                                - { item: diamond, owner: 30s }
                drops:
                  - table: keys
                  - { item: gold_nugget, chance: 10 }
                """), "test");
        List<Drops.Item> items = firstEntry(mine).drops().items();
        assertTrue(items.get(0).table());
        assertEquals("keys", items.get(0).item());
        assertEquals(2, items.get(0).min());
        assertEquals("0.5 * (1 + <var.player.luck>)", items.get(1).chanceMath());
        assertEquals("1 + <var.x>", items.get(1).amountMath());
        assertEquals(5, items.get(2).chance());
        assertNull(items.get(2).chanceMath());
        assertEquals(Drops.Item.OWNER_FOREVER, items.get(2).owner());
        assertEquals(java.time.Duration.ofSeconds(30), items.get(3).owner());

        assertFalse(mine.drops().replace());
        assertEquals(List.of(Drops.Item.ofTable("keys"), new Drops.Item("gold_nugget", 1, 1, 10, false, List.of())),
                mine.drops().items());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void reportsTableAndMathProblems() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              - { item: coal, table: keys }
                              - { table: keys, fortune: true, owner: true }
                              - { item: coal, owner: soon }
                              - { item: coal, chance: lots }
                              - { amount: 2 }
                drops: { replace: true, items: [ coal ] }
                """));
        String entry = "variants.v.steps[0].blocks[0].drops";
        assertProblem(problems, entry + "[0]: has both item and table");
        assertProblem(problems, entry + "[1].fortune: only works on items");
        assertProblem(problems, entry + "[1].owner: only works on items");
        assertProblem(problems, entry + "[2].owner: 'soon' must be true, false or a time");
        assertProblem(problems, entry + "[3].chance: 'lots' must be a percentage or math");
        assertProblem(problems, entry + "[4]: needs an item (or a table)");
        assertProblem(problems, "drops.replace: only a block's own drops can replace");
    }

    @Test
    void readsDropTables() throws Exception {
        var tables = MineReader.readDropTables("""
                keys:
                  - { item: "@vote_key", chance: 1, owner: 30s }
                  - table: gems
                gems:
                  roll: weighted
                  chance: 5
                  items:
                    - { item: emerald, chance: 70 }
                    - { item: diamond, chance: 30 }
                """);
        assertEquals(List.of("keys", "gems"), List.copyOf(tables.keySet()));
        assertTrue(tables.get("keys").items().get(1).table());
        assertEquals(me.catalysmrl.catamines.model.RollMode.Kind.WEIGHTED, tables.get("gems").roll().kind());
        assertEquals(5, tables.get("gems").chance());
        assertEquals(100, tables.get("keys").chance());
        // Written in the long form, so the chance is kept
        assertEquals(5.0, ((java.util.Map<?, ?>) MineWriter.drops(tables.get("gems"), true)).get("chance"));
        assertInstanceOf(List.class, MineWriter.drops(tables.get("keys"), true)); // the short form without one
        assertTrue(MineReader.readDropTables("").isEmpty());

        MineFormatException e = assertThrows(MineFormatException.class,
                () -> MineReader.readDropTables("Bad Name: [ coal ]\nok: { replace: false, items: [] }\nnever: { chance: 0, items: [] }"));
        assertProblem(e.getProblems(), "never.chance: must be more than 0");
        assertProblem(e.getProblems(), "Bad Name: a table name may only contain");
        assertProblem(e.getProblems(), "ok.replace: only a block's own drops");
    }

    @Test
    void rollsAmountsFromMath() {
        SplittableRandom random = new SplittableRandom(2);
        int[] seen = new int[3];
        for (int i = 0; i < 100_000; i++)
            seen[DropRoller.amount(1.5, false, 0, random)]++;
        assertEquals(0, seen[0]);
        assertEquals(0.5, seen[2] / 100_000.0, 0.01); // 1.5 is 1 or 2, half the time each
        assertEquals(0, DropRoller.amount(0, false, 0, random));
        assertEquals(0, DropRoller.amount(-3, true, 3, random));
        assertEquals(0, DropRoller.amount(Double.NaN, false, 0, random));
        assertEquals(DropRoller.MAX_AMOUNT, DropRoller.amount(1e9, false, 0, random));
        assertFalse(DropRoller.rollsChance(0, random));
        assertTrue(DropRoller.rollsChance(250, random));
    }

    @Test
    void readsAndWritesDropEffects() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              - { item: "@rare_key", glow: true, beam: gold, beam-style: pillar, show-name: true }
                              - { item: diamond, glow: "#ff8800", beam: false, show-name: "<gold>Lucky <trigger.name>!" }
                """), "test");
        List<Drops.Item> items = firstEntry(mine).drops().items();
        assertEquals(new Drops.Effects(Drops.Effects.AUTO, "gold", Drops.Effects.AUTO, true), items.get(0).effects());
        assertEquals(new Drops.Effects("#ff8800", null, "<gold>Lucky <trigger.name>!"), items.get(1).effects());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));

        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              - { item: coal, glow: sparkly }
                              - { table: keys, beam: true }
                              - { item: coal, beam-style: pillar }
                              - { item: coal, beam: true, beam-style: laser }
                """));
        String entry = "variants.v.steps[0].blocks[0].drops";
        assertProblem(problems, entry + "[0].glow: 'sparkly' must be true, false, a color");
        assertProblem(problems, entry + "[1].beam: only works on items");
        assertProblem(problems, entry + "[2].beam-style: needs a beam");
        assertProblem(problems, entry + "[3].beam-style: 'laser' must be particles or pillar");
    }

    @Test
    void readsAndWritesPity() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              - { item: "@legendary_key", chance: 0.01, pity: 1000 }
                """), "test");
        Drops.Item key = firstEntry(mine).drops().items().getFirst();
        assertEquals(1000, key.pity());
        assertEquals("@legendary_key", key.pityKey());
        assertEquals("table:gems", Drops.Item.ofTable("gems").pityKey());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));

        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              roll: weighted
                              items:
                                - { item: coal, pity: 10 }
                                - { item: iron_ingot, pity: 1 }
                """));
        String entry = "variants.v.steps[0].blocks[0].drops.items";
        assertProblem(problems, entry + "[0].pity: only works when the items roll each");
        assertProblem(problems, entry + "[1].pity: 1 would drop it every time");
    }

    @Test
    void readsCountRanges() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            drops:
                              roll: weighted{count=0-2}
                              items: [ coal, iron_ingot, gold_ingot ]
                """), "test");
        assertEquals(new me.catalysmrl.catamines.model.RollMode(me.catalysmrl.catamines.model.RollMode.Kind.WEIGHTED,
                0, 2), firstEntry(mine).drops().roll());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));

        assertProblem(problems(mine("""
                variants-roll: weighted{count=0-1}
                variants:
                  v:
                    steps: [ { fill: cube, pattern: stone } ]
                """)), "variants-roll: a reset needs a variant");
    }
}
