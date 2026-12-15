package me.catalysmrl.catamines.utils;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionsTest {

    @Test
    void ordersVersions() {
        List<String> ordered = List.of("2.5.11", "3.0.0-alpha", "3.0.0-beta.1", "3.0.0-beta.2", "3.0.0-beta.10",
                "3.0.0-rc.1", "3.0.0", "3.0.1", "3.1", "3.10.0", "10.0");
        for (int i = 0; i < ordered.size(); i++) {
            for (int j = 0; j < ordered.size(); j++) {
                int cmp = Versions.compare(ordered.get(i), ordered.get(j));
                assertEquals(Integer.signum(Integer.compare(i, j)), Integer.signum(cmp),
                        ordered.get(i) + " vs " + ordered.get(j));
            }
        }
    }

    @Test
    void sameVersionWrittenDifferently() {
        assertEquals(0, Versions.compare("3.1", "3.1.0"));
        assertEquals(0, Versions.compare("v3.0.0", "3.0.0"));
        assertEquals(0, Versions.compare("3.0.0+build.5", "3.0.0"));
        assertEquals(0, Versions.compare("3.0.0-BETA.1", "3.0.0-beta.1"));
    }

    @Test
    void preRelease() {
        assertTrue(Versions.isPreRelease("3.0.0-beta.1"));
        assertFalse(Versions.isPreRelease("3.0.0"));
    }
}
