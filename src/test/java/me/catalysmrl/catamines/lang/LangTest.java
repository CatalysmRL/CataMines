package me.catalysmrl.catamines.lang;

import me.catalysmrl.catamines.gui.Icons;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class LangTest {

    static String bundled(String language) throws Exception {
        try (InputStream in = LangTest.class.getResourceAsStream("/lang/" + language + ".yml")) {
            assertNotNull(in, "missing bundled lang/" + language + ".yml");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void everyMessageExistsInEveryBundledLanguageWithItsPlaceholders() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String language : Lang.BUNDLED) {
            Map<String, Object> texts = LangFiles.read(bundled(language));
            for (Message message : Message.all()) {
                Object text = texts.get(message.key());
                if (text == null) {
                    problems.add(language + ": missing " + message.key());
                    continue;
                }
                String joined = text instanceof List<?> lines ? String.join("\n", lines.stream()
                        .map(String::valueOf).toList()) : (String) text;
                for (String placeholder : message.placeholders()) {
                    if (!joined.contains("<" + placeholder + ">"))
                        problems.add(language + ": " + message.key() + " doesn't use <" + placeholder + ">");
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void noTagLostItsOpeningBracket() throws Exception {
        // "<yellow>F gray>for its rules": a word directly before > without its < shows as text in the game
        Pattern broken = Pattern.compile("(?<![<:/.#\\w-])[a-z_]+>");
        List<String> problems = new ArrayList<>();
        for (String language : Lang.BUNDLED) {
            LangFiles.read(bundled(language)).forEach((key, text) -> {
                List<?> lines = text instanceof List<?> list ? list : List.of(String.valueOf(text));
                for (Object line : lines) {
                    // Escaped brackets (\<display name>) are text on purpose
                    if (broken.matcher(String.valueOf(line).replaceAll("\\\\<[^>]*>", "")).find())
                        problems.add(language + ": " + key + ": " + line);
                }
            });
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void noKeyIsAYamlBooleanWord() throws Exception {
        // YAML reads keys like on/off/yes/no as true/false, so such a text could never be found
        for (String language : Lang.BUNDLED) {
            for (String key : LangFiles.read(bundled(language)).keySet()) {
                for (String part : key.split("\\."))
                    assertFalse(part.equals("true") || part.equals("false"), language + ": key " + key);
            }
        }
    }

    @Test
    void everyGuiIconHasItsTextsAndPlaceholders() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String language : Lang.BUNDLED) {
            Map<String, Object> texts = LangFiles.read(bundled(language));
            for (Icons.Icon icon : Icons.all()) {
                Object name = texts.get(icon.key() + ".name");
                if (name == null) {
                    problems.add(language + ": missing " + icon.key() + ".name");
                    continue;
                }
                Object lore = texts.get(icon.key() + ".lore");
                String all = name + "\n" + (lore == null ? "" : lore.toString());
                for (String placeholder : icon.placeholders()) {
                    if (!all.contains("<" + placeholder + ">"))
                        problems.add(language + ": " + icon.key() + " doesn't use <" + placeholder + ">");
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void bundledTextsAreValidMiniMessage() throws Exception {
        Map<String, Object> texts = LangFiles.read(bundled("en"));
        texts.forEach((key, value) -> {
            List<String> lines = value instanceof List<?> l ? l.stream().map(String::valueOf).toList()
                    : List.of((String) value);
            for (String line : lines)
                assertDoesNotThrow(() -> MiniMessage.miniMessage().deserialize(line), key);
        });
    }

    @Test
    void escapedAngleBracketsStayVisible() throws Exception {
        String usage = (String) LangFiles.read(bundled("en")).get("command.create.usage");
        assertEquals("/cm create <mine> [clipboard|schematic]",
                PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(usage)));
    }

    @Test
    void legacyColorsBecomeMiniMessage() {
        assertEquals("<reset><green>Hi <bold>there", LegacyColors.toMiniMessage("&aHi &lthere"));
        assertEquals("<reset><#ff8800>orange", LegacyColors.toMiniMessage("&#FF8800orange"));
        assertEquals("Tom & Jerry <gold>stay", LegacyColors.toMiniMessage("Tom & Jerry <gold>stay"));
        // A color ends bold, like in legacy text
        String mixed = LegacyColors.toMiniMessage("&lBold&aGreen");
        assertEquals("BoldGreen", PlainTextComponentSerializer.plainText()
                .serialize(MiniMessage.miniMessage().deserialize(mixed)));
    }

    @Test
    void lookupFallsBackToDefaultLanguageThenEnglish() {
        Translations t = new Translations(
                Map.of("de", Map.of("a", "Hallo"), "en", Map.of("b", "own english b")),
                Map.of("en", Map.of("a", "Hello", "b", "Bundled b", "c", "Bundled c")),
                "de");
        assertEquals("Hallo", t.text("de", "a"));
        assertEquals("Hallo", t.text("fr", "a")); // no fr: the server's language
        assertEquals("own english b", t.text("de", "b")); // not in de: English, the server's file first
        assertEquals("Bundled c", t.text("de", "c"));
        assertTrue(t.text("de", "nope").contains("Missing text: nope"));
        assertEquals(List.of("Hello"), t.lines("en", "a"));
        assertEquals("de", t.match(Locale.GERMANY));
        assertNull(t.match(Locale.FRANCE));
    }

    @Test
    void updatesAddMissingKeysAndKeepTheUsersTexts() {
        String bundled = """
                prefix: "[CM]"
                command:
                  reset:
                    success: "<mine> reset"
                    failed: "<mine> failed"
                """;
        String user = """
                prefix: "[My Server]"
                command:
                  reset:
                    success: "Die Mine <mine> wurde zurückgesetzt"
                custom:
                  vip: "VIP!"
                """;
        assertEquals(List.of("command.reset.failed"),
                LangFiles.missingKeys(LangFiles.read(bundled), LangFiles.read(user)));
        Map<String, Object> merged = LangFiles.read(LangFiles.addMissing(bundled, user));
        assertEquals("[My Server]", merged.get("prefix"));
        assertEquals("Die Mine <mine> wurde zurückgesetzt", merged.get("command.reset.success"));
        assertEquals("<mine> failed", merged.get("command.reset.failed"));
        assertEquals("VIP!", merged.get("custom.vip"));
        assertEquals(List.of("prefix", "command.reset.success", "command.reset.failed", "custom.vip"),
                List.copyOf(merged.keySet()));
    }

    @Test
    void updatesTextsNobodyChangedAndKeepsEditedOnes() {
        String oldDefaults = """
                warning: "<mine> resets in <time>"
                reset: "<mine> has been reset"
                lore: ["a", "b"]
                same: "unchanged"
                """;
        String newBundled = """
                # How to use this file

                warning: "<mine> resets in <time>!"
                reset: "<mine> was reset"
                lore: ["a", "b", "c"]
                same: "unchanged"
                added: "new"
                """;
        // The admin changed "reset" and "same"; "warning" and "lore" are still the old defaults
        String user = """
                warning: "<mine> resets in <time>"
                reset: "Die Mine <mine> wurde zurückgesetzt"
                lore: ["a", "b"]
                same: "my own"
                custom:
                  vip: "VIP!"
                """;
        LangFiles.Update update = LangFiles.update(newBundled, user, LangFiles.read(oldDefaults));
        assertEquals(List.of("added"), update.added());
        assertEquals(List.of("warning", "lore"), update.updated());
        assertEquals(List.of("reset"), update.customized()); // "same": its default didn't change
        assertTrue(update.yaml().startsWith("# How to use this file\n\nwarning:"), update.yaml());
        Map<String, Object> result = LangFiles.read(update.yaml());
        assertEquals("<mine> resets in <time>!", result.get("warning"));
        assertEquals(List.of("a", "b", "c"), result.get("lore"));
        assertEquals("Die Mine <mine> wurde zurückgesetzt", result.get("reset"));
        assertEquals("my own", result.get("same"));
        assertEquals("new", result.get("added"));
        assertEquals("VIP!", result.get("custom.vip"));

        // A text that isn't used anymore goes, unless it was changed or its default is unknown
        LangFiles.Update cleaned = LangFiles.update("a: \"x\"\n",
                "a: \"x\"\nold:\n  gone: \"1\"\n  mine: \"own\"\n  unknown: \"3\"\nsection:\n  gone: \"4\"\n",
                Map.of("a", "x", "old.gone", "1", "old.mine", "2", "section.gone", "4"));
        assertEquals(List.of("old.gone", "section.gone"), cleaned.removed());
        assertEquals(Map.of("a", "x", "old.mine", "own", "old.unknown", "3"), LangFiles.read(cleaned.yaml()));

        // Without a record of the old defaults nothing is replaced, only added
        LangFiles.Update unknown = LangFiles.update(newBundled, user, Map.of());
        assertEquals(List.of(), unknown.updated());
        assertEquals("<mine> resets in <time>", LangFiles.read(unknown.yaml()).get("warning"));

        // The record round-trips, nested keys included
        Map<String, Object> nested = LangFiles.read("a:\n  b: \"x\"\n  c: [\"1\", \"2\"]\n");
        assertEquals(nested, LangFiles.read(LangFiles.dumpFlat(nested)));
    }

    @Test
    void updatesTheRealBundledFiles() throws Exception {
        // Number keys like the time words ("1: ...") must survive an update
        for (String language : Lang.BUNDLED) {
            String yaml = bundled(language);
            Map<String, Object> texts = LangFiles.read(yaml);
            Map<String, Object> older = new LinkedHashMap<>(texts);
            older.put("time.long.day.1", "an old default");
            String user = yaml.replace("\"1 day\"", "\"an old default\"");
            LangFiles.Update update = LangFiles.update(yaml, user, older);
            assertEquals(List.of("time.long.day.1"), update.updated(), language);
            assertEquals(texts, LangFiles.read(update.yaml()), language);
            assertEquals(texts, LangFiles.read(LangFiles.update(yaml, yaml, texts).yaml()), language);
        }
    }

    static String render(Translations t, String text, TagResolver... placeholders) {
        return PlainTextComponentSerializer.plainText().serialize(Lang.parse(t, "en", text, true, placeholders));
    }

    @Test
    void prefixAndLangTagsResolveWithoutLooping() {
        Translations t = new Translations(Map.of(), Map.of("en", Map.of(
                "prefix", "<gold>[CM]",
                "custom.hi", "<prefix> Hi <player>",
                "custom.loop", "again <lang:custom.loop>",
                "custom.self-prefix", "<prefix>")), "en");
        assertEquals("[CM] reset", render(t, "<prefix> reset"));
        assertEquals("[CM] Hi Bob!", render(t, "<lang:custom.hi>!", Placeholder.unparsed("player", "Bob")));
        // A text including itself stops after one level (the inner one is left to Minecraft) instead of looping
        assertEquals("again custom.loop", render(t, "<lang:custom.loop>"));
        // Keys that aren't CataMines texts are Minecraft translations, like MiniMessage's own <lang:...>
        assertEquals("block.minecraft.stone", render(t, "<lang:block.minecraft.stone>"));
        // <prefix> inside the prefix stays text
        Translations odd = new Translations(Map.of(), Map.of("en", Map.of("prefix", "[<prefix>]")), "en");
        assertEquals("[<prefix>] x", render(odd, "<prefix> x"));
        assertEquals("Diamond Mine", render(t, "&bDiamond Mine"));
    }

    @Test
    void formatsTimesInThreeStyles() throws Exception {
        Translations en = new Translations(Map.of(), Map.of("en", LangFiles.read(bundled("en"))), "en");
        assertEquals("7:45", TimeFormat.clock(465));
        assertEquals("5", TimeFormat.clock(5));
        assertEquals("1:00", TimeFormat.clock(60));
        assertEquals("0", TimeFormat.clock(0));
        assertEquals("1:02:03", TimeFormat.clock(3723));
        assertEquals("26:00:00", TimeFormat.clock(93600));
        assertEquals("7m45s", TimeFormat.compact(en, "en", 465));
        assertEquals("1d2h", TimeFormat.compact(en, "en", 93600));
        assertEquals("0s", TimeFormat.compact(en, "en", 0));
        assertEquals("7 minutes 45 seconds", TimeFormat.words(en, "en", 465));
        assertEquals("1 minute 1 second", TimeFormat.words(en, "en", 61));
        assertEquals("1 hour", TimeFormat.words(en, "en", 3600));
        assertEquals("0 seconds", TimeFormat.words(en, "en", 0));
    }

    @Test
    void timeWordsSupportRangesForLanguagesWithMorePluralForms() {
        // Polish-style: 1 minuta, 2-4 minuty, 5+ minut
        Translations pl = new Translations(Map.of("pl", Map.of(
                "time.long.separator", " i ",
                "time.long.minute.1", "1 minuta",
                "time.long.minute.2-4", "<n> minuty",
                "time.long.minute.other", "<n> minut",
                "time.long.second.other", "<n> s")), Map.of(), "pl");
        assertEquals("1 minuta", TimeFormat.words(pl, "pl", 60));
        assertEquals("3 minuty i 5 s", TimeFormat.words(pl, "pl", 185));
        assertEquals("7 minut", TimeFormat.words(pl, "pl", 420));
        // A language's forms are never mixed with English ones
        assertEquals(Map.of("other", "<n> s"), pl.section("pl", "time.long.second"));
    }

    @Test
    void placeholdersAreInsertedAsPlainText() {
        // Player input can't inject formatting
        String text = PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage()
                .deserialize("Hi <player>", Placeholder.unparsed("player", "<red>Bob")));
        assertEquals("Hi <red>Bob", text);
    }
    @Test
    void namesStartingWithResetDropTheFormattingAroundThem() {
        assertTrue(Lang.startsWithReset("<reset>Test"));
        assertTrue(Lang.startsWithReset(" &rTest"));
        assertFalse(Lang.startsWithReset("<red>Test<reset>"));
        // What a hologram line "<aqua><bold><mine.display-name>" becomes with the name "<reset>Test"
        var line = MiniMessage.miniMessage().deserialize("<aqua><bold><reset>Test").compact();
        assertNotEquals(TextDecoration.State.TRUE,
                line.decoration(TextDecoration.BOLD));
        assertNull(line.color());
    }
}
