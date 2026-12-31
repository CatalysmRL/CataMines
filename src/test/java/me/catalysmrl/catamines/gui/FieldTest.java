package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldTest {

    private static final Message LABEL = Message.GUI_WINDOW_VALUE;

    private static String join(Field field, double... values) {
        return assertInstanceOf(Field.Sliders.class, field).join().apply(values);
    }

    /** A slider that starts at the current value, so saving without a change keeps it. */
    private static void keeps(String current, Field field) {
        assertInstanceOf(Field.Sliders.class, field);
        assertEquals(current, field.current());
    }

    private static void asText(String current, Field field) {
        assertInstanceOf(Field.Text.class, field);
        assertEquals(current, field.current());
    }

    @Test
    void sliders() {
        keeps("25%", Field.slider("k", LABEL, 0, 99, 1, "%", "25%"));
        keeps("0.1", Field.slider("k", LABEL, -1, 2, 0.05, "", "0.1"));
        keeps("1.5s", Field.slider("k", LABEL, 0.5, 30, 0.5, "s", "1.5s"));
        keeps("1", Field.slider("k", LABEL, 1, 10, 1, "", null));
        assertEquals("0.3", join(Field.slider("k", LABEL, 0, 1, 0.1, "", "0"), 0.3f));
    }

    @Test
    void valuesASliderCantShowAreTyped() {
        asText("100", Field.slider("k", LABEL, 0, 99, 1, "%", "100")); // blocks, not percent
        asText("0.5", Field.slider("k", LABEL, 1, 100, 1, "", "0.5"));
        asText("5000", Field.slider("k", LABEL, 1, 100, 1, "", "5000"));
        asText("<mine.level> * 2", Field.slider("k", LABEL, 1, 10, 0.5, "", "<mine.level> * 2"));
        asText("1-500", Field.range("k", LABEL, 1, 64, "1-500"));
        asText("2d", Field.time("k", LABEL, true, "2d"));
        asText("1h", Field.time("k", LABEL, false, "1h"));
    }

    @Test
    void ranges() {
        keeps("3", Field.range("k", LABEL, 1, 64, "3"));
        keeps("1-3", Field.range("k", LABEL, 1, 64, "1-3"));
        keeps("0", Field.range("k", LABEL, 0, 100, null));
        assertEquals("2-6", join(Field.range("k", LABEL, 1, 64, "1"), 6, 2));
    }

    @Test
    void times() {
        keeps("1h30m", Field.time("k", LABEL, true, "90m"));
        keeps("59m59s", Field.time("k", LABEL, false, "59m59s"));
        keeps("0s", Field.time("k", LABEL, true, null));
        assertEquals("2h5s", join(Field.time("k", LABEL, true, null), 2, 0, 5));
        assertEquals("1m30s", join(Field.time("k", LABEL, false, null), 1, 30));
    }

    @Test
    void whoGetsSomething() {
        for (String targeter : new String[]{"@playersInMine", "@playersNearMine{d=5}", "@playersNearMine{d=100}",
                "@world", "@server"}) {
            Field.Audience list = new Field.Audience("k", LABEL, targeter, false);
            assertFalse(list.typed(), targeter);
            assertEquals(targeter, list.picked(Field.Audience.who(targeter), Field.Audience.distance(targeter)));
        }
        Field.Audience world = new Field.Audience("k", LABEL, "@world", false);
        assertEquals("@server", world.picked(Field.Audience.Who.SERVER, 5));
        assertEquals("@playersNearMine{d=20}", world.picked(Field.Audience.Who.WORLD, 20)); // only the slider moved
    }

    @Test
    void otherTargetersAreTyped() {
        for (String targeter : new String[]{"@playersInRegion{r=top}", "@playersNearMine{d=500}",
                "@playersNearMine{d=0}", ""}) {
            Field.Audience typed = new Field.Audience("k", LABEL, targeter, false);
            assertTrue(typed.typed(), targeter);
            assertEquals("@playersNearMine{d=5}", typed.asList().current());
            assertFalse(typed.asList().typed());
        }
    }
}
