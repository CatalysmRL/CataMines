package me.catalysmrl.catamines.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CoordinateTest {

    @Test
    void readsAbsoluteAndRelativeCoordinates() {
        assertEquals(12.5, EffectComponents.coordinate("12.5", 100));
        assertEquals(100, EffectComponents.coordinate("~", 100));
        assertEquals(97, EffectComponents.coordinate("~-3", 100));
        assertEquals(105, EffectComponents.coordinate(" ~5 ", 100));
        assertEquals(100, EffectComponents.coordinate(null, 100));
        assertNull(EffectComponents.coordinate("up", 100));
        assertNull(EffectComponents.coordinate("~up", 100));
    }
}
