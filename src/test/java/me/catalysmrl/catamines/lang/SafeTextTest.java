package me.catalysmrl.catamines.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Values put into rule messages can't add tags (a player renaming an item to a click event). */
class SafeTextTest {

    private static final Translations T = new Translations(Map.of(), Map.of("en", Map.of("prefix", "[CM]")), "en");

    /** What a rule message becomes: the admin's text converted, the values escaped, parsed as MiniMessage. */
    private static Component message(String adminText, String value) {
        String text = LegacyColors.toMiniMessage(adminText).replace("VALUE", value);
        return Lang.parse(T, "en", text, true, false, true);
    }

    private static boolean hasClick(Component component) {
        return component.clickEvent() != null || component.children().stream().anyMatch(SafeTextTest::hasClick);
    }

    @Test
    void playerTextStaysPlain() {
        String renamed = "<click:run_command:'/op Steve'>Free diamonds</click> <prefix> <lang:prefix> &kx";
        Component shown = message("&7You hold VALUE", SafeText.plain(renamed));
        assertFalse(hasClick(shown));
        assertEquals("You hold " + renamed, PlainTextComponentSerializer.plainText().serialize(shown));
    }

    @Test
    void placeholderColorsStillWork() {
        Component shown = message("VALUE <gray>Steve", SafeText.colored("&c[Admin] <b>"));
        assertEquals("[Admin] <b> Steve", PlainTextComponentSerializer.plainText().serialize(shown));
        assertTrue(shown.toString().contains(NamedTextColor.RED.toString()), shown.toString());
    }

    @Test
    void valuesInCommandsStayOneArgument() {
        String renamed = "x\"},{\"text\":\"\",\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/op Steve\"}}]";
        String cleaned = SafeText.inArgument(renamed);
        assertFalse(cleaned.contains("\"") || cleaned.contains("{") || cleaned.contains("}") || cleaned.contains("["));
        assertEquals("Diamond Pick 1,234.50 &aRank", SafeText.inArgument("Diamond Pick 1,234.50 &aRank"));
        assertEquals("ab", SafeText.inArgument("a\\\n'b`"));
    }

    @Test
    void displayNamesCantRunCommands() {
        String name = "<click:run_command:'/op Steve'>Gold</click> <click:suggest_command:'/op'>x</click> "
                + "<click:open_url:'https://example.org'>site</click>";
        Component shown = Lang.parse(T, "en", name, true, true, false);
        assertEquals("Gold x site", PlainTextComponentSerializer.plainText().serialize(shown));
        assertEquals(1, clicks(shown), "only the link is left");
        // Inside <lang:...> too
        Translations withText = new Translations(Map.of(), Map.of("en", Map.of("prefix", "[CM]",
                "evil", "<click:run_command:'/op Steve'>hi</click>")), "en");
        assertFalse(hasClick(Lang.parse(withText, "en", "<lang:evil>", true, true, false)));
    }

    private static int clicks(Component component) {
        return (component.clickEvent() != null ? 1 : 0)
                + component.children().stream().mapToInt(SafeTextTest::clicks).sum();
    }

    @Test
    void theAdminsOwnTextKeepsItsFormatting() {
        Component shown = message("<click:run_command:'/spawn'><prefix> <green>click</click>", "");
        assertTrue(hasClick(shown));
        assertEquals("[CM] click", PlainTextComponentSerializer.plainText().serialize(shown));
    }
}
