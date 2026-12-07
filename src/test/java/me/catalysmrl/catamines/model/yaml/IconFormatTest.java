package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

/** {@code icon:} of mines and variants. */
class IconFormatTest {

    @Test
    void readsAndWritesIcons() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                icon: "@gem"
                variants:
                  plain:
                    steps: [ { fill: cube, pattern: stone } ]
                  rich:
                    icon: diamond_ore
                    steps: [ { fill: cube, pattern: diamond_ore } ]
                """), "test");
        assertEquals("@gem", mine.icon());
        assertNull(mine.variants().get("plain").icon());
        assertEquals("diamond_ore", mine.variants().get("rich").icon());

        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
        assertEquals("@gem", MineDefaults.NONE.applyTo(mine).icon(), "kept by the defaults");

        MineDefinition without = mine.withIcon(null);
        assertFalse(MineWriter.write(without).contains("icon: \"@gem\""));
    }

    @Test
    void reportsEmptyIcons() {
        List<String> problems = problems(mine("""
                icon: ""
                variants:
                  v:
                    icon: " "
                    steps: [ { fill: cube, pattern: stone } ]
                """));
        assertProblem(problems, "icon: is empty");
        assertProblem(problems, "variants.v.icon: is empty");
    }
}
