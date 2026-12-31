package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class SettingsAndWarningsTest {

    private static final String VARIANT = """
            variants:
              v:
                steps:
                  - { fill: cube, blocks: [ { block: stone, weight: 1 } ] }
            """;

    @Test
    void readsAllSettings() throws Exception {
        MineDefinition mine = MineReader.read(mine(VARIANT + """
                settings:
                  reset-teleport: location
                  reset-teleport-location: { world: world, x: 110.5, y: 125, z: 110.5, yaw: 90 }
                  drops-to: inventory
                  full-inventory: owned
                  full-inventory-text: "<red>Full!"
                  warnings: true
                  warning-times: [2m, 30s]
                  reset-message: false
                  countdown: bossbar
                  bossbar-color: purple
                  bossbar-style: notched_10
                  messages-to: "@world"
                  countdown-to: "@playersInRegion{r=top}"
                  warning-text: "<mine> in <time>"
                  countdown-text: "&bresets in <mine.next-reset>"
                  break-requires: [ "permission{p=mines.use}", "enchant{e=efficiency, min=3}" ]
                  break-denied: "&cYour tool is too weak!"
                  break-denied-display: subtitle
                  break-denied-cooldown: 5s
                """), "test");

        MineSettings s = mine.settings();
        assertEquals(MineSettings.ResetTeleport.LOCATION, s.resetTeleport());
        assertEquals(new MineSettings.Position("world", 110.5, 125, 110.5, 90, 0), s.resetTeleportLocation());
        assertEquals(MineSettings.DropsTo.INVENTORY, s.dropsTo());
        assertEquals(MineSettings.FullInventory.OWNED, s.fullInventory());
        assertEquals("<red>Full!", s.fullInventoryText());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
        assertEquals(true, s.warnings());
        assertEquals(List.of(Duration.ofMinutes(2), Duration.ofSeconds(30)), s.warningTimes());
        assertEquals(false, s.resetMessage());
        assertEquals(MineSettings.Countdown.BOSSBAR, s.countdown());
        assertEquals(MineSettings.BarColor.PURPLE, s.bossbarColor());
        assertEquals(MineSettings.BarStyle.NOTCHED_10, s.bossbarStyle()); // written like in the bossbar action too
        assertTrue(MineWriter.write(mine).contains("bossbar-style: notched-10"));
        assertEquals("@world", s.messagesTo());
        assertEquals("@playersInRegion{r=top}", s.countdownTo());
        assertEquals("<mine> in <time>", s.warningText());
        assertNull(s.resetText());
        assertEquals("&bresets in <mine.next-reset>", s.countdownText());
        assertEquals(List.of("permission{p=mines.use}", "enchant{e=efficiency, min=3}"), s.breakRequires());
        assertEquals("&cYour tool is too weak!", s.breakDenied());
        assertEquals(MineSettings.DeniedDisplay.SUBTITLE, s.breakDeniedDisplay());
        assertEquals(Duration.ofSeconds(5), s.breakDeniedCooldown());
    }

    @Test
    void breakDeniedCooldownCanBeOff() throws Exception {
        for (String off : List.of("none", "0", "0s")) {
            MineDefinition mine = MineReader.read(mine(VARIANT + "settings:\n  break-denied-cooldown: " + off + "\n"),
                    "test");
            assertEquals(Duration.ZERO, mine.settings().breakDeniedCooldown());
            String written = MineWriter.write(mine);
            assertTrue(written.contains("break-denied-cooldown: none"), written);
            assertEquals(mine, MineReader.read(written, "test"));
        }
        List<String> problems = problems(mine(VARIANT + """
                settings:
                  break-denied-display: hologram
                  break-denied-cooldown: [3s, 5s]
                """));
        assertProblem(problems, "settings.break-denied-display: 'hologram' isn't one of chat, actionbar, subtitle");
        assertProblem(problems, "settings.break-denied-cooldown: must be one duration like 3s, or none");
    }

    @Test
    void settingsRoundTripAndDefaultsAreLeftOut() throws Exception {
        MineDefinition mine = MineReader.read(mine(VARIANT + """
                settings:
                  reset-teleport: none
                  countdown: actionbar
                  warning-times: [1m, 5s]
                  reset-text: "hi"
                """), "test");

        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
        assertTrue(written.contains("reset-teleport: none"), written);
        assertFalse(written.contains("drops-to"), written);

        String defaults = MineWriter.write(MineReader.read(mine(VARIANT), "test"));
        assertFalse(defaults.contains("settings"), defaults);
    }

    @Test
    void reportsSettingProblems() {
        List<String> problems = problems(mine(VARIANT + """
                settings:
                  reset-teleport: location
                  drops-to: chest
                  full-inventory: keep
                  bossbar-color: orange
                  bossbar-style: dotted
                  actionbar: { distance: 10, text: old }
                  warnings: yes please
                  warning-times: [soon]
                  broadcast-distance: -1
                  messages-to: world
                  autopickup: true
                """));
        assertProblem(problems, "settings.drops-to: 'chest' isn't one of ground, inventory");
        assertProblem(problems, "settings.full-inventory: 'keep' isn't one of drop, owned, stop");
        assertProblem(problems, "settings.bossbar-color: 'orange' isn't one of pink, blue, red, green, yellow, "
                + "purple, white");
        assertProblem(problems, "settings.bossbar-style: 'dotted' isn't one of progress, notched-6");
        assertProblem(problems, "settings.actionbar: is now countdown: actionbar");
        assertProblem(problems, "settings.warnings: must be true or false");
        assertProblem(problems, "settings.warning-times[0]: 'soon' isn't a duration");
        assertProblem(problems, "settings.broadcast-distance: must be 0 or more");
        assertProblem(problems, "settings.messages-to: must be a targeter");
        assertProblem(problems, "settings.autopickup: unknown key");
    }

    @Test
    void readsTheOldActionbarKeys() throws Exception {
        MineDefinition mine = MineReader.read(mine(VARIANT + """
                settings:
                  actionbar: true
                  actionbar-text: "<time>"
                """), "test");
        assertEquals(MineSettings.Countdown.ACTIONBAR, mine.settings().countdown());
        assertEquals("<time>", mine.settings().countdownText());
        String written = MineWriter.write(mine);
        assertTrue(written.contains("countdown: actionbar"), written);
        assertTrue(written.contains("countdown-text:"), written);
        assertFalse(written.contains("actionbar:"), written);

        List<String> problems = problems(mine(VARIANT + """
                settings:
                  countdown: bossbar
                  actionbar: true
                  countdown-text: a
                  actionbar-text: b
                """));
        assertProblem(problems, "settings.actionbar: is the old name of countdown");
        assertProblem(problems, "settings.actionbar-text: is the old name of countdown-text");
    }

    @Test
    void readsRefillAir() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, pattern: stone, refill: air }
                      - { fill: cube, pattern: dirt, replace: air }
                """), "test");
        assertEquals(Step.Refill.AIR, mine.variants().get("v").steps().get(0).refill());
        assertEquals(Step.Refill.AIR, mine.variants().get("v").steps().get(1).refill(), "the old name");
        assertTrue(MineWriter.write(mine).contains("refill: air"));
        assertFalse(MineWriter.write(mine).contains("replace"));
        assertProblem(problems(mine("variants:\n  v:\n    steps:\n      - { fill: cube, pattern: stone, refill: some }\n")),
                "variants.v.steps[0].refill: 'some' isn't one of all, air");
    }

    @Test
    void readsWarnings() throws Exception {
        MineDefinition mine = MineReader.read(mine(VARIANT + """
                on-warning:
                  - at: [60s, 30s]
                    do: [ "message{m=\\"resets in <warning.time>\\"} @playersNearMine{d=20}" ]
                  - at: 5
                    do: "actionbar{m=soon}"
                """), "test");

        List<Triggers.Rule> warnings = mine.triggers().get("warning");
        assertEquals(List.of(Duration.ofSeconds(60), Duration.ofSeconds(30)), warnings.get(0).at());
        assertEquals(List.of(Duration.ofSeconds(5)), warnings.get(1).at());
        assertEquals(List.of("actionbar{m=soon}"), warnings.get(1).actions());

        String written = MineWriter.write(mine);
        assertEquals(mine, MineReader.read(written, "test"), written);
        assertTrue(written.contains("- 1m"), written);
    }

    @Test
    void reportsWarningProblems() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    on-warning:
                      - { at: 10s, do: [ "message{m=hi}" ] }
                    steps:
                      - fill: cube
                        pattern: stone
                        on-break:
                          - { at: 10s, do: [ "message{m=hi}" ] }
                        on-warning:
                          - { at: 10s, do: [ "message{m=hi}" ] }
                on-warning:
                  - "message{m=hi}"
                  - { do: [ "message{m=hi}" ] }
                  - { at: [ soon ], do: [ "message{m=hi}" ] }
                """));
        // Variants can warn (while they're the next one), steps can't
        assertTrue(problems.stream().noneMatch(p -> p.startsWith("variants.v.on-warning")), problems.toString());
        assertProblem(problems, "variants.v.steps[0].on-warning: doesn't work on a step");
        assertProblem(problems, "variants.v.steps[0].on-break[0].at: only works in on-warning and on-remaining");
        assertProblem(problems, "on-warning[0]: warning rules need 'at:'");
        assertProblem(problems, "on-warning[1].at: is required for warnings");
        assertProblem(problems, "on-warning[2].at[0]: 'soon' isn't a duration");
    }
}
