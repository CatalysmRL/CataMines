package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Regenerate;
import me.catalysmrl.catamines.model.Step;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class RegenerateTest {

    @Test
    void parsesTheValues() {
        assertEquals(Regenerate.NONE, Regenerate.parse("none"));
        assertEquals(Regenerate.NONE, Regenerate.parse("false"));
        assertEquals(Regenerate.INSTANT, Regenerate.parse("instant"));
        assertEquals(Regenerate.INSTANT, Regenerate.parse("0s"));
        assertEquals(new Regenerate(Duration.ofSeconds(90)), Regenerate.parse("1m30s"));
        assertNull(Regenerate.parse("soon"));
        assertEquals("none", Regenerate.NONE.text());
        assertEquals("instant", Regenerate.INSTANT.text());
        assertEquals("1m30s", new Regenerate(Duration.ofSeconds(90)).text());
        assertEquals(100, new Regenerate(Duration.ofSeconds(5)).ticks());
        assertFalse(Regenerate.NONE.on());
        assertTrue(Regenerate.INSTANT.on());
    }

    @Test
    void mineAndStepsCanSetIt() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                settings:
                  regenerate: 5s
                  regenerate-block: same
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ], regenerate: instant }
                      - { fill: cube, blocks: [ { block: dirt, weight: 1 } ], regenerate: none, regenerate-block: roll }
                      - { fill: cube, blocks: [ { block: sand, weight: 1 } ] }
                """), "test");

        assertEquals(new Regenerate(Duration.ofSeconds(5)), mine.settings().regenerate());
        assertEquals(Regenerate.Block.SAME, mine.settings().regenerateBlock());
        Step first = mine.variants().get("v").steps().get(0);
        Step second = mine.variants().get("v").steps().get(1);
        Step third = mine.variants().get("v").steps().get(2);
        assertEquals(Regenerate.INSTANT, first.regenerate());
        assertNull(first.regenerateBlock());
        assertEquals(Regenerate.NONE, second.regenerate());
        assertEquals(Regenerate.Block.ROLL, second.regenerateBlock());
        assertNull(third.regenerate());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void placeholders() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                settings:
                  regenerate: 5s
                  regenerate-placeholder: bedrock
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ], regenerate-placeholder: none }
                      - { fill: cube, blocks: [ { block: dirt, weight: 1 } ] }
                """), "test");
        assertEquals("bedrock", mine.settings().regeneratePlaceholder());
        assertEquals("none", mine.variants().get("v").steps().get(0).regeneratePlaceholder());
        assertNull(mine.variants().get("v").steps().get(1).regeneratePlaceholder());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
        assertEquals("bedrock", Regenerate.placeholder("bedrock"));
        assertNull(Regenerate.placeholder("none"));
        assertNull(Regenerate.placeholder(null));
        assertEquals(Regenerate.NO_PLACEHOLDER, MineDefaults.NONE.applyTo(MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                """), "test")).settings().regeneratePlaceholder());
        assertProblem(problems(mine("""
                settings:
                  regenerate-placeholder: ""
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                """)), "settings.regenerate-placeholder: is empty");
    }

    @Test
    void offUnlessSet() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                """), "test");
        assertNull(mine.settings().regenerate());
        assertFalse(MineWriter.write(mine).contains("regenerate"));
        MineSettings effective = MineDefaults.NONE.applyTo(mine).settings();
        assertEquals(Regenerate.NONE, effective.regenerate());
        assertEquals(Regenerate.Block.ROLL, effective.regenerateBlock());
    }

    @Test
    void wrongValuesAreProblems() {
        assertProblem(problems(mine("""
                settings:
                  regenerate: soon
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                """)), "settings.regenerate: must be none, instant or a time");
        assertProblem(problems(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ], regenerate-block: other }
                """)), "variants.v.steps[0].regenerate-block");
    }
}
