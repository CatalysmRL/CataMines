package me.catalysmrl.catamines.rules;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** {@code amount} of {@code give} and {@code drop}: numbers, math and ranges. */
class ItemAmountTest {

    private static Args amount(String value) {
        return new Args(Map.of("amount", value));
    }

    private static Set<Integer> rolls(String value) {
        Random random = new Random(1);
        Set<Integer> rolled = new HashSet<>();
        for (int i = 0; i < 500; i++)
            rolled.add(amount(value).amount(null, null, random, "amount", "a"));
        return rolled;
    }

    @Test
    void rangesRollEveryNumberInThem() {
        assertEquals(Set.of(1, 2, 3), rolls("1-3"));
        assertEquals(Set.of(0, 1, 2), rolls("0 - 2"));
        assertEquals(Set.of(5), rolls("5-5"));
        assertEquals(Set.of(4), rolls("4"));
    }

    @Test
    void numbersMathAndRangesAreValid() {
        for (String value : new String[] { "1", "6400", "1-3", "0-2", "5-5", "1-6400", "2 * 3", "10-3", "<var.a>",
                "<var.a>-<var.b>" })
            assertDoesNotThrow(() -> amount(value).requireAmount(6400, "amount", "a"), value);
        assertDoesNotThrow(() -> new Args(Map.of()).requireAmount(6400, "amount", "a"));
    }

    @Test
    void everythingElseIsAProblem() {
        for (String value : new String[] { "0", "-1", "6401", "0-0", "-2-3", "1-6401", "1.5-3", "some", "3-3-3" })
            assertThrows(IllegalArgumentException.class, () -> amount(value).requireAmount(6400, "amount", "a"), value);
    }
}
