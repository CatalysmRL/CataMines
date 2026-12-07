package me.catalysmrl.catamines.lang;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@code <count:rule:rules>} picks the word that fits the number. */
class CountFormTest {

    private static final Translations T = new Translations(Map.of(), Map.of("en", Map.of("prefix", "[CM]")), "en");

    private static String text(String text, Object count) {
        return PlainTextComponentSerializer.plainText().serialize(Lang.parse(T, "en", text, true,
                Message.placeholders("test", List.of("count"), count)));
    }

    @Test
    void englishSingularAndPlural() {
        assertEquals("1 rule", text("<count> <count:rule:rules>", 1));
        assertEquals("0 rules", text("<count> <count:rule:rules>", 0));
        assertEquals("5 rules", text("<count> <count:rule:rules>", 5));
        assertEquals("1 file has", text("<count> <count:'file has':'files have'>", 1));
    }

    @Test
    void moreFormsByNumberOrRange() {
        String polish = "<count> <count:'1=reguła':'2-4=reguły':'reguł'>";
        assertEquals("1 reguła", text(polish, 1));
        assertEquals("3 reguły", text(polish, 3));
        assertEquals("7 reguł", text(polish, 7));
    }

    @Test
    void textValuesStayText() {
        assertEquals("gold", text("<count>", "gold"));
        assertEquals("12", text("<count>", "12"));
    }
}
