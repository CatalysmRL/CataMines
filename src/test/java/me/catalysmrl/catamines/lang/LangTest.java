package me.catalysmrl.catamines.lang;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
    void bundledTextsAreValidMiniMessage() throws Exception {
        Map<String, Object> texts = LangFiles.read(bundled("en"));
        TagResolver anything = TagResolver.resolver("prefix", (args, ctx) -> null); // unknown tags stay text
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
        assertEquals("/cm create <mine> [schematic]",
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
    void placeholdersAreInsertedAsPlainText() {
        // Player input can't inject formatting
        String text = PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage()
                .deserialize("Hi <player>", Placeholder.unparsed("player", "<red>Bob")));
        assertEquals("Hi <red>Bob", text);
    }
}
