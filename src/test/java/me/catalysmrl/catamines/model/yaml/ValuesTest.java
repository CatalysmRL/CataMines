package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.RollMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Small value parsers: roll modes, durations, percent patterns. */
class ValuesTest {

    @Test
    void parsesRollModes() {
        assertEquals(Optional.of(RollMode.WEIGHTED), RollMode.parse("weighted"));
        assertEquals(Optional.of(RollMode.ALL), RollMode.parse(" ALL "));
        assertEquals(Optional.of(new RollMode(RollMode.Kind.WEIGHTED, 3)), RollMode.parse("weighted{count=3}"));
        assertEquals("weighted{count=3}", new RollMode(RollMode.Kind.WEIGHTED, 3).toString());
        assertEquals("cycle", RollMode.CYCLE.toString());
        RollMode range = new RollMode(RollMode.Kind.WEIGHTED, 2, 4);
        assertEquals(Optional.of(range), RollMode.parse("weighted{count=2-4}"));
        assertEquals(Optional.of(range), RollMode.parse("weighted{count=2 - 4}"));
        assertEquals("weighted{count=2-4}", range.toString());
        assertEquals(Optional.of(new RollMode(RollMode.Kind.WEIGHTED, 0, 2)), RollMode.parse("weighted{count=0-2}"));
        assertEquals(Optional.of(new RollMode(RollMode.Kind.WEIGHTED, 3)), RollMode.parse("weighted{count=3-3}"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "random", "weighted{count=0}", "each{count=2}", "weighted{count=}", "", "weighted{count=4-2}",
            "weighted{count=0-0}", "each{count=1-2}", "weighted{count=1-5000}" })
    void rejectsInvalidRollModes(String input) {
        assertTrue(RollMode.parse(input).isEmpty(), input);
    }

    @Test
    void parsesAndFormatsDurations() {
        assertEquals(Optional.of(Duration.ofSeconds(90)), Durations.parse("90s"));
        assertEquals(Optional.of(Duration.ofMinutes(90)), Durations.parse("1h30m"));
        assertEquals(Optional.of(Duration.ofDays(2)), Durations.parse("2D"));
        assertTrue(Durations.parse("10").isEmpty());
        assertTrue(Durations.parse("1h 30m").isEmpty());
        assertTrue(Durations.parse("m").isEmpty());

        assertEquals("1h30m", Durations.format(Duration.ofSeconds(5400)));
        assertEquals("1d1s", Durations.format(Duration.ofSeconds(86401)));
        assertEquals("10m", Durations.format(Duration.ofMinutes(10)));
    }

    @Test
    void convertsSimplePercentPatterns() {
        assertEquals(Optional.of(List.of(
                new BlockEntry("stone", 65, me.catalysmrl.catamines.model.Triggers.NONE),
                new BlockEntry("minecraft:oak_stairs[facing=north,half=top]", 35,
                        me.catalysmrl.catamines.model.Triggers.NONE))),
                PercentPattern.toBlocks("65%stone, 35%minecraft:oak_stairs[facing=north,half=top]"));

        // NBT with commas stays in one entry
        assertEquals(1, PercentPattern.toBlocks("100%chest{Items:[{Slot:0b,id:\"diamond\",count:1}]}")
                .orElseThrow().size());
    }

    @ParameterizedTest
    @ValueSource(strings = { "stone", "##ores", "50%##ores,50%stone", "50%stone,dirt", "0%stone", "#clipboard",
            "50%^[facing=north]", "" })
    void leavesOtherPatternsAlone(String pattern) {
        assertTrue(PercentPattern.toBlocks(pattern).isEmpty(), pattern);
    }
}
