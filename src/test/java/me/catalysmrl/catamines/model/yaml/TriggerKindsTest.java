package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Triggers;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

/** {@code on-place}, {@code on-enter}, {@code on-leave}, {@code on-remaining} and {@code on-timer}. */
class TriggerKindsTest {

    @Test
    void readsAndWritesTheNewTriggers() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    on-enter:
                      - message{m="This variant is active"}
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                on-break-denied:
                  - match: diamond_ore
                    cooldown: 3s
                    do: [ "message{m=no}" ]
                on-place:
                  - match: glass
                    do: [ "message{m=placed}" ]
                on-enter: [ "message{m=hi}" ]
                on-leave: [ "message{m=bye}" ]
                on-remaining:
                  - at: [ 10%, 50, 0% ]
                    do: [ "message{m=<mine.remaining-percent>} @playersNearMine" ]
                on-timer:
                  - every: 30s
                    if: [ "<mine.players> > 0" ]
                    do: [ "money{amount=1} @playersInMine" ]
                """), "test");

        Triggers.Rule remaining = mine.triggers().get("remaining").getFirst();
        // Percents first, then numbers of blocks, highest first
        assertEquals(List.of(BlocksLeft.percent(10), BlocksLeft.percent(0), BlocksLeft.blocks(50)), remaining.atLeft());
        assertTrue(remaining.at().isEmpty());
        assertEquals(Duration.ofSeconds(30), mine.triggers().get("timer").getFirst().every());
        assertEquals("glass", mine.triggers().get("place").getFirst().match());
        assertEquals(1, mine.variants().get("v").triggers().get("enter").size());
        assertEquals("diamond_ore", mine.triggers().get("break-denied").getFirst().match());

        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
        assertTrue(written.contains("- 10%\n"), written);
        assertTrue(written.contains("- 50\n"), written); // a number of blocks stays a number
        assertTrue(written.contains("every: 30s"), written);
    }

    @Test
    void reportsProblems() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        pattern: stone
                        on-enter: [ "message{m=hi}" ]
                        on-break-denied: [ "message{m=hi}" ]
                        on-timer:
                          - { every: 10s, do: [ "message{m=hi}" ] }
                on-remaining:
                  - message{m=hi}
                  - { at: [ 100% ], do: [ "message{m=hi}" ] }
                  - { at: [ half ], do: [ "message{m=hi}" ] }
                on-timer:
                  - { do: [ "message{m=hi}" ] }
                  - { every: [ 10s, 20s ], do: [ "message{m=hi}" ] }
                on-enter:
                  - { match: stone, do: [ "message{m=hi}" ] }
                on-break:
                  - { every: 10s, do: [ "message{m=hi}" ] }
                """));
        assertProblem(problems, "variants.v.steps[0].on-enter: doesn't work on a step, only on a mine or variant");
        assertProblem(problems, "variants.v.steps[0].on-break-denied: doesn't work on a step");
        assertProblem(problems, "variants.v.steps[0].on-timer: doesn't work on a step");
        assertProblem(problems, "on-remaining[0]: remaining rules need 'at:'");
        assertProblem(problems, "on-remaining[1].at[0]: '100%' isn't a percent from 0% to 99%");
        assertProblem(problems, "on-remaining[2].at[0]: 'half' isn't a percent");
        assertProblem(problems, "on-timer[0].every: is required");
        assertProblem(problems, "on-timer[1].every: must be one duration");
        assertProblem(problems, "on-enter[0].match: only works in on-break, on-break-denied, on-hit, on-place and on-interact");
        assertProblem(problems, "on-break[0].every: only works in on-timer");
    }

    @Test
    void knowsWhichTriggersWorkWhere() {
        assertEquals(List.of("break", "hit", "interact", "reset"), Triggers.kinds(Triggers.Level.BLOCK).stream()
                .map(Triggers.Kind::name).toList());
        assertEquals(Triggers.KNOWN, Triggers.kinds(Triggers.Level.MINE).stream().map(Triggers.Kind::name).toList());
        assertTrue(Triggers.kinds(Triggers.Level.VARIANT).stream().anyMatch(k -> k.name().equals("warning")));
        assertFalse(Triggers.kinds(Triggers.Level.STEP).stream().anyMatch(k -> k.name().equals("warning")));
    }

    @Test
    void readsAndWritesElse() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
                on-break:
                  - if: [ "permission{p=vip} || <var.player.level> >= 10" ]
                    do:
                      - money{amount=10} @trigger
                    else:
                      - actionbar{m="<gray>VIPs get money here"} @trigger
                """), "test");
        Triggers.Rule rule = mine.triggers().get("break").getFirst();
        assertEquals(List.of("actionbar{m=\"<gray>VIPs get money here\"} @trigger"), rule.elseActions());
        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
        assertTrue(written.contains("else:"), written);
    }
}
