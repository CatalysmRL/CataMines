package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Triggers;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static org.junit.jupiter.api.Assertions.*;

class MineDefaultsTest {

    static final String VARIANT = """
            variants:
              v:
                steps: [ { fill: cube, pattern: stone } ]
            """;

    static final String CONFIG = """
            language: EN
            mine-defaults:
              settings:
                drops-to: inventory
                countdown: bossbar
                countdown-text: "default bar"
              on-reset: [ "message{m=default reset}" ]
              on-warning:
                - at: [10s]
                  do: [ "message{m=default warning}" ]
              drops:
                - table: keys
            """;

    @Test
    void fillsInWhatTheMineDoesntSet() throws Exception {
        MineDefaults defaults = MineReader.readDefaults(CONFIG);
        MineDefinition own = MineReader.read(mine(VARIANT + """
                settings:
                  reset-teleport: none
                on-reset: [ "message{m=own reset}" ]
                """), "test");

        MineDefinition effective = defaults.applyTo(own);
        MineSettings s = effective.settings();
        assertEquals(MineSettings.ResetTeleport.NONE, s.resetTeleport()); // the mine's own
        assertEquals(MineSettings.DropsTo.INVENTORY, s.dropsTo()); // from mine-defaults
        assertEquals(MineSettings.Countdown.BOSSBAR, s.countdown());
        assertEquals("default bar", s.countdownText());
        assertEquals(false, s.warnings()); // built-in: off
        assertEquals(MineSettings.NEAR_DEFAULT, s.messagesTo());
        assertEquals(MineSettings.NEAR_DEFAULT, s.countdownTo());
        assertEquals(List.of(), s.breakRequires()); // built-in
        // Per trigger: the mine's own on-reset replaces the default one, on-warning comes from the defaults
        assertEquals(List.of("message{m=own reset}"), effective.triggers().get("reset").getFirst().actions());
        assertEquals(1, effective.triggers().get("warning").size());
        // Default drops come on top of the mine's own, so they stay apart from it
        assertEquals(List.of(Drops.Item.ofTable("keys")), defaults.drops().items());
        assertTrue(effective.drops().isEmpty());

        // The mine itself is unchanged, so saving it doesn't copy the defaults into its file
        assertEquals(new MineSettings(MineSettings.ResetTeleport.NONE, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null), own.settings());
        assertFalse(MineWriter.write(own).contains("default"));
    }

    @Test
    void minesCanTurnDefaultsOff() throws Exception {
        MineDefaults defaults = MineReader.readDefaults(CONFIG);
        MineDefinition mine = MineReader.read(mine(VARIANT + """
                settings:
                  actionbar: off
                on-warning: []
                """), "test");

        MineDefinition effective = defaults.applyTo(mine);
        assertEquals(MineSettings.Countdown.NONE, effective.settings().countdown()); // old "actionbar: off"
        assertTrue(effective.triggers().get("warning").isEmpty());
        assertEquals(1, effective.triggers().get("reset").size());

        // "off" and "[]" survive saving
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void defaultRulesCanBeTurnedOffAndChangedPerMine() throws Exception {
        MineDefaults defaults = MineReader.readDefaults(CONFIG);
        MineDefinition mine = MineReader.read(mine(VARIANT), "test");
        List<Triggers.Rule> shown = defaults.rules(mine, "reset");
        assertEquals(List.of("message{m=default reset}"), shown.getFirst().actions());

        // Removing the last rule turns the default ones off, also after saving
        MineDefinition off = defaults.withRules(mine, "reset", List.of());
        assertEquals(off, MineReader.read(MineWriter.write(off), "test"));
        assertEquals(List.of(), defaults.rules(off, "reset"));
        assertEquals(List.of(), defaults.applyTo(off).triggers().get("reset"));
        assertEquals(1, defaults.applyTo(off).triggers().get("warning").size());
        assertEquals(mine, defaults.withDefaultRules(off, "reset"));

        // Changed rules are the mine's own; without default ones nothing is left behind
        Triggers.Rule own = Triggers.Rule.shorthand("message{m=own}");
        assertEquals(List.of(own), defaults.rules(defaults.withRules(mine, "reset", List.of(own)), "reset"));
        assertEquals(mine, defaults.withRules(defaults.withRules(mine, "break", List.of(own)), "break", List.of()));
    }

    @Test
    void defaultDropsCanBeTurnedOffPerMine() throws Exception {
        MineDefaults defaults = MineReader.readDefaults(CONFIG);
        MineDefinition mine = MineReader.read(mine(VARIANT), "test");
        assertEquals(defaults.drops(), defaults.dropsFor(mine));

        MineDefinition off = defaults.withDefaultDrops(mine, false);
        assertTrue(defaults.dropsFor(off).isEmpty());
        assertEquals(off, MineReader.read(MineWriter.write(off), "test"));
        assertEquals(mine, defaults.withDefaultDrops(off, true)); // nothing is left behind

        // Off for all mines in config.yml: single mines can turn them on
        MineDefaults optIn = MineReader.readDefaults(CONFIG.replace("settings:", "settings:\n    default-drops: false"));
        assertTrue(optIn.dropsFor(mine).isEmpty());
        MineDefinition on = optIn.withDefaultDrops(mine, true);
        assertEquals(optIn.drops(), optIn.dropsFor(on));
        assertEquals(on, MineReader.read(MineWriter.write(on), "test"));
        assertEquals(mine, optIn.withDefaultDrops(on, false));
    }

    @Test
    void withoutDefaultsTheBuiltInsApply() throws Exception {
        MineDefinition effective = MineDefaults.NONE.applyTo(MineReader.read(mine(VARIANT), "test"));
        assertEquals(MineSettings.BUILT_IN, effective.settings());
        assertTrue(effective.triggers().isEmpty());
        assertEquals(MineDefaults.NONE, MineReader.readDefaults("language: EN\n"));
    }

    @Test
    void reportsProblemsWithPaths() {
        MineFormatException e = assertThrows(MineFormatException.class, () -> MineReader.readDefaults("""
                mine-defaults:
                  settings: { drops-to: chest }
                  on-warning: [ "message{m=no at}" ]
                  regions: {}
                """));
        assertEquals("config.yml", e.getSource());
        assertProblem(e.getProblems(), "mine-defaults.settings.drops-to: 'chest' isn't one of ground, inventory");
        assertProblem(e.getProblems(), "mine-defaults.on-warning[0]");
        assertProblem(e.getProblems(), "mine-defaults.regions: unknown key");
    }

    @Test
    void shippedConfigIsValid() throws Exception {
        try (InputStream in = MineDefaultsTest.class.getResourceAsStream("/config.yml")) {
            assertNotNull(in);
            MineDefaults defaults = MineReader.readDefaults(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            // Nothing broadcasts by default: a fresh mine shouldn't start sending messages
            assertTrue(defaults.triggers().isEmpty());
            assertEquals(false, defaults.settings().warnings());
            assertEquals(false, defaults.settings().resetMessage());
            assertEquals(MineSettings.Countdown.NONE, defaults.settings().countdown());
        }
    }
}
