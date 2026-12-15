package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FeatureUsageTest {

    private static MineDefinition read(String body) throws Exception {
        return MineReader.read("""
                format-version: 1
                regions:
                  cube: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                """ + body, "test");
    }

    @Test
    void plainMineUsesNothing() throws Exception {
        MineDefinition mine = read("""
                variants:
                  main:
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                """);
        assertEquals(Set.of(), FeatureUsage.of(List.of(mine)));
    }

    @Test
    void findsFeaturesAtEveryLevel() throws Exception {
        MineDefinition blocks = read("""
                variants:
                  main:
                    steps:
                      - fill: cube
                        blocks:
                          - block: stone
                            weight: 1
                            hits: 3
                            drops:
                              - item: diamond
                                on-drop:
                                  - addvar{var=player.diamonds} @trigger
                settings:
                  break-requires: [ "permission{p=mine.use}" ]
                """);
        MineDefinition patterns = read("""
                variants:
                  a: { steps: [ { fill: cube, pattern: "##ores" } ] }
                  b: { steps: [] }
                """);
        assertEquals(Set.of(FeatureUsage.BLOCK_HEALTH, FeatureUsage.DROPS, FeatureUsage.RULES,
                        FeatureUsage.VARIABLES, FeatureUsage.BREAK_REQUIREMENTS),
                FeatureUsage.of(List.of(blocks)));
        assertEquals(Set.of(FeatureUsage.PATTERNS, FeatureUsage.VARIANTS), FeatureUsage.of(List.of(patterns)));
    }

    @Test
    void countRanges() {
        assertEquals("0", FeatureUsage.countRange(0));
        assertEquals("1", FeatureUsage.countRange(1));
        assertEquals("2-5", FeatureUsage.countRange(5));
        assertEquals("6-10", FeatureUsage.countRange(6));
        assertEquals("26-50", FeatureUsage.countRange(50));
        assertEquals("50+", FeatureUsage.countRange(51));
    }
}
