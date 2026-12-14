package me.catalysmrl.catamines.model;

import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.model.yaml.MineWriter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlocksLeftTest {

    @Test
    void parsesPercentsAndBlocks() {
        assertEquals(BlocksLeft.percent(25), BlocksLeft.parse("25%"));
        assertEquals(BlocksLeft.percent(2.5), BlocksLeft.parse(" 2.5 % "));
        assertEquals(BlocksLeft.blocks(100), BlocksLeft.parse("100"));
        assertEquals(BlocksLeft.blocks(100), BlocksLeft.parse(100)); // a YAML number
        assertEquals(BlocksLeft.blocks(0), BlocksLeft.parse("0"));
        assertNull(BlocksLeft.parse("100%"));
        assertNull(BlocksLeft.parse("-1"));
        assertNull(BlocksLeft.parse("2.5")); // blocks are whole
        assertNull(BlocksLeft.parse("lots"));
        assertEquals("25%", BlocksLeft.percent(25).toString());
        assertEquals("100", BlocksLeft.blocks(100).toString());
    }

    @Test
    void parsesListsInOrder() {
        assertEquals(List.of(BlocksLeft.percent(50), BlocksLeft.percent(0), BlocksLeft.blocks(100),
                BlocksLeft.blocks(0)), BlocksLeft.parseList("0, 100 50% 0% 100"));
        assertNull(BlocksLeft.parseList("50%, nope"));
        assertNull(BlocksLeft.parseList(" "));
    }

    @Test
    void reachedAtOrBelow() {
        BlocksLeft empty = BlocksLeft.blocks(0);
        assertFalse(empty.reached(1, 0.1));
        assertTrue(empty.reached(0, 0));
        assertTrue(empty.crossed(1, 0.1, 0, 0));
        assertFalse(empty.crossed(0, 0, 0, 0));

        BlocksLeft quarter = BlocksLeft.percent(25);
        assertTrue(quarter.reached(25, 25)); // at, not only below
        assertTrue(quarter.crossed(26, 26, 25, 25));
        assertFalse(quarter.crossed(25, 25, 24, 24));
    }

    @Test
    void readsAndWritesResetRemaining() throws Exception {
        String base = """
                format-version: 1
                name: m
                regions:
                  cube: { type: cuboid, world: w, min: [0, 0, 0], max: [1, 1, 1] }
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                reset:
                """;
        MineDefinition blocks = MineReader.read(base + "  remaining: 0\n", "m");
        assertEquals(BlocksLeft.blocks(0), blocks.reset().remaining());
        assertTrue(MineWriter.write(blocks).contains("remaining: 0\n"));

        // Early v3 builds wrote remaining-below; it's read and saved as remaining
        MineDefinition old = MineReader.read(base + "  remaining-below: 20%\n", "m");
        assertEquals(BlocksLeft.percent(20), old.reset().remaining());
        String written = MineWriter.write(old);
        assertTrue(written.contains("remaining: 20%"), written);
        assertFalse(written.contains("remaining-below"), written);
    }

    @Test
    void readsTheOldBlockChanceAsWeight() throws Exception {
        String yaml = """
                format-version: 1
                name: m
                regions:
                  cube: { type: cuboid, world: w, min: [0, 0, 0], max: [1, 1, 1] }
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, chance: 3 } ] }
                """;
        MineDefinition mine = MineReader.read(yaml, "m");
        assertEquals(3, ((Step.Blocks) mine.variants().get("v").steps().getFirst().content()).entries().getFirst()
                .weight());
        String written = MineWriter.write(mine);
        assertTrue(written.contains("weight: 3"), written);
        assertFalse(written.contains("chance"), written);
    }
}
