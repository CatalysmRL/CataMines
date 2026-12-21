package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class ResetPlannerTest {

    private static MineDefinition diamondMine() throws Exception {
        try (InputStream in = ResetPlannerTest.class.getResourceAsStream("/mines/Diamond_Mine.yml")) {
            return MineReader.read(new String(in.readAllBytes(), StandardCharsets.UTF_8), "Diamond_Mine");
        }
    }

    private static MineDefinition mine(String body) throws Exception {
        return MineReader.read("""
                format-version: 1
                regions:
                  a: { type: cuboid, world: w, min: [0, 0, 0], max: [9, 9, 9] }
                  b: { type: cuboid, world: w, min: [4, 4, 4], max: [5, 5, 5] }
                """ + body, "test");
    }

    @Test
    void diamondMineRollsNormalOrJackpot() throws Exception {
        MineDefinition mine = diamondMine();
        SplittableRandom random = new SplittableRandom(5);
        int jackpots = 0;
        for (int i = 0; i < 20_000; i++) {
            ResetPlan plan = ResetPlanner.plan(mine, random);
            if (plan.variants().equals(List.of("jackpot"))) {
                jackpots++;
                assertEquals(List.of(new ResetPlan.StepRef("jackpot", 0), new ResetPlan.StepRef("jackpot", 1)),
                        plan.steps());
            } else {
                assertEquals(List.of(new ResetPlan.StepRef("normal", 0)), plan.steps());
            }
        }
        assertEquals(0.1, jackpots / 20_000.0, 0.01);
    }

    @Test
    void placedByFindsTheLastStepContainingTheBlock() throws Exception {
        MineDefinition mine = diamondMine();
        ResetPlan jackpot = new ResetPlan(List.of(new ResetPlan.StepRef("jackpot", 0),
                new ResetPlan.StepRef("jackpot", 1)));

        // A block in the center is in both regions: the center step ran last, so it placed the block
        assertEquals(new ResetPlan.StepRef("jackpot", 1),
                jackpot.placedBy(mine, region -> Set.of("cube", "center").contains(region)).orElseThrow());
        // A block outside the center was placed by the cube step
        assertEquals(new ResetPlan.StepRef("jackpot", 0),
                jackpot.placedBy(mine, "cube"::equals).orElseThrow());
        // Outside the mine
        assertTrue(jackpot.placedBy(mine, region -> false).isEmpty());
    }

    @Test
    void sourceOfFindsLeftoverBlocksFromOtherSteps() throws Exception {
        MineDefinition mine = diamondMine();
        ResetPlan normal = new ResetPlan(List.of(new ResetPlan.StepRef("normal", 0)));
        ResetPlan jackpot = new ResetPlan(List.of(new ResetPlan.StepRef("jackpot", 0),
                new ResetPlan.StepRef("jackpot", 1)));
        Predicate<String> inCenter = Set.of("cube", "center")::contains;
        // Which step places which block type: glass in the cube steps, diamond blocks in the jackpot center
        Function<String, Predicate<ResetPlan.StepRef>> places = type ->
                ref -> ref.equals(new ResetPlan.StepRef("jackpot", 1)) ? type.equals("diamond_block")
                        : type.equals("glass");

        // A diamond block left over in the center after a normal reset keeps the jackpot's rules
        assertEquals(new ResetPlan.StepRef("jackpot", 1),
                normal.sourceOf(mine, inCenter, places.apply("diamond_block")).orElseThrow());
        // Glass in the center after a normal reset came from the normal reset
        assertEquals(new ResetPlan.StepRef("normal", 0),
                normal.sourceOf(mine, inCenter, places.apply("glass")).orElseThrow());
        // Glass left in the center under a "refill: air" center step came from the earlier cube step
        assertEquals(new ResetPlan.StepRef("jackpot", 0),
                jackpot.sourceOf(mine, inCenter, places.apply("glass")).orElseThrow());
        // Nothing could have placed it: falls back to the step that placed the spot
        assertEquals(new ResetPlan.StepRef("jackpot", 1),
                jackpot.sourceOf(mine, inCenter, places.apply("stone")).orElseThrow());
        // Outside the mine
        assertTrue(normal.sourceOf(mine, region -> false, ref -> true).isEmpty());
    }

    @Test
    void staleStepRefsAreIgnored() throws Exception {
        MineDefinition mine = diamondMine();
        ResetPlan stale = new ResetPlan(List.of(new ResetPlan.StepRef("jackpot", 0),
                new ResetPlan.StepRef("removed", 0), new ResetPlan.StepRef("jackpot", 9)));
        assertEquals(new ResetPlan.StepRef("jackpot", 0), stale.placedBy(mine, r -> true).orElseThrow());
    }

    @Test
    void cyclesAreStoredPerGroup() throws Exception {
        MineDefinition mine = mine("""
                variants-roll: cycle
                variants:
                  first:
                    steps-roll: cycle
                    steps:
                      - { fill: a, pattern: stone }
                      - { fill: b, pattern: dirt }
                  second:
                    steps:
                      - { fill: a, pattern: sand }
                """);
        Map<String, Integer> cycles = new HashMap<>();
        SplittableRandom random = new SplittableRandom();

        assertEquals(List.of(new ResetPlan.StepRef("first", 0)), ResetPlanner.plan(mine, cycles, random).steps());
        assertEquals(List.of(new ResetPlan.StepRef("second", 0)), ResetPlanner.plan(mine, cycles, random).steps());
        assertEquals(List.of(new ResetPlan.StepRef("first", 1)), ResetPlanner.plan(mine, cycles, random).steps());
        assertEquals(Map.of(ResetPlanner.VARIANTS_CYCLE, 1, "variant:first", 0), cycles);
    }

    @Test
    void eachStepsUseTheirChance() throws Exception {
        MineDefinition mine = mine("""
                variants:
                  v:
                    steps-roll: each
                    steps:
                      - { fill: a, pattern: stone }
                      - { fill: b, pattern: dragon_egg, chance: 25 }
                """);
        SplittableRandom random = new SplittableRandom(11);
        int withEgg = 0;
        for (int i = 0; i < 20_000; i++) {
            List<ResetPlan.StepRef> steps = ResetPlanner.plan(mine, random).steps();
            assertEquals(new ResetPlan.StepRef("v", 0), steps.getFirst());
            if (steps.size() == 2)
                withEgg++;
        }
        assertEquals(0.25, withEgg / 20_000.0, 0.015);
    }

    @Test
    void allStepsAlsoUseTheirChance() throws Exception {
        // The default steps-roll: every step in order, a step with a chance only sometimes (a rare core)
        MineDefinition mine = mine("""
                variants:
                  v:
                    steps:
                      - { fill: a, pattern: glass }
                      - { fill: b, pattern: diamond_block, chance: 10 }
                  empty:
                    weight: 0.0001
                    steps: []
                """);
        SplittableRandom random = new SplittableRandom(5);
        int withCore = 0;
        for (int i = 0; i < 20_000; i++) {
            List<ResetPlan.StepRef> steps = ResetPlanner.plan(mine, random).steps();
            if (steps.isEmpty())
                continue; // the empty variant: places nothing
            assertEquals(new ResetPlan.StepRef("v", 0), steps.getFirst());
            if (steps.size() == 2)
                withCore++;
        }
        assertEquals(0.10, withCore / 20_000.0, 0.015);
    }
}
