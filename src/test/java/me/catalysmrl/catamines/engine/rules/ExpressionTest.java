package me.catalysmrl.catamines.engine.rules;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionTest {

    private static final Map<String, String> VALUES = Map.of(
            "<var.player.blocks>", "200",
            "<var.mine.jackpot>", "1250.5",
            "<block.type>", "diamond_ore",
            "%player_level%", "7",
            "<var.unset>", "0");

    private static final Function<String, String> RESOLVE = VALUES::get;

    private static Object eval(String source) {
        return Expression.parse(source).evaluate(RESOLVE);
    }

    @Test
    void doesMathWithPrecedence() {
        assertEquals(14.0, eval("2 + 3 * 4"));
        assertEquals(20.0, eval("(2 + 3) * 4"));
        assertEquals(1.0, eval("10 % 3"));
        assertEquals(-3.0, eval("-(1 + 2)"));
        assertEquals(2.5, eval("5 / 2"));
        assertEquals(125.05, (double) eval("<var.mine.jackpot> * 0.1"), 1e-9);
    }

    @Test
    void comparesNumbersAndText() {
        assertEquals(true, eval("<var.player.blocks> % 100 == 0"));
        assertEquals(true, eval("<var.player.blocks> % 100 = 0"));
        assertEquals(false, eval("<var.player.blocks> < 100"));
        assertEquals(true, eval("<var.player.blocks>>=200"));
        assertEquals(true, eval("<block.type> == DIAMOND_ORE"));
        assertEquals(true, eval("<block.type> != \"gold_ore\""));
        assertEquals(true, eval("%player_level% > 5"));
        assertEquals(true, eval("<block.type> == gold_ore || <var.player.blocks> >= 100 && !(1 > 2)"));
        assertEquals(true, eval("true"));
    }

    @Test
    void tellsConditionsFromValues() {
        assertTrue(Expression.parse("<var.player.blocks> >= 100").isCondition());
        assertTrue(Expression.parse("!(1 == 2)").isCondition());
        assertFalse(Expression.parse("<var.player.blocks> + 1").isCondition());
        assertFalse(Expression.parse("2 * 3").hasPlaceholders());
        assertTrue(Expression.parse("<var.unset> + 1").hasPlaceholders());
    }

    @Test
    void reportsMistakes() {
        assertThrows(Expression.ExpressionException.class, () -> Expression.parse("1 +"));
        assertThrows(Expression.ExpressionException.class, () -> Expression.parse("(1 + 2"));
        assertThrows(Expression.ExpressionException.class, () -> Expression.parse("1 2"));
        assertThrows(Expression.ExpressionException.class, () -> Expression.parse(""));
        assertThrows(Expression.ExpressionException.class, () -> Expression.parse("1 ; 2"));
        assertThrows(Expression.ExpressionException.class, () -> eval("<block.type> + 1"));
        assertThrows(Expression.ExpressionException.class, () -> eval("1 / 0"));
        assertThrows(Expression.ExpressionException.class, () -> Expression.parse("1 + 1").test(RESOLVE));
    }

    @Test
    void formatsNumbers() {
        assertEquals("5", Expression.format(5.0));
        assertEquals("-3", Expression.format(-3.0));
        assertEquals("2.5", Expression.format(2.5));
        assertEquals("0.1", Expression.format(0.1));
        assertEquals(5.0, Expression.value("5"));
        assertEquals("gold", Expression.value("gold"));
    }
}
