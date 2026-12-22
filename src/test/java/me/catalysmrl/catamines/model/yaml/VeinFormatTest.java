package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.VeinSize;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeinFormatTest {

    private static String mine(String coal, String extra) {
        return """
                format-version: 1
                regions:
                  cube: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - { block: stone, weight: 9 }
                          - { block: coal_ore, weight: 1, vein: %s }
                          - { block: iron_ore, weight: 1, vein: 8 }
                """.formatted(coal) + extra;
    }

    @Test
    void readsAndWritesIt() throws Exception {
        MineDefinition mine = MineReader.read(mine("6-14", ""), "test");
        List<BlockEntry> blocks = ((Step.Blocks) mine.variants().get("v").steps().getFirst().content()).entries();
        assertNull(blocks.get(0).vein());
        assertEquals(new VeinSize(6, 14), blocks.get(1).vein());
        assertEquals(new VeinSize(8, 8), blocks.get(2).vein());
        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
    }

    @Test
    void reportsProblems() {
        assertProblem(mine("many", ""), "variants.v.steps[0].blocks[1].vein: must be a number");
        assertProblem(mine("9-3", ""), "goes down");
        assertProblem(mine("0", ""), "must be between 1 and 10000");
        assertProblem(mine("5", "block-settings: [ { block: stone, vein: 3 } ]\n"), "block-settings[0].vein");
    }

    private static void assertProblem(String yaml, String expected) {
        MineFormatException e = assertThrows(MineFormatException.class, () -> MineReader.read(yaml, "test"));
        assertTrue(e.getProblems().stream().anyMatch(p -> p.contains(expected)), e.getProblems().toString());
    }
}
