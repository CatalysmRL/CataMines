package me.catalysmrl.catamines.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The {@code amount} of the {@code money} action. */
class MoneyAmountTest {

    @Test
    void readsNumbersRangesAndNegatives() {
        assertArrayEquals(new double[] { 10, 10 }, Args.range("10"));
        assertArrayEquals(new double[] { 2.5, 2.5 }, Args.range(" 2.5 "));
        assertArrayEquals(new double[] { 5, 20 }, Args.range("5-20"));
        assertArrayEquals(new double[] { -10, -10 }, Args.range("-10"));
        assertArrayEquals(new double[] { -5, -1 }, Args.range("-5 - -1"));
        assertNull(Args.range("20-5"));
        assertNull(Args.range("lots"));
        assertNull(Args.range("$10"));
    }
}
