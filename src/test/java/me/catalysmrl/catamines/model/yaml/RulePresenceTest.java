package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Triggers;
import org.junit.jupiter.api.Test;

import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class RulePresenceTest {

    @Test
    void readsAndWritesDistancesAndRegions() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                on-enter:
                  - distance: 10
                    do: [ "actionbar{m=cold}" ]
                  - "actionbar{m=inside}"
                  - region: [ cube, core ]
                    distance: 3
                    do: [ "actionbar{m=heart}" ]
                on-leave:
                  - distance: 10
                    do: [ "actionbar{m=warm}" ]
                """), "test");
        Triggers.Rule near = mine.triggers().get("enter").getFirst();
        assertEquals(10, near.distance());
        assertNull(mine.triggers().get("enter").get(1).distance());
        assertEquals(List.of(), near.regions());
        assertEquals(List.of("cube", "core"), mine.triggers().get("enter").get(2).regions());
        assertEquals(3, mine.triggers().get("enter").get(2).distance());
        assertEquals(10, mine.triggers().get("leave").getFirst().distance());
        assertEquals(mine.triggers(), MineReader.read(MineWriter.write(mine), "test").triggers());

        List<String> problems = problems("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                on-break:
                  - distance: 5
                    do: [ "canceldrops" ]
                on-enter:
                  - distance: 500
                    do: [ "actionbar{m=far}" ]
                on-timer:
                  - every: 5s
                    region: cube
                    do: [ "actionbar{m=tick}" ]
                """);
        assertProblem(problems, "on-break[0].distance: only works in on-enter, on-leave, on-kill and on-death");
        assertProblem(problems, "on-enter[0].distance: must be 1 to 100 (blocks around the mine or its regions)");
        assertProblem(problems, "on-timer[0].region: only works in on-enter, on-leave, on-kill and on-death");
    }

    @Test
    void killsAndDeathsHaveAreasToo() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    on-death: [ "message{m=ouch}" ]
                    steps:
                      - fill: cube
                        blocks: [ { block: stone, weight: 1 } ]
                on-kill:
                  - distance: 5
                    region: cube
                    if: [ "mob{id=boss}" ]
                    do: [ "money{amount=5} @killer" ]
                """), "test");
        Triggers.Rule kill = mine.triggers().get("kill").getFirst();
        assertEquals(5, kill.distance());
        assertEquals(List.of("cube"), kill.regions());
        assertEquals(1, mine.variants().get("v").triggers().get("death").size());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }
}
