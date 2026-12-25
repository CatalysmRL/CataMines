package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Step;
import org.junit.jupiter.api.Test;

import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class BlockGlowTest {

    @Test
    void readsAndWritesGlow() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - { block: stone, weight: 90 }
                          - { block: diamond_ore, weight: 8, glow: aqua, glow-range: 32, glow-in-mine: false }
                          - { block: emerald_ore, weight: 1, glow: "#55ff55" }
                          - { block: gold_ore, weight: 1, glow: true }
                """), "test");
        List<BlockEntry> entries = ((Step.Blocks) mine.variants().get("v").steps().getFirst().content()).entries();
        assertNull(entries.get(0).glow());
        assertEquals(new BlockEntry.Glow("aqua", 32.0, false), entries.get(1).glow());
        assertEquals(new BlockEntry.Glow("#55ff55", null, null), entries.get(2).glow());
        assertEquals("true", entries.get(3).glow().color());
        String written = MineWriter.write(mine);
        assertTrue(written.contains("glow: true"), written);
        assertEquals(mine.variants(), MineReader.read(written, "test").variants());

        assertProblem(problems("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - { block: diamond_ore, weight: 1, glow: sparkly }
                """), "variants.v.steps[0].blocks[0].glow: 'sparkly' must be true, false, a color like gold or aqua, "
                + "or #rrggbb");
        assertProblem(problems("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - { block: diamond_ore, weight: 1, glow-range: 10 }
                """), "variants.v.steps[0].blocks[0].glow-range: only works with glow");

        MineDefinition withSettings = MineReader.read(mine("""
                settings:
                  glow-range: 16
                  glow-in-mine: true
                  glow-limit: 2000
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                """), "test");
        assertEquals(16.0, withSettings.settings().glowRange());
        assertEquals(true, withSettings.settings().glowInMine());
        assertEquals(2000, withSettings.settings().glowLimit());
        assertEquals(withSettings.settings(), MineReader.read(MineWriter.write(withSettings), "test").settings());
        assertProblem(problems("""
                settings:
                  glow-range: 1000
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                """), "settings.glow-range: must be 1 to 256 (blocks)");
        for (String limit : new String[] { "0", "5001" }) {
            assertProblem(problems("""
                    settings:
                      glow-limit: %s
                    variants:
                      v:
                        steps:
                          - fill: cube
                            blocks: [ { block: stone, weight: 1 } ]
                    """.formatted(limit)), "settings.glow-limit: must be 1 to 5000");
        }
        assertEquals(500, MineSettings.NONE.orElse(MineSettings.BUILT_IN).glowLimit());
    }
}
