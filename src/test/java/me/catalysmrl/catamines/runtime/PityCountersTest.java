package me.catalysmrl.catamines.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PityCountersTest {

    @TempDir
    Path dir;

    @Test
    void dropsAtTheLatestOnThePityTry() {
        PityCounters pity = new PityCounters(dir.resolve("pity.yml"));
        UUID steve = UUID.randomUUID();
        for (int i = 1; i < 5; i++)
            assertEquals(0, pity.roll(steve, "@key", 5, false));
        assertEquals(4, pity.misses(steve, "@key"));
        assertEquals(5, pity.roll(steve, "@key", 5, false)); // the 5th try drops anyway
        assertEquals(0, pity.misses(steve, "@key"));

        // A hit starts over too, and says which try it was
        assertEquals(0, pity.roll(steve, "@key", 5, false));
        assertEquals(2, pity.roll(steve, "@key", 5, true));
        assertEquals(0, pity.misses(steve, "@key"));

        // Per player and per item
        UUID alex = UUID.randomUUID();
        pity.roll(steve, "@key", 5, false);
        assertEquals(0, pity.misses(alex, "@key"));
        assertEquals(0, pity.misses(steve, "table:gems"));
    }

    @Test
    void keepsCountsInTheFile() throws Exception {
        Path file = dir.resolve("pity.yml");
        PityCounters pity = new PityCounters(file);
        UUID steve = UUID.randomUUID();
        pity.roll(steve, "@key", 100, false);
        pity.roll(steve, "@key", 100, false);
        pity.roll(steve, "table:gems", 100, false);
        pity.saveIfChanged();

        PityCounters loaded = new PityCounters(file);
        loaded.load();
        assertEquals(2, loaded.misses(steve, "@key"));
        assertEquals(1, loaded.misses(steve, "table:gems"));
    }
}
