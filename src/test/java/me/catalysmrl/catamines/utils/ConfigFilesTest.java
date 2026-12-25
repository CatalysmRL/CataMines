package me.catalysmrl.catamines.utils;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigFilesTest {

    private static final String BUNDLED = """
            # Header

            # the language
            language: en

            # reset speed
            reset-ms-per-tick: 10

            # WorldGuard
            worldguard:
              priority: 10                     # higher
              flags:
                block-break: allow
                # block-place: allow

            # Defaults
            mine-defaults:
              settings:
                reset-teleport: top
                warning-times: [60s, 20s, 5s]
                countdown: none            # none or bossbar
            """;

    @Test
    void nothingMissingKeepsTheFile() {
        ConfigFiles.Update update = ConfigFiles.addMissing(BUNDLED, BUNDLED, Set.of());
        assertFalse(update.changed());
        assertEquals(BUNDLED, update.yaml());
    }

    @Test
    void missingSectionIsAddedWithItsCommentsInPlace() {
        String user = """
                # Header

                # my language
                language: de

                # reset speed
                reset-ms-per-tick: 5

                # Defaults
                mine-defaults:
                  settings:
                    reset-teleport: none
                    warning-times: [30s]
                    countdown: bossbar
                """;
        ConfigFiles.Update update = ConfigFiles.addMissing(BUNDLED, user, Set.of());
        assertEquals(List.of("worldguard"), update.added());
        assertEquals("""
                # Header

                # my language
                language: de

                # reset speed
                reset-ms-per-tick: 5

                # WorldGuard
                worldguard:
                  priority: 10                     # higher
                  flags:
                    block-break: allow
                    # block-place: allow

                # Defaults
                mine-defaults:
                  settings:
                    reset-teleport: none
                    warning-times: [30s]
                    countdown: bossbar
                """, update.yaml());
    }

    @Test
    void missingNestedSettingFollowsItsSibling() {
        String user = """
                language: en
                mine-defaults:
                    settings:
                        reset-teleport: none
                        countdown: actionbar
                """;
        ConfigFiles.Update update = ConfigFiles.addMissing(BUNDLED, user, Set.of("worldguard.flags"));
        assertEquals(List.of("reset-ms-per-tick", "worldguard", "mine-defaults.settings.warning-times"),
                update.added());
        Map<String, Object> result = new Yaml().load(update.yaml());
        Map<?, ?> settings = (Map<?, ?>) ((Map<?, ?>) result.get("mine-defaults")).get("settings");
        assertEquals(List.of("reset-teleport", "warning-times", "countdown"), List.copyOf(settings.keySet()));
        assertEquals("none", settings.get("reset-teleport"));
        assertEquals("actionbar", settings.get("countdown"));
        assertTrue(update.yaml().contains("        warning-times: [60s, 20s, 5s]\n"));
    }

    @Test
    void ownedSectionsAreLeftAlone() {
        String user = """
                worldguard:
                  priority: 10
                  flags:
                    pvp: deny
                """;
        ConfigFiles.Update update = ConfigFiles.addMissing(BUNDLED, user, Set.of("worldguard.flags"));
        assertFalse(update.added().stream().anyMatch(path -> path.startsWith("worldguard")));
        Map<?, ?> worldguard = (Map<?, ?>) new Yaml().<Map<?, ?>>load(update.yaml()).get("worldguard");
        Map<?, ?> flags = (Map<?, ?>) worldguard.get("flags");
        assertEquals(Map.of("pvp", "deny"), flags);
    }

    @Test
    void inlineValueIsNotMergedInto() {
        String user = "worldguard:\n  priority: 3\n  flags: {}\n";
        ConfigFiles.Update update = ConfigFiles.addMissing(BUNDLED, user, Set.of());
        Map<?, ?> worldguard = new Yaml().<Map<?, ?>>load(update.yaml()).get("worldguard") instanceof Map<?, ?> m
                ? m : Map.of();
        assertEquals(Map.of(), worldguard.get("flags"));
        assertEquals(3, worldguard.get("priority"));
    }

    @Test
    void emptyFileGetsEverything() {
        ConfigFiles.Update update = ConfigFiles.addMissing(BUNDLED, "", Set.of());
        assertEquals(new Yaml().<Object>load(BUNDLED), new Yaml().<Object>load(update.yaml()));
    }

    @Test
    void bundledConfigIsCompleteAfterAnUpdate() throws IOException {
        String bundled;
        try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
            bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String old = "language: en\nreset-ms-per-tick: 20\n";
        ConfigFiles.Update update = ConfigFiles.addMissing(bundled, old, Set.of("worldguard.flags"));
        Map<String, Object> expected = new Yaml().load(bundled);
        expected.put("reset-ms-per-tick", 20);
        assertEquals(expected, new Yaml().<Object>load(update.yaml()));
        assertFalse(ConfigFiles.addMissing(bundled, update.yaml(), Set.of()).changed());
    }

    @Test
    void commentsAreNotRepeated() {
        String bundled = """
                defaults:
                  settings:
                    display: text
                    # range: 16
                    glow-range: 64    # how far
                    glow-limit: 500   # how many
                    # Own texts:
                    # text: "<time>"
                  # Extra drops:
                  # drops: []
                """;
        String user = """
                defaults:
                  settings:
                    display: none
                    # range: 16
                    # Own texts:
                    # text: "<time>"
                  # Extra drops:
                  # drops: []
                """;
        assertEquals("""
                defaults:
                  settings:
                    display: none
                    glow-range: 64    # how far
                    glow-limit: 500   # how many
                    # range: 16
                    # Own texts:
                    # text: "<time>"
                  # Extra drops:
                  # drops: []
                """, ConfigFiles.addMissing(bundled, user, Set.of()).yaml());
    }

    /** Takes any one setting out of the bundled config: the update puts it back without repeating a comment. */
    @Test
    void anySettingComesBackWithoutRepeatedComments() throws IOException {
        String bundled;
        try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
            bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "");
        }
        List<String> lines = bundled.lines().toList();
        int checked = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).matches(" {4}[a-z-]+: .*"))
                continue;
            List<String> without = new ArrayList<>(lines);
            String removed = without.remove(i);
            String updated = ConfigFiles.addMissing(bundled, String.join("\n", without) + "\n", Set.of()).yaml();
            assertEquals(lines.stream().sorted().toList(), updated.lines().sorted().toList(), removed);
            checked++;
        }
        assertTrue(checked > 15);
    }

    @Test
    void recognizesTheConfigOfV2() {
        assertTrue(ConfigFiles.isV2Config("prefix: '&b[Mines] &7'\nannounceUpdate: true\nlanguage: EN\n"));
        assertFalse(ConfigFiles.isV2Config("language: en\nupdate-check: true\nmine-defaults: {}\n"));
        assertFalse(ConfigFiles.isV2Config("prefix: x\nannounceUpdate: true\nupdate-check: true\n"),
                "already updated once: v3 settings were added to it");
        assertFalse(ConfigFiles.isV2Config("not: [valid"));
    }

    @Test
    void oldBroadcastDistanceKeepsItsDistance() {
        String old = "mine-defaults:\n  settings:\n    countdown: none\n    broadcast-distance: 12   # old comment\n    hit-display: text\n";
        assertEquals("mine-defaults:\n  settings:\n    countdown: none\n    messages-to: \"@playersNearMine{d=12}\"\n"
                + "    countdown-to: \"@playersNearMine{d=12}\"\n    hit-display: text\n", ConfigFiles.replaceBroadcastDistance(old));
        assertEquals("a: 1\n", ConfigFiles.replaceBroadcastDistance("a: 1\n"));
    }
}
