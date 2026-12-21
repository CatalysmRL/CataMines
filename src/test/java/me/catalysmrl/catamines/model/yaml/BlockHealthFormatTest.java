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

/** {@code hardness}, {@code hits}, {@code on-hit} and {@code hit-display}, {@code hit-range} in mine files. */
class BlockHealthFormatTest {

    @Test
    void readsAndWritesThem() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                          - block: diamond_ore
                            weight: 1
                            hardness: 2.5
                            hits: 5
                            on-hit: [ "message{m=<hit.left> left}" ]
                settings:
                  hit-display: bossbar
                  hit-text: "<hp> of <max-hp>"
                  hit-range: 12
                """), "test");
        List<BlockEntry> blocks = ((Step.Blocks) mine.variants().get("v").steps().getFirst().content()).entries();
        assertEquals(BlockEntry.DEFAULT_HARDNESS, blocks.get(0).hardness());
        assertEquals(BlockEntry.DEFAULT_HITS, blocks.get(0).hits());
        assertEquals(2.5, blocks.get(1).hardness());
        assertEquals(5, blocks.get(1).hits());
        assertEquals(1, blocks.get(1).triggers().get("hit").size());
        assertEquals(MineSettings.HitDisplay.BOSSBAR, mine.settings().hitDisplay());
        assertEquals("<hp> of <max-hp>", mine.settings().hitText());
        assertEquals(12.0, mine.settings().hitRange());

        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
        assertEquals(1, written.split("hardness", -1).length - 1, "the default isn't written");
    }

    @Test
    void reportsProblems() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - { block: stone, weight: 1, hardness: 0 }
                          - { block: dirt, weight: 1, hits: 0 }
                          - { block: gravel, weight: 1, hits: 2.5 }
                          - block: sand
                            weight: 1
                            on-hit: [ "message{m=hi}" ]
                settings:
                  hit-display: hologram
                  hit-range: 100
                """));
        assertProblem(problems, "variants.v.steps[0].blocks[0].hardness: must be between 0.01 and 1000");
        assertProblem(problems, "variants.v.steps[0].blocks[1].hits: must be between 1 and 10000");
        assertProblem(problems, "variants.v.steps[0].blocks[2].hits: must be a whole number");
        assertProblem(problems, "variants.v.steps[0].blocks[3].on-hit: only runs for blocks with hits: 2 or more");
        assertProblem(problems, "settings.hit-display: 'hologram' isn't one of text, bossbar, actionbar, none");
        assertProblem(problems, "settings.hit-range: must be 1 to 64 (blocks)");
    }

    @Test
    void onHitWorksOnEveryLevel() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    on-hit: [ "message{m=variant}" ]
                    steps:
                      - fill: cube
                        on-hit: [ "message{m=step}" ]
                        blocks: [ { block: stone, weight: 1, hits: 3 } ]
                on-hit: [ "message{m=mine}" ]
                """), "test");
        assertEquals(1, mine.triggers().get("hit").size());
        assertEquals(1, mine.variants().get("v").triggers().get("hit").size());
    }
}
