package me.catalysmrl.catamines.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MiningStatsTest {

    @TempDir
    Path dir;

    @Test
    void countsAndRanksPlayers() {
        MiningStats stats = new MiningStats(dir.resolve("stats.yml"));
        UUID steve = UUID.randomUUID();
        UUID alex = UUID.randomUUID();
        for (int i = 0; i < 3; i++)
            stats.blockMined(steve, "Steve", "gold");
        stats.blockMined(steve, "Steve", "iron");
        stats.blockMined(alex, "Alex", "iron");
        stats.blockMined(alex, "Alex", "iron");

        assertEquals(4, stats.blocks(steve, null));
        assertEquals(3, stats.blocks(steve, "gold"));
        assertEquals(0, stats.blocks(alex, "gold"));
        assertEquals(6, stats.total(null));
        assertEquals(3, stats.total("iron"));
        assertEquals(List.of("gold", "iron"), List.copyOf(stats.mines(steve).keySet()));

        List<MiningStats.Entry> top = stats.top(null, 10, 0);
        assertEquals(List.of("Steve", "Alex"), top.stream().map(MiningStats.Entry::name).toList());
        assertEquals("Alex", stats.top("iron", 10, 0).getFirst().name());
        assertEquals(1, stats.top("gold", 10, 0).size());

        // Kept for 10 seconds, then sorted again
        for (int i = 0; i < 5; i++)
            stats.blockMined(alex, "Alex", "iron");
        assertEquals("Steve", stats.top(null, 1, 5_000).getFirst().name());
        assertEquals("Alex", stats.top(null, 1, 20_000).getFirst().name());
    }

    @Test
    void keepsStatsInTheFileAndFollowsRenames() throws Exception {
        Path file = dir.resolve("stats.yml");
        MiningStats stats = new MiningStats(file);
        UUID steve = UUID.randomUUID();
        stats.blockMined(steve, "Steve", "gold");
        stats.blockMined(steve, "Steve", "iron");
        stats.renameMine("gold", "gold_mine");
        stats.saveIfChanged();

        MiningStats loaded = new MiningStats(file);
        loaded.load();
        assertEquals(2, loaded.blocks(steve, null));
        assertEquals(1, loaded.blocks(steve, "gold_mine"));
        assertEquals(0, loaded.blocks(steve, "gold"));
        assertEquals("Steve", loaded.top(null, 1, 0).getFirst().name());
    }
}
