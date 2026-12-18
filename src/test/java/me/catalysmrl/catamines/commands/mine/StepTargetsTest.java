package me.catalysmrl.catamines.commands.mine;

import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@code mine:variant:region#n} picks one of several steps that fill the same region. */
class StepTargetsTest {

    private static MineDefinition mine() throws Exception {
        return MineReader.read("""
                format-version: 1
                regions:
                  cube: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                  core: { type: cuboid, world: world, min: [4, 4, 4], max: [5, 5, 5] }
                variants:
                  main:
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                      - fill: core
                        blocks: [ { block: gold_block, weight: 1 } ]
                      - fill: cube
                        chance: 5
                        blocks: [ { block: diamond_ore, weight: 1 } ]
                """, "test");
    }

    private static List<Integer> indices(String third) throws Exception {
        return StepTargets.resolve(mine(), new CommandTarget("test:main:" + third, "test", "main", third)).stream()
                .map(StepTargets.Located::index).toList();
    }

    @Test
    void aRegionMeansEveryStepFillingIt() throws Exception {
        assertEquals(List.of(0, 2), indices("cube"));
    }

    @Test
    void aNumberPicksOneOfThem() throws Exception {
        assertEquals(List.of(0), indices("cube#1"));
        assertEquals(List.of(2), indices("cube#2"));
        assertEquals(List.of(), indices("cube#3"));
        assertEquals(List.of(1), indices("core#1"));
    }

    @Test
    void addressesNameTheStep() throws Exception {
        MineDefinition mine = mine();
        List<String> addresses = StepTargets.resolve(mine, new CommandTarget("test:main", "test", "main", "*"))
                .stream().map(step -> StepTargets.address("test", mine, step)).toList();
        assertEquals(List.of("test:main:cube#1", "test:main:core", "test:main:cube#2"), addresses);
    }

    @Test
    void readsTheNumber() {
        assertEquals("cube", CommandTarget.stepRegion("cube#2"));
        assertEquals(2, CommandTarget.stepNumber("cube#2"));
        assertEquals(0, CommandTarget.stepNumber("cube"));
        assertEquals(-1, CommandTarget.stepNumber("cube#0"));
        assertEquals(-1, CommandTarget.stepNumber("cube#x"));
    }
}
