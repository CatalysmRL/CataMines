package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class BlockSettingsFormatTest {

    private static final String VARIANTS = """
            variants:
              v:
                steps:
                  - fill: cube
                    pattern: "50%stone,50%amethyst_block"
            """;

    @Test
    void readsAndWritesBlockSettings() throws Exception {
        MineDefinition mine = MineReader.read(mine(VARIANTS + """
                block-settings:
                  - block: amethyst_block
                    hits: 5
                    glow: light_purple
                    xp: 10
                    drops:
                      - item: amethyst_shard
                        amount: 2-4
                    on-break:
                      - "message{m=Shiny!} @trigger"
                  - block: sculk
                """), "test");
        List<BlockEntry> settings = mine.blockSettings();
        assertEquals(2, settings.size());
        assertEquals("amethyst_block", settings.get(0).block());
        assertEquals(5, settings.get(0).hits());
        assertEquals(new BlockEntry.Glow("light_purple", null, null), settings.get(0).glow());
        assertEquals(1, settings.get(0).drops().items().size());
        assertEquals(1, settings.get(0).triggers().get("break").size());
        assertEquals(0, mine.blockSettingIndex("AMETHYST_BLOCK"));
        assertEquals(-1, mine.blockSettingIndex("stone"));

        String written = MineWriter.write(mine);
        assertTrue(written.contains("block-settings:"), written);
        assertFalse(written.substring(written.indexOf("block-settings:")).contains("weight"), written);
        assertEquals(mine, MineReader.read(written, "test"));
    }

    @Test
    void reportsMistakes() {
        assertProblem(problems(mine(VARIANTS + """
                block-settings:
                  - { block: sculk, weight: 5 }
                """)), "block-settings[0].weight");
        assertProblem(problems(mine(VARIANTS + """
                block-settings:
                  - { block: sculk, hits: 2 }
                  - { block: SCULK, xp: 3 }
                """)), "block-settings[1].block: 'SCULK' is already in block-settings");
        assertProblem(problems(mine(VARIANTS + """
                block-settings:
                  - { block: sculk, hits: 0 }
                """)), "block-settings[0].hits");
    }

    @Test
    void editsKeepBlockSettings() throws Exception {
        MineDefinition mine = MineReader.read(mine(VARIANTS + """
                block-settings:
                  - { block: sculk, hits: 3 }
                """), "test");
        assertEquals(mine.blockSettings(), mine.withDisplayName("x").withRegionRenamed("cube", "box")
                .withVariantRenamed("v", "w").withDrops(mine.drops()).blockSettings());
        assertTrue(mine.withBlockSettings(List.of()).blockSettings().isEmpty());
    }
}
