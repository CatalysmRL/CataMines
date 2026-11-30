package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.MineDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MineWriterTest {

    @Test
    void roundTripKeepsEverything() throws Exception {
        MineDefinition original = MineReaderTest.readExample();
        String written = MineWriter.write(original);
        MineDefinition reread = MineReader.read(written, "Diamond_Mine");
        assertEquals(original, reread, written);
    }

    @Test
    void roundTripIsStable() throws Exception {
        String once = MineWriter.write(MineReaderTest.readExample());
        String twice = MineWriter.write(MineReader.read(once, "Diamond_Mine"));
        assertEquals(once, twice);
    }

    @Test
    void writesReadableYaml() throws Exception {
        String written = MineWriter.write(MineReaderTest.readExample());

        assertTrue(written.startsWith("format-version: 1\nname: Diamond_Mine\n"), written);
        // Defaults are left out
        assertFalse(written.contains("steps-roll"), written);
        assertFalse(written.contains("variants-roll"), written);
        // Whole numbers without ".0", durations and percentages in their short form
        assertTrue(written.contains("weight: 90\n"), written);
        assertTrue(written.contains("timer: 10m"), written);
        assertTrue(written.contains("remaining-below: 25%"), written);
        // Shorthand rules stay one line; full rules keep their structure
        assertTrue(written.contains("- message{m=\"&bYou found a rare diamond block!\"} @trigger"), written);
        assertTrue(written.contains("final: true"), written);
    }

    @Test
    void writesNormalizedPatternAsBlocks() throws Exception {
        MineDefinition mine = MineReader.read(MineReaderTest.mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, pattern: "65%stone,35%diamond_ore" }
                """), "test");
        String written = MineWriter.write(mine);
        assertTrue(written.contains("blocks:"), written);
        assertFalse(written.contains("pattern:"), written);
    }
}
