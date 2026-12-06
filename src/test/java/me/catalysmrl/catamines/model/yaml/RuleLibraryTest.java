package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.LibraryRule;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static org.junit.jupiter.api.Assertions.*;

class RuleLibraryTest {

    @Test
    void readsRulesWithParameters() throws Exception {
        Map<String, LibraryRule> rules = MineReader.readLibrary("""
                jackpot:
                  params: { amount: 100, sound: entity.player.levelup, finder: ~ }
                  if: [ "<param.amount> > 0" ]
                  cooldown: 10s
                  do:
                    - money{amount=<param.amount>} @trigger
                    - sound{s=<param.sound>} @trigger
                    - message{m="<param.finder> hit the jackpot!"} @playersNearMine
                announce:
                  params: [ text ]
                  do:
                    - message{m="<param.text>"} @playersNearMine
                cheer:
                  - sound{s=entity.villager.yes} @trigger
                """);
        assertEquals(List.of("jackpot", "announce", "cheer"), List.copyOf(rules.keySet()));

        LibraryRule jackpot = rules.get("jackpot");
        Map<String, String> params = new LinkedHashMap<>();
        params.put("amount", "100");
        params.put("sound", "entity.player.levelup");
        params.put("finder", null);
        assertEquals(params, jackpot.params());
        assertEquals(Duration.ofSeconds(10), jackpot.rule().cooldown());
        assertEquals(List.of("<param.amount> > 0"), jackpot.rule().conditions());
        assertEquals(3, jackpot.rule().actions().size());

        assertNull(rules.get("announce").params().get("text"));
        assertTrue(rules.get("announce").params().containsKey("text"));
        assertEquals(List.of("sound{s=entity.villager.yes} @trigger"), rules.get("cheer").rule().actions());
        assertTrue(MineReader.readLibrary("# nothing yet\n").isEmpty());
    }

    @Test
    void reportsProblems() {
        MineFormatException e = assertThrows(MineFormatException.class, () -> MineReader.readLibrary("""
                Bad Name:
                  do: [ canceldrops ]
                typo:
                  params: [ amount ]
                  do:
                    - money{amount=<param.amont>} @trigger
                masked:
                  match: stone
                  do: [ canceldrops ]
                reserved:
                  params: [ r ]
                  do: [ canceldrops ]
                warned:
                  at: [ 10s ]
                  do: [ canceldrops ]
                """));
        List<String> problems = e.getProblems();
        assertProblem(problems, "Bad Name: rule names may only use a-z, 0-9, _ and -");
        assertProblem(problems, "typo: uses <param.amont> but has no parameter 'amont' (amount)");
        assertProblem(problems, "masked.match: only works in mine files");
        assertProblem(problems, "reserved.params.r: is taken by rule{...} itself");
        assertProblem(problems, "warned.at: only works in on-warning");
    }
}
