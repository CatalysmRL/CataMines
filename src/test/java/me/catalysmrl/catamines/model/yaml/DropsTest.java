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
                              - { block: stone, chance: 1, drops: %s }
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
}
